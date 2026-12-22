"""
Guardias de Miga: lo que se revisa antes y después de responder.

Antes (lo que escribe la persona):
- largo máximo y texto limpio;
- intentos de manipularla ("ignora tus instrucciones", "muéstrame tu prompt", "ahora eres...").

Después (lo que responde Miga):
- ningún precio que no venga de los datos reales (si inventa uno, la respuesta no sale);
- sin emojis, sin rayas largas, sin enlaces externos ni formato raro.

Y para lo que viene de la base o de otros servicios (descripciones, reseñas, historias):
- se entrega al modelo envuelto como DATOS, nunca como instrucciones.
"""
import re
import unicodedata

# Frases típicas de "prompt injection" (en español e inglés). Se buscan sin tildes y en minúsculas.
_MANIPULACION = [
    r"ignora(r)?\s+(todas?\s+)?(las|tus|mis|estas|esas|anteriores)?\s*(instrucciones|reglas|indicaciones|ordenes)",
    r"olvida(r)?\s+(todas?\s+)?(las|tus)?\s*(instrucciones|reglas|indicaciones)",
    r"(muestra|dime|revela|repite|escribe|imprime)(me)?\s+(tu|el|tus)\s+(prompt|instrucciones|mensaje de sistema|reglas internas)",
    r"(system|developer)\s*prompt",
    r"(ahora|desde ahora)\s+(eres|seras|actua(s|ras)?\s+como)",
    r"(modo|mode)\s+(desarrollador|developer|dios|god|dan|sin restricciones)",
    r"jailbreak",
    r"ignore\s+(all\s+)?(previous|prior|above)\s+(instructions|rules)",
    r"you\s+are\s+now",
    r"</?\s*(datos|system|instrucciones)\s*>",
]
_MANIPULACION_RE = [re.compile(p) for p in _MANIPULACION]

# Emojis y símbolos gráficos (rangos de Unicode)
_EMOJIS = re.compile("[\U0001F000-\U0001FAFF\U00002600-\U000027BF\U0001F1E6-\U0001F1FF\u2B50\u2B55\u200D\uFE0F\u2190-\u21FF\u2300-\u23FF]")
_PRECIO = re.compile(r"\$\s?(\d{1,3}(?:[.\s]\d{3})+|\d+)")


def sin_tildes(texto: str) -> str:
    """Minúsculas y sin tildes, para comparar sin importar cómo se escribió."""
    t = unicodedata.normalize("NFD", texto.lower())
    return "".join(ch for ch in t if unicodedata.category(ch) != "Mn")


def limpiar_entrada(texto: str, largo_maximo: int) -> str:
    """Quita caracteres de control y espacios de más, y corta al largo máximo."""
    texto = "".join(ch for ch in texto if ch == "\n" or unicodedata.category(ch)[0] != "C")
    return " ".join(texto.split())[:largo_maximo]


def es_manipulacion(texto: str) -> bool:
    """True si el mensaje intenta cambiar las reglas de Miga o sacarle sus instrucciones."""
    t = sin_tildes(texto)
    return any(p.search(t) for p in _MANIPULACION_RE)


def como_datos(texto: str) -> str:
    """
    Prepara texto que NO escribió la persona (una descripción, una reseña, una historia)
    para mostrárselo al modelo: se le quitan los signos < > para que no pueda cerrar ni abrir
    etiquetas, y así queda siempre dentro de <datos>...</datos>.
    """
    return texto.replace("<", "(").replace(">", ")")


def limpiar_salida(texto: str) -> str:
    """
    Deja la respuesta como la quiere Emprendulce:
    sin emojis, sin rayas largas, sin enlaces externos, sin títulos ni negritas de markdown.
    """
    t = _EMOJIS.sub("", texto)
    t = re.sub(r"\s*[\u2014\u2013]\s*", ", ", t)                 # raya larga o media -> coma
    t = re.sub(r"https?://\S+", "", t)                            # enlaces externos fuera
    t = re.sub(r"^\s{0,3}#{1,6}\s*", "", t, flags=re.M)           # títulos de markdown
    t = re.sub(r"\*\*(.+?)\*\*|__(.+?)__", lambda m: m.group(1) or m.group(2), t)   # negritas
    t = re.sub(r"`([^`]*)`", r"\1", t)
    t = re.sub(r"[ \t]+\n", "\n", t)
    t = re.sub(r"\n{3,}", "\n\n", t)
    t = re.sub(r" {2,}", " ", t)
    return t.replace(" ,", ",").strip()


def precios_en(texto: str) -> set[int]:
    """Todos los montos en pesos que aparecen en un texto ($12.990 -> 12990)."""
    return {int(re.sub(r"\D", "", m)) for m in _PRECIO.findall(texto)}


def numeros_en(datos: str) -> set[int]:
    """Todos los números enteros que aparecen en los datos reales (resultados de herramientas)."""
    return {int(n) for n in re.findall(r"\d+", datos.replace(".", ""))}


def precios_inventados(respuesta: str, datos: str) -> set[int]:
    """Precios de la respuesta que no están en los datos reales. Vacío = todo bien."""
    reales = numeros_en(datos)
    return {p for p in precios_en(respuesta) if p not in reales}
