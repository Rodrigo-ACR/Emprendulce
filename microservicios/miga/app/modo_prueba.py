"""
Modo prueba: Miga responde sin modelo de lenguaje (cuando no hay GROQ_API_KEY).

Usa las mismas herramientas y el mismo RAG que el modo con IA, pero decide cuál usar con palabras clave
y arma la respuesta con plantillas. Sirve para probar todo el sistema sin llaves ni internet.
"""
import re

from . import herramientas
from .guardias import sin_tildes
from .seguridad import Persona

# Palabras que suenan a "pregunta sobre cómo funciona" (van al RAG)
_INFO = ["cancel", "reembols", "devuel", "pago", "pagar", "webpay", "tarjeta", "despach", "envio", "retir", "horario", "abre",
         "cierra", "direccion", "donde queda", "donde esta", "alergi", "comision", "postul", "verificad", "dos pasos", "codigo",
         "estrella", "anticip", "boleta", "rechaz", "datos personales", "app", "que es", "como funciona", "como compro", "seguimiento"]
# Palabras que suenan a "busco algo para comprar"
_PRODUCTO = ["torta", "kuchen", "galleta", "cupcake", "brownie", "pie", "alfajor", "queque", "postre", "pastel", "dulce", "vegan",
             "gluten", "celiac", "cumple", "personas", "chocolate", "frutilla", "manjar", "limon", "nuez", "vainilla", "recomiend",
             "busco", "tienen", "hay algo", "barat", "rico", "producto"]


# Palabras que suenan a "quiero hacerlo yo" (van al recetario)
_RECETA = ["receta", "como hago", "como se hace", "como preparo", "como preparar", "como hacer", "ingredientes", "preparacion"]
# Raíces de palabras demasiado comunes para decidir cuál trozo calza mejor
_COMUNES = {"pedid", "puedo", "puede", "quier", "tiene", "neces", "pastel", "paste", "empre", "hacer", "donde", "cuand", "cuant"}


def _pesos(n) -> str:
    """19990 -> $19.990"""
    return "$" + f"{int(n):,}".replace(",", ".")


def _filtros(t: str) -> dict:
    """Saca filtros del texto: vegano, sin gluten, para cuántas personas y precio máximo."""
    f = {}
    if "vegan" in t:
        f["vegano"] = True
    if "sin gluten" in t or "celiac" in t:
        f["sin_gluten"] = True
    if m := re.search(r"(\d{1,3})\s*(personas|porciones)", t):
        f["personas"] = int(m.group(1))
    if m := re.search(r"(menos de|hasta|maximo|max)\s*\$?\s*([\d.]{3,9})", t):
        f["precio_maximo"] = int(m.group(2).replace(".", ""))
    return f


def responder_receta(persona: Persona, texto: str) -> dict:
    """
    Busca la receta en el recetario y arma la respuesta: una frase corta + la receta para el papelito.
    La usan el modo prueba y también el modo IA cuando el modelo no usa el recetario.
    """
    r = herramientas.ejecutar(persona, "buscar_receta", {"plato": texto})
    d = r["datos"]
    if "receta" not in d:
        return {"texto": "No tengo esa receta en mi recetario. Las que tengo son: " + ", ".join(d.get("recetas_disponibles", [])) + "."}
    receta = r["receta"]
    return {"texto": presentar_receta(receta, d["es_la_pedida"]), "receta": receta, "fuentes": r.get("fuentes", [])}


def presentar_receta(receta: dict, es_la_pedida: bool) -> str:
    """La frase que acompaña al papelito."""
    # "12" -> "12 porciones"; "24 galletas" queda igual
    porciones = receta["porciones"] + (" porciones" if receta["porciones"].isdigit() else "")
    if es_la_pedida:
        return f"Aquí tienes la receta de {receta['titulo'].lower()}, para {porciones.lower()}. Te la dejo en el papelito."
    return f"No tengo justo esa receta, pero tengo una parecida: {receta['titulo'].lower()}. Te la dejo en el papelito."


def es_pedido_de_receta(texto: str, contexto: list[dict]) -> bool:
    """
    True si piden una receta ("receta de...", "cómo hago...") o si siguen hablando de recetas
    ("y de kuchen", "y la de brownies") justo después de que Miga mostró una.
    """
    t = sin_tildes(texto)
    if any(p in t for p in _RECETA):
        return True
    anterior = next((m["content"] for m in reversed(contexto) if m["role"] == "assistant"), "")
    return bool(re.match(r"^(y|ahora|tambien|otra)\b", t)) and len(t) < 60 and ("papelito" in anterior or "receta" in sin_tildes(anterior))


def parece_receta(texto: str) -> bool:
    """True si un texto trae una receta escrita (ingredientes con cantidades), para atrapar recetas inventadas."""
    t = sin_tildes(texto)
    cantidades = re.findall(r"\d+\s?(g|gr|kg|ml|cc|cda|cdas|cdta|cucharadas?|cucharaditas?|tazas?)\b", t)
    return ("ingrediente" in t or "preparacion" in t or "procedimiento" in t) and len(cantidades) >= 2


