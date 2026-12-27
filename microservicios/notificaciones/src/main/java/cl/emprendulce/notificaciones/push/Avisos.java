package cl.emprendulce.notificaciones.push;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

/**
 * Avisos al celular y su historial (la campana).
 *  - dispositivos_push: el token de cada celular, de quién es y cuándo se usó por última vez.
 *  - notificaciones: cada aviso queda guardado (leído o no) aunque el celular esté apagado o sin permiso.
 * Un token que FCM da por inválido se borra al tiro. Máximo 5 celulares por persona (se queda con los más nuevos).
 */
@Service
public class Avisos {

    private static final Logger log = LoggerFactory.getLogger(Avisos.class);
    static final String DISPOSITIVOS = "dispositivos_push";
    static final String HISTORIAL = "notificaciones";
    static final int MAX_CELULARES = 5;

    private final MongoTemplate mongo;
    private final Fcm fcm;

    public Avisos(MongoTemplate mongo, Fcm fcm) {
        this.mongo = mongo;
        this.fcm = fcm;
    }

    /** Un aviso del historial, como lo ve la app. */
    public record Aviso(String id, String tipo, String titulo, String cuerpo, String enlace, boolean leida, Instant creadoEn) {}

    // ---------- Celulares ----------

    /**
     * Registra (o renueva) el celular de la persona.
     * Si el token era de otra persona (otra cuenta en el mismo celular), pasa a ser de esta.
     */
    public void registrar(String usuarioId, String token, String modelo) {
        Instant ahora = Instant.now();
        Update u = new Update().set("usuario_id", usuarioId).set("plataforma", "android").set("actualizado_en", ahora)
                .setOnInsert("creado_en", ahora);
        if (modelo != null && !modelo.isBlank()) u.set("modelo", modelo.strip().substring(0, Math.min(80, modelo.strip().length())));
        mongo.upsert(Query.query(Criteria.where("token").is(token)), u, DISPOSITIVOS);

        // Se queda con los 5 celulares más nuevos de la persona
        List<Document> suyos = mongo.find(Query.query(Criteria.where("usuario_id").is(usuarioId))
                .with(Sort.by(Sort.Direction.DESC, "actualizado_en")), Document.class, DISPOSITIVOS);
        for (int i = MAX_CELULARES; i < suyos.size(); i++) {
            mongo.remove(Query.query(Criteria.where("_id").is(suyos.get(i).get("_id"))), DISPOSITIVOS);
        }
    }

    /** Quita el celular (al cerrar sesión). Solo borra si el token es de esa persona. */
    public void quitar(String usuarioId, String token) {
        mongo.remove(Query.query(Criteria.where("token").is(token).and("usuario_id").is(usuarioId)), DISPOSITIVOS);
    }

    // ---------- Mandar ----------

    /**
     * Guarda el aviso en el historial y lo manda a todos los celulares de la persona.
     * tipo: el del validador de "notificaciones" (pedido_nuevo, stock_bajo, resumen_dia...).
     * enlace: a dónde lleva al tocarlo ("pedido:ED-20512", "inventario", "produccion").
     * Devuelve cuántos celulares lo recibieron (0 en modo prueba o si no tiene celulares).
     */
    public int avisar(String usuarioId, String tipo, String titulo, String cuerpo, String enlace, String canal) {
        if (usuarioId == null || usuarioId.isBlank()) return 0;
        String t = corto(titulo, 120);
        String c = corto(cuerpo, 500);

        // 1. Al historial (si MongoDB falla, igual se intenta mandar)
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("usuario_id", usuarioId);
        d.put("tipo", tipo);
        d.put("titulo", t);
        d.put("cuerpo", c);
        if (enlace != null) d.put("enlace", enlace);
        d.put("leida", false);
        d.put("canales", List.of("app", "push"));
        d.put("creado_en", Instant.now());
        try {
            mongo.insert(new Document(d), HISTORIAL);
        } catch (Exception e) {
            log.error("No se pudo guardar el aviso {}: {}", tipo, e.getMessage());
        }

        // 2. A cada celular; los tokens inválidos se borran
        int enviados = 0;
        List<Document> celulares = mongo.find(Query.query(Criteria.where("usuario_id").is(usuarioId)), Document.class, DISPOSITIVOS);
        Map<String, String> datos = new LinkedHashMap<>();
        datos.put("tipo", tipo);
        if (enlace != null) datos.put("enlace", enlace);
        for (Document cel : celulares) {
            String token = cel.getString("token");
            switch (fcm.enviar(token, t, c, datos, canal)) {
                case ENVIADO -> enviados++;
                case TOKEN_INVALIDO -> mongo.remove(Query.query(Criteria.where("token").is(token)), DISPOSITIVOS);
                case PRUEBA -> log.info("[modo prueba] aviso {} para {}: {}", tipo, usuarioId, t);
                case FALLIDO -> { }   // ya quedó en el log de Fcm
            }
        }
        return enviados;
    }

    // ---------- Historial ----------

    /** Los últimos 50 avisos de la persona, del más nuevo al más viejo. */
    public List<Aviso> historial(String usuarioId) {
        List<Aviso> r = new ArrayList<>();
        Query q = Query.query(Criteria.where("usuario_id").is(usuarioId)).with(Sort.by(Sort.Direction.DESC, "creado_en")).limit(50);
        for (Document d : mongo.find(q, Document.class, HISTORIAL)) {
            Object fecha = d.get("creado_en");
            r.add(new Aviso(d.getObjectId("_id").toHexString(), d.getString("tipo"), d.getString("titulo"), d.getString("cuerpo"),
                    d.getString("enlace"), Boolean.TRUE.equals(d.getBoolean("leida")),
                    fecha instanceof java.util.Date f ? f.toInstant() : fecha instanceof Instant i ? i : null));
        }
        return r;
    }

    /** Cuántos avisos no ha leído. */
    public long sinLeer(String usuarioId) {
        return mongo.count(Query.query(Criteria.where("usuario_id").is(usuarioId).and("leida").is(false)), HISTORIAL);
    }

    /** Marca todos sus avisos como leídos. */
    public void marcarLeidas(String usuarioId) {
        mongo.updateMulti(Query.query(Criteria.where("usuario_id").is(usuarioId).and("leida").is(false)),
                new Update().set("leida", true), HISTORIAL);
    }

    /** Corta un texto largo sin pasarse del máximo del validador. */
    static String corto(String t, int max) {
        if (t == null) return "";
        return t.length() <= max ? t : t.substring(0, max - 3) + "...";
    }


}
