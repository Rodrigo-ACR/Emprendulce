"""
Memoria de Miga:
- Corta (Redis): los últimos 10 mensajes por 30 minutos, para que siga el hilo de la conversación.
- Límite diario (Redis): cuántos mensajes lleva hoy cada persona, para cuidar el cupo gratis del modelo.
- Registro (MongoDB): cada conversación queda guardada para trazabilidad, y se borra sola a los 30 días.
"""
import json
import logging
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

from .bd import cache, mongo
from .config import config

log = logging.getLogger("miga.memoria")
SANTIAGO = ZoneInfo("America/Santiago")
# Un solo trabajador de fondo para el registro: guarda en orden y nunca atrasa la respuesta
_fondo = ThreadPoolExecutor(max_workers=1, thread_name_prefix="registro-miga")


def _clave_contexto(usuario_id: str) -> str:
    return f"ed:miga:contexto:{usuario_id}"


def contexto(usuario_id: str) -> list[dict]:
    """Los últimos mensajes de la conversación (rol y texto), del más antiguo al más nuevo."""
    return [json.loads(m) for m in cache().lrange(_clave_contexto(usuario_id), 0, -1)]


def recordar(usuario_id: str, pregunta: str, respuesta: str):
    """Agrega la pregunta y la respuesta a la memoria corta (queda con máximo 10 mensajes y 30 minutos)."""
    clave = _clave_contexto(usuario_id)
    p = cache().pipeline()
    p.rpush(clave, json.dumps({"role": "user", "content": pregunta}, ensure_ascii=False),
            json.dumps({"role": "assistant", "content": respuesta}, ensure_ascii=False))
    p.ltrim(clave, -10, -1)
    p.expire(clave, 1800)
    p.execute()


def olvidar(usuario_id: str):
    """Borra la memoria corta: Miga empieza una conversación nueva."""
    cache().delete(_clave_contexto(usuario_id))


def usar_cupo(usuario_id: str) -> int | None:
    """
    Suma un mensaje al contador de hoy (se reinicia a medianoche de Chile).
    Devuelve cuántos quedan, o None si ya no le quedan.
    """
    ahora = datetime.now(SANTIAGO)
    clave = f"ed:miga:limite:{usuario_id}:{ahora:%Y%m%d}"
    usados = cache().incr(clave)
    if usados == 1:
        manana = (ahora + timedelta(days=1)).replace(hour=0, minute=0, second=0, microsecond=0)
        cache().expire(clave, int((manana - ahora).total_seconds()) + 60)
    return None if usados > config.limite_diario else config.limite_diario - usados


def restantes(usuario_id: str) -> int:
    """Cuántos mensajes le quedan hoy (sin gastar uno)."""
    usados = int(cache().get(f"ed:miga:limite:{usuario_id}:{datetime.now(SANTIAGO):%Y%m%d}") or 0)
    return max(0, config.limite_diario - usados)


def registrar(persona, pregunta: str, respuesta: dict):
    """
    Guarda la pregunta y la respuesta en la conversación de hoy en MongoDB (colección conversaciones_miga).
    Si Mongo no está disponible, solo lo anota en el log: Miga sigue respondiendo.
    """
    ahora = datetime.now(timezone.utc)
    inicio_dia = datetime.now(SANTIAGO).replace(hour=0, minute=0, second=0, microsecond=0).astimezone(timezone.utc)
    mensajes = [
        {"de": "usuario", "texto": pregunta[:4000], "fecha": ahora},
        {"de": "miga", "texto": respuesta["texto"][:4000], "fecha": ahora,
         "fuentes": [f["titulo"] for f in respuesta.get("fuentes", [])],
         "tarjetas": [t["id"] for t in respuesta.get("tarjetas", [])],
         "bloqueado": bool(respuesta.get("bloqueado"))},
    ]
    try:
        mongo().conversaciones_miga.update_one(
            {"usuario_id": persona.id, "creado_en": {"$gte": inicio_dia}},
            {"$push": {"mensajes": {"$each": mensajes, "$slice": -200}},
             "$setOnInsert": {"rol": persona.rol, "pasteleria_id": persona.pasteleria_id, "recordar": False,
                              "creado_en": ahora, "expira_en": ahora + timedelta(days=30)}},
            upsert=True)
    except Exception as e:
        log.warning("No se pudo registrar la conversación en MongoDB: %s", e)


def registrar_en_fondo(persona, pregunta: str, respuesta: dict):
    """Lo mismo que registrar, pero en segundo plano: la persona recibe su respuesta sin esperar a MongoDB."""
    _fondo.submit(registrar, persona, pregunta, respuesta)


def esperar_registros():
    """Espera a que termine lo que está en cola (lo usan las pruebas)."""
    _fondo.submit(lambda: None).result()
