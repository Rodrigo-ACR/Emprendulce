"""
Microservicio de Miga (FastAPI, puerto 8090).

Rutas (la web las llama por el BFF, en /api/miga/...):
- GET    /miga/inicio    saludo, sugerencias según el rol, modo (ia o prueba) y mensajes que quedan hoy
- POST   /miga/mensaje   le escribe a Miga: {"texto": "..."}
- DELETE /miga/contexto  empieza una conversación nueva (borra la memoria corta)
- GET    /salud          para Docker
"""
import asyncio
import logging
from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI, HTTPException, Request
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from . import conocimiento, memoria, miga
from .config import config
from .seguridad import Persona, persona_actual

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
log = logging.getLogger("miga")

SUGERENCIAS = {
    "cliente": ["Busco una torta de chocolate para 15 personas", "¿Tienen algo vegano?", "¿Cómo va mi pedido?",
                "Dame la receta de una torta tres leches", "¿Puedo cancelar un pedido?"],
    "pasteleria": ["¿Cuántos pedidos tengo?", "¿Qué productos no tienen foto?", "Ayúdame con la descripción de una torta",
                   "¿Cuánto cobra Emprendulce de comisión?"],
    "admin": ["¿Cuál es la política de cancelaciones?", "¿Qué pastelerías hay?"],
}


async def _indexar_siempre():
    """Esta parte corre de fondo: cada minuto mantiene al día el conocimiento de Miga."""
    while True:
        try:
            await asyncio.to_thread(conocimiento.sincronizar)
        except Exception as e:
            log.warning("El indexador falló (se reintenta en un minuto): %s", e)
        await asyncio.sleep(60)


@asynccontextmanager
async def ciclo_de_vida(app: FastAPI):
    """Al arrancar, parte el indexador de fondo; al apagar, lo detiene."""
    log.info("Miga en modo %s (embeddings: %s)", "IA (Groq)" if config.modo_ia else "prueba", "Gemini" if config.gemini_llave else "locales")
    tarea = asyncio.create_task(_indexar_siempre())
    yield
    tarea.cancel()


app = FastAPI(title="Miga", docs_url=None, redoc_url=None, openapi_url=None, lifespan=ciclo_de_vida)


@app.exception_handler(HTTPException)
async def error_http(request: Request, e: HTTPException):
    """Los errores esperados salen como {"mensaje": "..."} (igual que los otros microservicios)."""
    return JSONResponse(status_code=e.status_code, content={"mensaje": e.detail})


@app.exception_handler(Exception)
async def error_inesperado(request: Request, e: Exception):
    """Cualquier otro error: el detalle al log, un mensaje general a la persona."""
    log.exception("Error inesperado")
    return JSONResponse(status_code=500, content={"mensaje": "Algo salió mal. Intenta de nuevo."})


class Mensaje(BaseModel):
    texto: str = Field(min_length=1, max_length=2000)


@app.get("/salud")
def salud():
    return {"estado": "UP", "modo": "ia" if config.modo_ia else "prueba"}


@app.get("/miga/inicio")
def inicio(persona: Persona = Depends(persona_actual)):
    """Lo que la web muestra al abrir el chat."""
    return {"saludo": f"Hola, {persona.primer_nombre}. Soy Miga, pero me puedes decir Migita. ¿En qué te ayudo?",
            "sugerencias": SUGERENCIAS.get(persona.rol, SUGERENCIAS["cliente"]),
            "modo": "ia" if config.modo_ia else "prueba", "restantes": memoria.restantes(persona.id)}


@app.post("/miga/mensaje")
def mensaje(m: Mensaje, persona: Persona = Depends(persona_actual)):
    """Le escribe a Miga y devuelve su respuesta con tarjetas y fuentes."""
    return miga.responder(persona, m.texto)


@app.delete("/miga/contexto", status_code=204)
def nueva_conversacion(persona: Persona = Depends(persona_actual)):
    """Borra la memoria corta: la próxima pregunta parte de cero."""
    memoria.olvidar(persona.id)
