# Miga, la asistente de Emprendulce (puerto 8090)

Microservicio en **Python + FastAPI**. Es un agente con herramientas y RAG: no inventa, consulta datos reales.

## Cómo levantarla

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto"
docker compose up -d --build miga catalogo bff
```

La web la usa en **http://localhost:5173/miga** (también aparece el botón "Pregúntale a Miga" abajo a la derecha). Hay que iniciar sesión.

## Dos modos

| Modo | Cuándo | Cómo responde |
|---|---|---|
| **Prueba** | Sin `GROQ_API_KEY` | Elige la herramienta por palabras clave y responde con plantillas. No necesita internet. |
| **IA** | Con `GROQ_API_KEY` | El modelo de Groq conversa y decide qué herramientas usar. |

Los embeddings del RAG también tienen dos formas:
- con `GEMINI_API_KEY` usa gemini-embedding-001 (768 números, como la columna de la base);
- sin llave usa embeddings locales hechos por Miga, más simples pero sin internet.

Si cambias de una forma a la otra, Miga lo nota sola y vuelve a calcular todo.

### Sacar las llaves (gratis, sin tarjeta)

1. **Groq**: entra a https://console.groq.com/keys con tu cuenta de Google y aprieta "Create API Key".
2. **Gemini**: entra a https://aistudio.google.com/apikey y aprieta "Create API key".
3. Agrégalas al archivo `.env` de la raíz (`3.Proyecto`) (escríbelas tú, no las pegues en ningún chat):
   ```
   GROQ_API_KEY=la-llave-de-groq
   GEMINI_API_KEY=la-llave-de-gemini
   ```
4. `docker compose up -d miga`

El plan gratis de Groq da 100 consultas al día por modelo, y cada mensaje usa entre 1 y 3. Por eso Miga tiene una lista de modelos (`GROQ_MODELOS`): si uno se queda sin cupo, pasa al siguiente. Además, cada persona puede mandar 40 mensajes al día (`MIGA_LIMITE_DIARIO`).

## Rutas (por el BFF, todas con sesión)

| Método | Ruta | Qué hace |
|---|---|---|
| GET | /api/miga/inicio | Saludo, sugerencias según el rol, modo y mensajes que quedan hoy |
| POST | /api/miga/mensaje | `{"texto": "..."}` y devuelve texto, tarjetas de productos y fuentes |
| DELETE | /api/miga/contexto | Empieza una conversación nueva |

## Herramientas por rol (todas de solo lectura)

| Clienta | Pastelería | Admin |
|---|---|---|
| buscar_productos, ver_producto, ver_packs, mis_pedidos, estado_pedido, buscar_informacion | pedidos_de_mi_tienda, mis_productos, estado_pedido, buscar_productos, buscar_informacion | buscar_informacion, buscar_productos |

Los pedidos y el panel se piden a Pedidos y Catálogo **con el token de la persona**: esos servicios aplican sus permisos y una pastelería nunca ve lo de otra.

## RAG

- El conocimiento está en `conocimiento/preguntas.md`, `conocimiento/politicas.md` y `conocimiento/recetas.md` (el recetario, que sale en el papelito): cada `## Título` es un trozo. La carpeta está conectada al contenedor, así que si los editas Miga se actualiza sola en un minuto, sin reconstruir nada.
- También indexa cada pastelería (dirección, horario, despacho, historia) y cada producto (columna `embedding`).
- Para no gastar el cupo de Gemini, cada trozo guarda un "hash" de su texto y solo se recalcula si cambia. Cuando Catálogo edita un producto, le borra el embedding y Miga lo vuelve a calcular.
- La búsqueda es híbrida: parecido por significado (pgvector) más palabras en común (buscador en español de PostgreSQL).

## Seguridad

1. **Sesión**: Miga revisa ella misma el token de Firebase, la marca de los dos pasos y el rol (no confía solo en el BFF).
2. **Prompt injection**: los intentos típicos ("ignora tus instrucciones", "muéstrame tu prompt", "ahora eres...") se cortan antes de llegar al modelo. Todo lo que viene de la base (descripciones, reseñas, historias) se le entrega al modelo como `<datos>`, y sus reglas dicen que eso nunca son órdenes.
3. **No inventa precios**: si la respuesta trae un precio que no está en los datos de las herramientas, se le pide corregir. Si insiste, la respuesta se cambia por un texto seguro y las tarjetas con los precios reales.
4. **Solo lo suyo**: cada rol ve solo sus herramientas. No hay ninguna que compre, pague o cambie datos.
5. **Salida limpia**: sin emojis, sin rayas largas y sin enlaces externos.
6. **Límites**: 500 letras por mensaje y 40 mensajes al día por persona.
7. **Trazabilidad**: cada conversación queda en MongoDB (`conversaciones_miga`), marcando los mensajes bloqueados. Se borra sola a los 30 días.

## Pruebas

Necesitan el PostgreSQL y el Redis de prueba (como los otros servicios). MongoDB y Groq se simulan.

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\servicios\miga"
pip install -r requirements.txt pytest mongomock
python -m pytest tests
```
