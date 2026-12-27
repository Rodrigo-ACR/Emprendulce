/* =====================================================================
   EMPRENDULCE, MongoDB 02: correos nuevos 16, 17 y 18 en el registro
   El validador de correos_enviados solo aceptaba las plantillas 01 a 15. Los correos nuevos
   (pedido aceptado, en camino y rechazado) se mandaban bien, pero su registro se rechazaba.
   Esto cambia el validador para que acepte también 16, 17 y 18.
   En una instalación nueva corre solo después del 01; en una que ya existe se corre a mano (ver LEEME).
   Se puede correr más de una vez.
   ===================================================================== */
db = db.getSiblingDB('emprendulce');

db.runCommand({
  collMod: 'correos_enviados',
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
print('Validador de correos_enviados al día (plantillas 01 a 18).');
