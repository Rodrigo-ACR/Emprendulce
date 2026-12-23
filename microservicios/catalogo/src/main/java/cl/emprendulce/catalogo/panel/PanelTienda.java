package cl.emprendulce.catalogo.panel;

import cl.emprendulce.catalogo.comun.ErrorNegocio;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Mi tienda": los datos que la pastelería puede cambiar de su perfil público.
 * El nombre, el RUT y la dirección no se cambian desde aquí, porque se revisaron al aprobar la postulación
 * (la dirección además marca dónde está en el mapa).
 */
@Service
public class PanelTienda {

    private final NamedParameterJdbcTemplate db;

    public PanelTienda(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    public record Horario(int dia, String abre, String cierra) {}

    public record Tienda(String nombre, String slug, String direccion, String comuna, String historia, String fotoChef,
                         String fotoLocal, String tema, double radioDespachoKm, int costoDespacho, boolean verificada,
                         List<Horario> horarios,
                         String instagram, String whatsapp, boolean pausada, String mensajePausa,
                         List<DiaCerrado> diasCerrados) {}

    /** Un período cerrado (vacaciones o feriado), con su id para poder borrarlo. */
    public record DiaCerrado(String id, String desde, String hasta, String motivo) {}

    /** Lo que llega para agregar un período cerrado. */
    public record NuevoCerrado(String desde, String hasta, String motivo) {}

    /** Máximo de períodos cerrados guardados de hoy en adelante. */
    static final int MAXIMO_CERRADOS = 10;
    private static final java.time.ZoneId CHILE = java.time.ZoneId.of("America/Santiago");

    /** Esta parte lee los datos de la tienda y sus horarios. */
    public Tienda leer(UUID pasteleria) {
        var p = new MapSqlParameterSource("pa", pasteleria);
        List<Horario> horarios = db.query("""
                select dia, to_char(abre, 'HH24:MI') abre, to_char(cierra, 'HH24:MI') cierra
                from emprendulce.horarios where pasteleria_id = :pa order by dia""", p,
                (r, i) -> new Horario(r.getInt("dia"), r.getString("abre"), r.getString("cierra")));
        // Los períodos cerrados de hoy en adelante (los pasados ya no importan)
        List<DiaCerrado> cerrados = db.query("""
                select id::text, desde::text, hasta::text, motivo from emprendulce.dias_cerrados
                where pasteleria_id = :pa and hasta >= (now() at time zone 'America/Santiago')::date order by desde""", p,
                (r, i) -> new DiaCerrado(r.getString(1), r.getString(2), r.getString(3), r.getString(4)));
        return db.queryForObject("select * from emprendulce.pastelerias where id = :pa", p,
                (r, i) -> new Tienda(r.getString("nombre"), r.getString("slug"), r.getString("direccion"), r.getString("comuna"),
                        r.getString("historia"), r.getString("foto_chef"), r.getString("foto_local"), r.getString("tema"),
                        r.getDouble("radio_despacho_km"), r.getInt("costo_despacho"), r.getBoolean("verificada"), horarios,
                        r.getString("instagram"), r.getString("whatsapp"), r.getBoolean("pausada"), r.getString("mensaje_pausa"), cerrados));
    }

    /**
     * Esta parte guarda los cambios, todo junto en una transacción:
     * 1. Revisa los horarios (un día solo una vez, y que cierre después de abrir).
     * 2. Actualiza los datos de la pastelería.
     * 3. Reemplaza los horarios por los nuevos.
     */
    @Transactional
    public Tienda guardar(UUID pasteleria, String uid, TiendaForm f) {
        // 1. Horarios
        Set<Integer> dias = new HashSet<>();
        for (TiendaForm.HorarioForm h : f.horarios()) {
            if (!dias.add(h.dia())) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Hay un día repetido en los horarios.");
            if (h.cierra().compareTo(h.abre()) <= 0) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La hora de cierre debe ser después de la de apertura.");
        }
        // 1b. Contacto: si viene escrito pero no es válido, se avisa (no se guarda a medias)
        String instagram = f.instagramLimpio();
        String whatsapp = f.whatsappLimpio();
        if ("".equals(instagram)) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El Instagram solo puede tener letras, números, puntos y guiones bajos.");
        if ("".equals(whatsapp)) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Usa un WhatsApp chileno, por ejemplo +56 9 1234 5678.");
        db.queryForObject("select set_config('emprendulce.usuario', :uid, true)", new MapSqlParameterSource("uid", uid), String.class);

        // 2. Datos de la pastelería
        db.update("""
                update emprendulce.pastelerias
                set historia = :historia, tema = :tema, radio_despacho_km = :radio, costo_despacho = :costo,
                    instagram = :instagram, whatsapp = :whatsapp, pausada = :pausada, mensaje_pausa = :mensaje, actualizado_en = now()
                where id = :pa""",
                new MapSqlParameterSource("historia", f.historiaLimpia()).addValue("tema", f.tema())
                        .addValue("radio", f.radioDespachoKm()).addValue("costo", f.costoDespacho())
                        .addValue("instagram", instagram).addValue("whatsapp", whatsapp)
                        .addValue("pausada", Boolean.TRUE.equals(f.pausada())).addValue("mensaje", f.mensajePausaLimpio())
                        .addValue("pa", pasteleria));

        // 3. Horarios nuevos
        db.update("delete from emprendulce.horarios where pasteleria_id = :pa", Map.of("pa", pasteleria));
        for (TiendaForm.HorarioForm h : f.horarios()) {
            db.update("insert into emprendulce.horarios (pasteleria_id, dia, abre, cierra) values (:pa, :dia, :abre::time, :cierra::time)",
                    new MapSqlParameterSource("pa", pasteleria).addValue("dia", h.dia()).addValue("abre", h.abre()).addValue("cierra", h.cierra()));
        }
        return leer(pasteleria);
    }

    /**
     * Agrega un período cerrado (vacaciones, feriado...).
     * 1. Las fechas tienen que ser AAAA-MM-DD, desde hoy (hora de Chile) y hasta un año más.
     * 2. Máximo 60 días seguidos y que "hasta" no sea antes que "desde".
     * 3. Que no choque con otro período ya guardado y que no pase de 10 períodos.
     */
    @Transactional
    public Tienda agregarCerrado(UUID pasteleria, NuevoCerrado c) {
        java.time.LocalDate desde = fecha(c.desde());
        java.time.LocalDate hasta = fecha(c.hasta());
        java.time.LocalDate hoy = java.time.LocalDate.now(CHILE);
        // 1 y 2. Fechas
        if (desde.isBefore(hoy)) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige una fecha desde hoy en adelante.");
        if (hasta.isBefore(desde)) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La fecha de término debe ser igual o después de la de inicio.");
        if (hasta.isAfter(hoy.plusYears(1))) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Puedes marcar días hasta un año más.");
        if (java.time.temporal.ChronoUnit.DAYS.between(desde, hasta) > 60) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Un período puede durar hasta 60 días.");
        String motivo = c.motivo() == null ? null : c.motivo().replaceAll("<[^>]*>", "").strip();
        if (motivo != null && motivo.length() > 80) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El motivo puede tener hasta 80 letras.");
        if (motivo != null && motivo.isEmpty()) motivo = null;
        // 3. Se bloquea la pastelería un momento para que dos pestañas no agreguen a la vez
        var p = new MapSqlParameterSource("pa", pasteleria).addValue("desde", desde).addValue("hasta", hasta).addValue("motivo", motivo);
        db.queryForObject("select id from emprendulce.pastelerias where id = :pa for update", p, UUID.class);
        Integer choques = db.queryForObject("""
                select count(*) from emprendulce.dias_cerrados
                where pasteleria_id = :pa and desde <= :hasta and hasta >= :desde""", p, Integer.class);
        if (choques != null && choques > 0) throw new ErrorNegocio(HttpStatus.CONFLICT, "Esas fechas chocan con otro período cerrado.");
        Integer futuros = db.queryForObject("""
                select count(*) from emprendulce.dias_cerrados
                where pasteleria_id = :pa and hasta >= (now() at time zone 'America/Santiago')::date""", p, Integer.class);
        if (futuros != null && futuros >= MAXIMO_CERRADOS) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Puedes tener hasta 10 períodos cerrados.");
        db.update("insert into emprendulce.dias_cerrados (pasteleria_id, desde, hasta, motivo) values (:pa, :desde, :hasta, :motivo)", p);
        return leer(pasteleria);
    }

    /** Borra un período cerrado (solo si es de esta pastelería; si no, "no existe"). */
    @Transactional
    public Tienda borrarCerrado(UUID pasteleria, UUID id) {
        int n = db.update("delete from emprendulce.dias_cerrados where id = :id and pasteleria_id = :pa", Map.of("id", id, "pa", pasteleria));
        if (n == 0) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese período no existe.");
        return leer(pasteleria);
    }

    /** Lee una fecha AAAA-MM-DD (si no, avisa con un mensaje claro). */
    private static java.time.LocalDate fecha(String s) {
        try {
            return java.time.LocalDate.parse(s == null ? "" : s.strip());
        } catch (java.time.format.DateTimeParseException e) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige las fechas en el calendario.");
        }
    }
}
