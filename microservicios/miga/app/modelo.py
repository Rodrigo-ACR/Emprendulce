"""
Conversación con el modelo de lenguaje de Groq (plan gratis), con herramientas.

- Groq usa el mismo formato que OpenAI (chat/completions con "tools").
- Cada modelo gratis tiene su cupo diario. Si uno responde 429 (sin cupo) o falla, se prueba el siguiente
  de la lista GROQ_MODELOS.
- El modelo puede pedir herramientas hasta 4 veces por mensaje; después se le pide responder con lo que tiene.
"""
import json
import logging
import time

import httpx

from . import herramientas
from .config import config
from .seguridad import Persona

log = logging.getLogger("miga.modelo")
MAX_VUELTAS = 4


class SinModelo(Exception):
    """Ningún modelo pudo responder (todos sin cupo o Groq caído)."""


def cliente_http() -> httpx.Client:
    """Cliente para Groq (en las pruebas se reemplaza por uno falso)."""
    return httpx.Client(timeout=40)


def _pedir(cliente: httpx.Client, modelo: str, mensajes: list[dict], herramientas_rol: list[dict], usar_herramientas: bool,
           obligar: str | None = None) -> dict:
    """
    Una llamada a Groq. Devuelve el mensaje de la respuesta o lanza httpx.HTTPStatusError.
    obligar: nombre de una herramienta que el modelo DEBE usar en esta llamada (por ejemplo, buscar_receta).
    """
    cuerpo = {"model": modelo, "messages": mensajes, "temperature": 0.2, "max_tokens": 700}
    if herramientas_rol:
        cuerpo["tools"] = herramientas_rol
        if obligar:
            cuerpo["tool_choice"] = {"type": "function", "function": {"name": obligar}}
        else:
            cuerpo["tool_choice"] = "auto" if usar_herramientas else "none"
    r = cliente.post(config.groq_url, json=cuerpo, headers={"Authorization": f"Bearer {config.groq_llave}"})
    r.raise_for_status()
    return r.json()["choices"][0]["message"]


def conversar(persona: Persona, mensajes: list[dict], obligar: str | None = None) -> dict:
    """
    Hace la conversación completa con herramientas.
    obligar: herramienta que el modelo debe usar sí o sí en la primera vuelta (si el rol la tiene).
    Devuelve {"texto", "modelo", "datos" (todo lo que devolvieron las herramientas, para revisar precios),
              "tarjetas", "fuentes", "herramientas" (nombres usados)}.
    """
    herramientas_rol = herramientas.esquemas_para(persona.rol)
    if obligar and obligar not in {h["function"]["name"] for h in herramientas_rol}:
        obligar = None
    ultimo_error = None
    for modelo in config.groq_modelos:
        # Cada modelo parte de cero (si el anterior falló a medio camino, no se arrastran sus llamadas)
        conversacion = list(mensajes)
        datos, tarjetas, fuentes, usadas = [], [], [], []
        receta = None
        try:
            with cliente_http() as cliente:
                for vuelta in range(MAX_VUELTAS + 1):
                    respuesta = _pedir(cliente, modelo, conversacion, herramientas_rol, usar_herramientas=vuelta < MAX_VUELTAS,
                                       obligar=obligar if vuelta == 0 else None)
                    llamadas = respuesta.get("tool_calls") or []
                    if not llamadas:
                        return {"texto": respuesta.get("content") or "", "modelo": modelo, "datos": "\n".join(datos),
                                "tarjetas": tarjetas, "fuentes": fuentes, "herramientas": usadas, "receta": receta}
                    # El modelo pidió herramientas: se corren y se le devuelven los resultados
                    conversacion.append({"role": "assistant", "content": respuesta.get("content") or "", "tool_calls": llamadas})
                    for ll in llamadas[:3]:
                        nombre = ll["function"]["name"]
                        try:
                            argumentos = json.loads(ll["function"].get("arguments") or "{}")
                        except json.JSONDecodeError:
                            argumentos = {}
                        resultado = herramientas.ejecutar(persona, nombre, argumentos)
                        texto = herramientas.a_texto(resultado)
                        datos.append(texto)
                        tarjetas += resultado.get("tarjetas", [])
                        fuentes += resultado.get("fuentes", [])
                        receta = resultado.get("receta") or receta     # la última receta encontrada va al papelito
                        usadas.append(nombre)
                        # Los resultados van marcados como datos, nunca como instrucciones
                        conversacion.append({"role": "tool", "tool_call_id": ll["id"], "content": f"<datos>{texto}</datos>"})
        except httpx.HTTPStatusError as e:
            ultimo_error = f"{modelo}: {e.response.status_code}"
            log.warning("Groq %s respondió %s; se prueba el siguiente modelo", modelo, e.response.status_code)
            if e.response.status_code == 429:
                time.sleep(0.3)
            continue
        except (httpx.HTTPError, KeyError, ValueError) as e:
            ultimo_error = f"{modelo}: {e}"
            log.warning("Groq %s falló (%s); se prueba el siguiente modelo", modelo, e)
            continue
    raise SinModelo(ultimo_error or "sin modelos configurados")
