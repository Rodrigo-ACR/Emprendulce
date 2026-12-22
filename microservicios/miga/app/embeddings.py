"""
Convierte textos en vectores de 768 números para buscar por significado (RAG).

Dos formas:
- Con GEMINI_API_KEY: el modelo gemini-embedding-001 de Google (plan gratis), achicado a 768 números.
- Sin llave: embeddings locales hechos aquí mismo, sin internet. Son más simples (se fijan en las
  palabras y sus pedazos, no en el significado profundo), pero sirven para probar todo el sistema.

Los vectores de una forma y de la otra no se pueden mezclar: por eso cada uno guarda el nombre del
modelo, y si cambia la configuración el indexador vuelve a calcular todo.
"""
import hashlib
import logging
import math
import re
import unicodedata

import httpx

from .config import config

log = logging.getLogger("miga.embeddings")
DIMENSIONES = 768

# Palabras muy comunes que no ayudan a encontrar nada
_VACIAS = set("""a al algo como con cual cuales de del el ella ellas en es esta este esto hay la las le les lo los me mi
mis muy no o para pero por que se si sin su sus te tu tus un una uno unos y ya yo quiero quisiera necesito puedo puede
tienen tiene tienes hola gracias favor busco buscar""".split())


def modelo_actual() -> str:
    """Nombre del modelo de embeddings que se está usando (se guarda junto a cada vector)."""
    return f"{config.gemini_modelo}-{DIMENSIONES}" if config.gemini_llave else "local-v1"


def _normalizar(vector: list[float]) -> list[float]:
    """Deja el vector de largo 1, así la distancia coseno compara solo la dirección."""
    largo = math.sqrt(sum(x * x for x in vector)) or 1.0
    return [x / largo for x in vector]


# ---------------------------------------------------------------- locales

def _palabras(texto: str) -> list[str]:
    """Pasa a minúsculas, quita tildes y separa en palabras, sin las muy comunes. Quita plurales simples."""
    texto = unicodedata.normalize("NFD", texto.lower())
    texto = "".join(ch for ch in texto if unicodedata.category(ch) != "Mn")
    salida = []
    for p in re.findall(r"[a-z0-9]+", texto):
        if p in _VACIAS or len(p) < 2:
            continue
        if len(p) > 4 and p.endswith("es"):
            p = p[:-2]
        elif len(p) > 3 and p.endswith("s"):
            p = p[:-1]
        salida.append(p)
    return salida


def _local(texto: str) -> list[float]:
    """
    Embedding local: cada palabra y cada pedazo de 4 letras suma en una posición del vector
    elegida con un hash. Textos con palabras parecidas quedan cerca ("tortas" y "torta", "chocolate" y "choco").
    """
    vector = [0.0] * DIMENSIONES
    for palabra in _palabras(texto):
        rasgos = [(palabra, 1.0)]
        marcada = f"_{palabra}_"
        rasgos += [(marcada[i:i + 4], 0.5) for i in range(max(1, len(marcada) - 3))]
        for rasgo, peso in rasgos:
            h = hashlib.blake2b(rasgo.encode(), digest_size=8).digest()
            pos = int.from_bytes(h[:4], "little") % DIMENSIONES
            signo = 1.0 if h[4] % 2 == 0 else -1.0
            vector[pos] += signo * peso
    return _normalizar(vector)


# ---------------------------------------------------------------- Gemini

def _gemini(textos: list[str], tarea: str) -> list[list[float]]:
    """
    Pide los embeddings a Gemini de a 100 textos por llamada.
    tarea: RETRIEVAL_DOCUMENT para lo que se guarda, RETRIEVAL_QUERY para la pregunta.
    """
    salida: list[list[float]] = []
    url = f"{config.gemini_url}/models/{config.gemini_modelo}:batchEmbedContents"
    with httpx.Client(timeout=30) as cliente:
        for i in range(0, len(textos), 100):
            grupo = textos[i:i + 100]
            cuerpo = {"requests": [{
                "model": f"models/{config.gemini_modelo}",
                "content": {"parts": [{"text": t[:6000]}]},
                "taskType": tarea,
                "outputDimensionality": DIMENSIONES,
            } for t in grupo]}
            r = cliente.post(url, json=cuerpo, headers={"x-goog-api-key": config.gemini_llave})
            r.raise_for_status()
            # Al achicar a 768, Google no los entrega normalizados: se normalizan aquí
            salida += [_normalizar(e["values"]) for e in r.json()["embeddings"]]
    return salida


# ---------------------------------------------------------------- uso

def documentos(textos: list[str]) -> list[list[float]]:
    """Embeddings para guardar (conocimiento, productos, pastelerías)."""
    if not textos:
        return []
    return _gemini(textos, "RETRIEVAL_DOCUMENT") if config.gemini_llave else [_local(t) for t in textos]


def pregunta(texto: str) -> list[float] | None:
    """
    Embedding de la pregunta. Si Gemini falla (sin cupo o sin internet) devuelve None
    y quien llama usa la búsqueda por palabras en vez de por significado.
    """
    if not config.gemini_llave:
        return _local(texto)
    try:
        return _gemini([texto], "RETRIEVAL_QUERY")[0]
    except Exception as e:
        log.warning("Gemini no respondió (%s); se busca por palabras", e)
        return None


def umbral() -> float:
    """Qué tan parecido debe ser un trozo para usarlo (los embeddings locales dan números más bajos)."""
    return 0.55 if config.gemini_llave else 0.30
