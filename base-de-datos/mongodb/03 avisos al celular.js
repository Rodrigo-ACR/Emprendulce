/* =====================================================================
   EMPRENDULCE, MongoDB 03: avisos al celular (app de pastelerías)
   - Colección nueva "dispositivos_push": el token de Firebase Cloud Messaging de cada celular.
     Un token que no se usa en 270 días se borra solo (Firebase también lo da por vencido).
   - La colección "notificaciones" (la campana) acepta los tipos nuevos: pedido_por_vencer,
     pedido_vencido y resumen_dia, y el campo "datos" (a dónde lleva el aviso al tocarlo).
   En una instalación nueva corre solo después del 01 y el 02; en una que ya existe se corre a mano (ver LEEME).
   Se puede correr más de una vez.
   ===================================================================== */
db = db.getSiblingDB('emprendulce');

/* ---------- 1. Celulares registrados ---------- */
const esquemaDispositivos = {
  bsonType: 'object',
  required: ['usuario_id', 'token', 'plataforma', 'creado_en', 'actualizado_en'],
  properties: {
    usuario_id:     { bsonType: 'string', description: 'UUID del usuario en PostgreSQL' },
    token:          { bsonType: 'string', minLength: 20, maxLength: 4096, description: 'token de FCM (no es una clave, pero no va a los logs)' },
    plataforma:     { enum: ['android'] },
    modelo:         { bsonType: 'string', maxLength: 80 },
    creado_en:      { bsonType: 'date' },
    actualizado_en: { bsonType: 'date' }
  }
};
if (!db.getCollectionNames().includes('dispositivos_push')) {
  db.createCollection('dispositivos_push', { validator: { $jsonSchema: esquemaDispositivos } });
} else {
  db.runCommand({ collMod: 'dispositivos_push', validator: { $jsonSchema: esquemaDispositivos } });
}
db.dispositivos_push.createIndex({ token: 1 }, { unique: true });
db.dispositivos_push.createIndex({ usuario_id: 1 });
db.dispositivos_push.createIndex({ actualizado_en: 1 }, { expireAfterSeconds: 60 * 60 * 24 * 270 });

/* ---------- 2. Tipos nuevos en la campana ---------- */
db.runCommand({
  collMod: 'notificaciones',
  validator: { $jsonSchema: {
    bsonType: 'object',
    required: ['usuario_id', 'tipo', 'titulo', 'leida', 'creado_en'],
    properties: {
      usuario_id: { bsonType: 'string' },
      tipo: { enum: ['pedido_nuevo', 'pedido_estado', 'pedido_por_vencer', 'pedido_vencido', 'cotizacion', 'resena',
                     'stock_bajo', 'pack_cerca', 'postulacion', 'seguridad', 'resumen_semanal', 'resumen_dia'] },
      titulo:  { bsonType: 'string', maxLength: 120 },
      cuerpo:  { bsonType: 'string', maxLength: 500 },
      enlace:  { bsonType: 'string', maxLength: 200, description: 'a dónde lleva: "pedido:ED-20512", "inventario", "produccion"' },
      leida:   { bsonType: 'bool' },
      canales: { bsonType: 'array', items: { enum: ['app', 'web', 'correo', 'push'] } },
      creado_en: { bsonType: 'date' }
    }
  }}
});
print('Avisos al celular listos: dispositivos_push creada y notificaciones al día.');
