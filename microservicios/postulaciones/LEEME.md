# Microservicio de Postulaciones (puerto 8086)

Las pastelerías postulan desde la web (**/postula**) y el súper admin las aprueba o rechaza (**/admin/postulaciones**).

## Cómo levantarlo

Primero agrega las columnas nuevas a tu base (una sola vez):

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto"
docker cp "postgres\09 postulaciones completas.sql" ed-postgres:/tmp/09.sql
docker exec ed-postgres psql -U emprendulce -d emprendulce -f /tmp/09.sql
docker compose up -d --build postulaciones archivos notificaciones bff
```

## Cómo funciona

1. La persona necesita una cuenta (de clienta). En el formulario de 5 pasos sube sus fotos y su resolución sanitaria.
   Cada archivo se sube apenas lo elige al servicio de **Archivos**, que los guarda **privados** en `Archivos\postulaciones\<su id>\`.
2. Al enviar, este servicio guarda la postulación con las rutas de esos archivos (revisa que sean de su propia carpeta)
   y avisa a Notificaciones: **correo 10** (recibida).
3. El admin ve las postulaciones como tarjetas: las fotos y el PDF se descargan con su sesión (nadie más los puede ver).
   Arrastra a la derecha para aprobar o a la izquierda para rechazar (o usa los botones).
4. **Aprobar** (todo en una transacción): se busca la dirección en el mapa, se crea la pastelería con una dirección corta
   (`/p/dulzura-andina`; si se repite, `-2`), la persona pasa a rol pastelería (el trigger le activa los dos pasos)
   y le llega el **correo 11** con la carta de bienvenida.
5. **Rechazar**: el motivo es obligatorio y le llega en el **correo 12**, con el enlace para volver a postular.

## Rutas (por el BFF, todas con sesión)

| Método | Ruta | Quién | Qué hace |
|---|---|---|---|
| POST | /api/postulaciones | Clienta | Envía la postulación |
| GET | /api/postulaciones/mia | Cualquiera | Mi última postulación y su estado |
| GET | /api/postulaciones/admin | Admin | Pendientes (o `?revisadas=true`) |
| PATCH | /api/postulaciones/admin/{id} | Admin | `{"aprobar": true, "producto": "..."}` o `{"aprobar": false, "motivo": "..."}` |
| PUT | /api/archivos/postulacion/{producto, local o resolucion} | Cualquiera con cuenta | Sube un archivo privado (campo `archivo`) |
| GET | /api/archivos/admin/postulaciones/{usuario}/{archivo} | Admin | Ve un archivo privado |

## Reglas que revisa el servidor

- Una sola postulación abierta por persona (también lo asegura un índice único de la base). Si la rechazan, puede volver a postular.
- No postulan las pastelerías ni el admin.
- RUT con dígito verificador correcto y sin otra pastelería con el mismo RUT.
- Celular chileno, dirección, comuna y entre 1 y 5 fotos.
- Solo el admin revisa, y una postulación no se decide dos veces. El trigger de la base también exige que quien aprueba sea admin.
- Los PDF se rechazan si traen JavaScript, programas o archivos escondidos, y se entregan con una política "sandbox".

## Dirección en el mapa

Al aprobar, busca la dirección en **Nominatim** (OpenStreetMap, gratis). Si no hay internet o no la encuentra,
usa el centro de la comuna (tiene las comunas del Gran Santiago) y, en último caso, la Plaza de Armas.
Para no usar internet: `GEOCODIFICAR=false` en el `.env`.

## Pruebas

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\servicios\postulaciones"
mvn test
```
