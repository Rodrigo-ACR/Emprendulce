/* =====================================================================
   EMPRENDULCE, MongoDB
   Lo que cambia de forma o crece mucho: conversaciones de Miga,
   notificaciones, eventos y bitácora de seguridad.
   ---------------------------------------------------------------------
   Cómo correrlo:  mongosh "mongodb://localhost:27017/emprendulce" "01 colecciones.js"
   Con Docker se corre solo la primera vez (ver docker-compose.yml).
   Cada colección trae un validador: si un microservicio manda un
   documento mal armado, MongoDB lo rechaza.
   ===================================================================== */
db = db.getSiblingDB('emprendulce');

/* ---------- 1. Conversaciones con Miga ---------- */
db.createCollection('conversaciones_miga', {
  validator: { $jsonSchema: {
    bsonType: 'object',
    required: ['usuario_id', 'rol', 'mensajes', 'creado_en'],
    properties: {
      usuario_id:  { bsonType: 'string', description: 'UUID del usuario en PostgreSQL' },
      rol:         { enum: ['cliente', 'pasteleria', 'admin', 'visita'] },
      pasteleria_id: { bsonType: ['string', 'null'] },
      recordar:    { bsonType: 'bool', description: 'Ajuste "Que Miga recuerde mis conversaciones"' },
      mensajes: {
        bsonType: 'array', maxItems: 200,
        items: {
          bsonType: 'object', required: ['de', 'texto', 'fecha'],
          properties: {
            de:       { enum: ['usuario', 'miga'] },
            texto:    { bsonType: 'string', maxLength: 4000 },
            fecha:    { bsonType: 'date' },
            fuentes:  { bsonType: 'array', items: { bsonType: 'string' }, description: 'ids de miga_documentos usados (RAG)' },
            tarjetas: { bsonType: 'array', description: 'productos o packs que Miga mostró' },
            bloqueado:{ bsonType: 'bool', description: 'true si Miga se negó (tema fuera de lugar)' }
          }
        }
      },
      creado_en:   { bsonType: 'date' },
      expira_en:   { bsonType: 'date' }
    }
  }}
});
db.conversaciones_miga.createIndex({ usuario_id: 1, creado_en: -1 });
// Si la clienta no quiere que Miga recuerde, se borra sola a los 30 días
db.conversaciones_miga.createIndex({ expira_en: 1 }, { expireAfterSeconds: 0 });

/* ---------- 2. Notificaciones (campana de la web y de la app) ---------- */
db.createCollection('notificaciones', {
  validator: { $jsonSchema: {
    bsonType: 'object',
    required: ['usuario_id', 'tipo', 'titulo', 'leida', 'creado_en'],
    properties: {
      usuario_id: { bsonType: 'string' },
      tipo: { enum: ['pedido_nuevo', 'pedido_estado', 'cotizacion', 'resena', 'stock_bajo',
                     'pack_cerca', 'postulacion', 'seguridad', 'resumen_semanal'] },
      titulo:  { bsonType: 'string', maxLength: 120 },
      cuerpo:  { bsonType: 'string', maxLength: 500 },
      enlace:  { bsonType: 'string' },
      leida:   { bsonType: 'bool' },
      canales: { bsonType: 'array', items: { enum: ['app', 'web', 'correo', 'push'] } },
      creado_en: { bsonType: 'date' }
    }
  }}
});
db.notificaciones.createIndex({ usuario_id: 1, leida: 1, creado_en: -1 });
db.notificaciones.createIndex({ creado_en: 1 }, { expireAfterSeconds: 60 * 60 * 24 * 90 }); // 90 días

/* ---------- 3. Correos enviados (registro del microservicio de notificaciones) ---------- */
db.createCollection('correos_enviados', {
  validator: { $jsonSchema: {
    bsonType: 'object',
    required: ['para', 'plantilla', 'estado', 'creado_en'],
    properties: {
      para:      { bsonType: 'string', description: 'correo enmascarado: ca****@gmail.com' },
      usuario_id:{ bsonType: 'string' },
      plantilla: { enum: ['01-bienvenida', '02-codigo', '03-nuevo-ingreso', '04-recuperar', '05-pedido-confirmado',
                          '06-pedido-listo', '07-cotizacion', '08-resena', '09-packs-cerca', '10-postulacion-recibida',
                          '11-postulacion-aprobada', '12-postulacion-rechazada', '13-pedido-nuevo',
                          '14-resumen-semanal', '15-dos-pasos-activada', '16-pedido-aceptado', '17-pedido-en-camino',
                          '18-pedido-rechazado'] },
      estado:    { enum: ['en_cola', 'enviado', 'rebotado', 'fallido'] },
      id_brevo:  { bsonType: 'string' },
      creado_en: { bsonType: 'date' }
    }
  }}
});
db.correos_enviados.createIndex({ usuario_id: 1, creado_en: -1 });
db.correos_enviados.createIndex({ creado_en: 1 }, { expireAfterSeconds: 60 * 60 * 24 * 180 });

/* ---------- 4. Bitácora de seguridad (ingresos, códigos, bloqueos) ---------- */
db.createCollection('eventos_seguridad', {
  validator: { $jsonSchema: {
    bsonType: 'object',
    required: ['usuario_id', 'evento', 'creado_en'],
    properties: {
      usuario_id: { bsonType: 'string' },
      evento: { enum: ['ingreso_ok', 'ingreso_fallido', 'codigo_enviado', 'codigo_ok', 'codigo_fallido',
                       'bloqueo_15_min', 'dos_pasos_activada', 'dos_pasos_desactivada', 'respaldo_usado',
                       'dispositivo_nuevo', 'sesiones_cerradas', 'contrasena_cambiada'] },
      dispositivo: { bsonType: 'string' },
      ip:          { bsonType: 'string' },
      lugar:       { bsonType: 'string' },
      creado_en:   { bsonType: 'date' }
    }
  }}
});
db.eventos_seguridad.createIndex({ usuario_id: 1, creado_en: -1 });
db.eventos_seguridad.createIndex({ creado_en: 1 }, { expireAfterSeconds: 60 * 60 * 24 * 365 });

/* ---------- 5. Historial de Merma Cero (para el gráfico de la app) ---------- */
db.createCollection('merma_semanal', {
  validator: { $jsonSchema: {
    bsonType: 'object',
    required: ['pasteleria_id', 'semana', 'kg_salvados', 'nivel'],
    properties: {
      pasteleria_id: { bsonType: 'string' },
      semana:        { bsonType: 'string', pattern: '^[0-9]{4}-W[0-9]{2}$' },   // 2026-W51
      kg_salvados:   { bsonType: ['double', 'int'], minimum: 0 },
      packs_vendidos:{ bsonType: 'int', minimum: 0 },
      nivel:         { enum: ['oro', 'plata', 'bronce', null] }
    }
  }}
});
db.merma_semanal.createIndex({ pasteleria_id: 1, semana: -1 }, { unique: true });

print('Colecciones de Emprendulce listas: ' + db.getCollectionNames().join(', '));