def responder(persona: Persona, texto: str) -> dict:
    """Elige la herramienta, la corre y arma una respuesta corta con plantillas."""
    t = sin_tildes(texto)
    codigo = re.search(r"ed-?\s?(\d{3,8})", t)

    # 1. Un código de pedido: su estado
    if codigo:
        r = herramientas.ejecutar(persona, "estado_pedido", {"codigo": f"ED-{codigo.group(1)}"})
        d = r["datos"]
        if "error" in d:
            return {"texto": f"No pude ver ese pedido: {d['error']}"}
        return {"texto": f"Tu pedido {d['codigo']} de {d['pasteleria']} está {d['estado']}. Es para {d['entrega']}. Total: {_pesos(d['total'])}."}

    # 2. Pastelería: sus pedidos o sus productos
    if persona.rol == "pasteleria" and "pedido" in t:
        d = herramientas.ejecutar(persona, "pedidos_de_mi_tienda", {})["datos"]
        if "error" in d:
            return {"texto": f"No pude ver tus pedidos: {d['error']}"}
        partes = [f"Tienes {d['pedidos_activos']} pedido(s) activo(s)."]
        partes += [f"{n} {estado}." for estado, n in d["por_estado"].items()]
        if d["por_aceptar"]:
            partes.append("Por aceptar: " + "; ".join(f"{p['codigo']} para el {p['entrega']}" for p in d["por_aceptar"]) + ".")
        return {"texto": " ".join(partes)}
    if persona.rol == "pasteleria" and "producto" in t:
        d = herramientas.ejecutar(persona, "mis_productos", {})["datos"]
        if "error" in d:
            return {"texto": f"No pude ver tus productos: {d['error']}"}
        sin_foto = [p["nombre"] for p in d["productos"] if not p["tiene_foto"]]
        texto_r = f"Tienes {len(d['productos'])} productos, {sum(p['visible'] for p in d['productos'])} visibles en la tienda."
        if sin_foto:
            texto_r += f" Estos no tienen foto todavía: {', '.join(sin_foto[:5])}."
        return {"texto": texto_r}

    # 3. Clienta: sus pedidos
    if persona.rol == "cliente" and ("mis pedidos" in t or "mi pedido" in t or "mi compra" in t):
        d = herramientas.ejecutar(persona, "mis_pedidos", {})["datos"]
        if "error" in d:
            return {"texto": f"No pude ver tus pedidos: {d['error']}"}
        if not d["pedidos"]:
            return {"texto": "Todavía no tienes pedidos. Cuando compres algo, aquí te cuento cómo va."}
        return {"texto": "Tus últimos pedidos: " + "; ".join(f"{p['codigo']} de {p['pasteleria']}, {p['estado']}" for p in d["pedidos"]) + "."}

    # 4. Packs sorpresa
    if "pack" in t and persona.rol == "cliente":
        d = herramientas.ejecutar(persona, "ver_packs", {})["datos"]
        if not d.get("packs"):
            return {"texto": "Ahora no hay packs sorpresa cerca. Aparecen al final del día, cuando a las pastelerías les sobra algo."}
        # Cada pack con precio, dónde se retira y hasta qué hora (hora de Chile)
        def pack(k):
            t = f"{k['titulo']} de {k['pasteleria']} a {_pesos(k['precio'])}"
            if k.get("retiro_en"):
                t += f", se retira en {k['retiro_en']}"
            if k.get("retiro_hasta"):
                t += f" hasta el {k['retiro_hasta']}"
            return t
        return {"texto": "Packs sorpresa de hoy: " + "; ".join(pack(k) for k in d["packs"]) + "."}

    # 5. Recetas: del recetario de Miga, se muestran en el papelito
    if any(p in t for p in _RECETA):
        return responder_receta(persona, texto)

    # 6. Productos (si no es claramente una pregunta de cómo funciona)
    es_info = any(p in t for p in _INFO)
    if not es_info and any(p in t for p in _PRODUCTO):
        r = herramientas.ejecutar(persona, "buscar_productos", {"consulta": texto, **_filtros(t)})
        prods = r["datos"].get("productos", [])
        if not prods:
            return {"texto": "No encontré productos que calcen con eso. Prueba con otras palabras o sin tantos filtros."}
        lineas = [f"{p['producto']} de {p['pasteleria']}, desde {_pesos(min(int(x) for x in re.findall(r'\$(\d+)', p['tamanos_y_precios'])))}"
                  for p in prods]
        return {"texto": "Encontré estas opciones: " + "; ".join(lineas) + ". Toca una tarjeta para verla.", "tarjetas": r["tarjetas"]}

    # 7. Todo lo demás: preguntas frecuentes, políticas y pastelerías (RAG)
    r = herramientas.ejecutar(persona, "buscar_informacion", {"pregunta": texto})
    info = r["datos"].get("informacion", [])
    fuentes = r.get("fuentes", [])
    # Si el título de un trozo comparte una palabra con la pregunta ("cancelar" y "Cancelaciones"), ese va primero
    # (sin contar palabras que aparecen en casi todo, como "pedido" o "puedo")
    raices = {p[:5] for p in re.findall(r"[a-z]{5,}", t)} - _COMUNES
    orden = sorted(range(len(info)), key=lambda i: -sum(raiz in sin_tildes(info[i]["titulo"]) for raiz in raices))
    info = [info[i] for i in orden]
    fuentes = [fuentes[i] for i in orden if i < len(fuentes)]
    if not info:
        return {"texto": "No tengo esa información. Puedo ayudarte con productos, pedidos, pagos, despacho y las pastelerías de Emprendulce."}
    return {"texto": info[0]["texto"], "fuentes": fuentes[:2]}
