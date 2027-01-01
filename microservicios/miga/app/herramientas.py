"""
Herramientas de Miga: lo que puede consultar de verdad, según quién le habla.

- Clienta: buscar productos, ver un producto, ver packs sorpresa, sus pedidos y el estado de uno, y buscar información.
- Pastelería: sus pedidos, sus productos, el estado de un pedido suyo y buscar información.
- Admin: buscar información.

Reglas:
- Todas son de solo lectura: Miga no compra, no paga ni cambia nada.
- Los pedidos y el panel se piden a Pedidos y Catálogo con el token de la persona,
  así esos servicios aplican sus propios permisos (una pastelería nunca ve lo de otra).
- Lo que devuelven pasa por guardias.como_datos antes de llegar al modelo.
"""
import json
import logging
import re
from datetime import datetime
from zoneinfo import ZoneInfo

import httpx
from pgvector import Vector

from . import conocimiento, embeddings
from .bd import postgres
from .config import config
from .guardias import como_datos
from .seguridad import Persona

log = logging.getLogger("miga.herramientas")
SANTIAGO = ZoneInfo("America/Santiago")
ESTADOS = {"pendiente_pago": "esperando el pago", "pagado": "pagado, esperando que la pastelería lo acepte", "aceptado": "aceptado",
           "preparando": "en preparación", "listo": "listo", "en_camino": "en camino", "entregado": "entregado", "cancelado": "cancelado"}


class ErrorHerramienta(Exception):
    """Algo salió mal al consultar (servicio caído, sin permiso). El mensaje es para el modelo."""


# ------------------------------------------------------------------ llamadas a otros servicios

def cliente_http() -> httpx.Client:
    """Cliente para hablar con Catálogo y Pedidos (en las pruebas se reemplaza por uno falso)."""
    return httpx.Client(timeout=8)


def _get(url: str, persona: Persona | None = None, params: dict | None = None):
    """GET a otro microservicio, con el token de la persona si hace falta. Devuelve el JSON."""
    cabeceras = {"Authorization": f"Bearer {persona.token}"} if persona else {}
    try:
        with cliente_http() as c:
            r = c.get(url, headers=cabeceras, params=params)
    except httpx.HTTPError as e:
        log.warning("No respondió %s: %s", url, e)
        raise ErrorHerramienta("El servicio no está disponible ahora.")
    if r.status_code == 404:
        raise ErrorHerramienta("No existe o no es tuyo.")
    if r.status_code >= 400:
        raise ErrorHerramienta("No se pudo consultar.")
    return r.json()


def _fecha(iso: str | None) -> str:
    """'2026-12-22T15:00:00Z' -> 'martes 22 de diciembre, 12:00' (hora de Chile)."""
    if not iso:
        return ""
    dias = ["lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo"]
    meses = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"]
    d = datetime.fromisoformat(iso.replace("Z", "+00:00")).astimezone(SANTIAGO)
    return f"{dias[d.weekday()]} {d.day} de {meses[d.month - 1]}, {d:%H:%M}"


def _color(promedio: float, total: int) -> str:
    """Mismo color de estrellas que Catálogo y la web."""
    if total == 0:
        return "sin_resenas"
    return "ultra" if promedio >= 4.8 else "verde" if promedio >= 4.0 else "amarillo" if promedio >= 3.0 else "rojo"


# ------------------------------------------------------------------ herramientas

def buscar_productos(persona: Persona, consulta: str, vegano: bool = False, sin_gluten: bool = False,
                     precio_maximo: int | None = None, personas: int | None = None) -> dict:
    """
    Busca productos por significado (embeddings de productos) con filtros.
    Si no hay embedding de la pregunta, busca por palabras. Devuelve tarjetas iguales a las del catálogo.
    """
    vector = embeddings.pregunta(consulta)
    filtros = ["pr.visible", "pr.eliminado_en is null", "pa.estado = 'activa'"]
    p: dict = {"q": consulta}
    if vegano:
        filtros.append("pr.es_vegano")
    if sin_gluten:
        filtros.append("pr.sin_gluten")
    if precio_maximo:
        filtros.append("exists (select 1 from tamanos_producto t2 where t2.producto_id = pr.id and t2.precio <= %(max)s)")
        p["max"] = int(precio_maximo)
    if personas:
        filtros.append("exists (select 1 from tamanos_producto t3 where t3.producto_id = pr.id and coalesce(t3.porciones, 0) >= %(personas)s)")
        p["personas"] = int(personas)
    if vector is not None:
        p["v"] = Vector(vector)
        orden = "pr.embedding <=> %(v)s nulls last"
    else:
        orden = "ts_rank(to_tsvector('spanish', pr.nombre || ' ' || coalesce(pr.descripcion, '')), plainto_tsquery('spanish', %(q)s)) desc"
    sql = f"""
        select pr.id::text, pr.nombre, pr.foto, ca.slug, ca.icono, pr.es_vegano, pr.sin_gluten, min(t.precio),
               pa.nombre, pa.slug, pa.verificada, pa.promedio_estrellas, pa.total_resenas, pa.nivel,
               string_agg(t.nombre || ' $' || t.precio, ', ' order by t.precio), pr.slug
        from productos pr
        join pastelerias pa on pa.id = pr.pasteleria_id
        join categorias ca on ca.id = pr.categoria_id
        join tamanos_producto t on t.producto_id = pr.id
        where {' and '.join(filtros)}
        group by pr.id, ca.id, pa.id
        order by {orden} limit 4"""
    with postgres().connection() as c:
        filas = c.execute(sql, p).fetchall()
    tarjetas = [{
        "id": f[0], "nombre": f[1], "slug": f[15], "foto": f[2], "categoria": f[3], "icono": f[4], "vegano": f[5], "sinGluten": f[6],
        "precioDesde": f[7], "distanciaKm": None,
        "pasteleria": {"nombre": f[8], "slug": f[9], "verificada": f[10], "promedio": float(f[11]), "totalResenas": f[12],
                       "colorEstrellas": _color(float(f[11]), f[12]), "nivel": f[13]},
    } for f in filas]
    # Para el modelo: lo justo y necesario
    resumen = [{"id": f[0], "producto": f[1], "pasteleria": f[8], "tamanos_y_precios": f[14], "vegano": f[5], "sin_gluten": f[6],
                "estrellas": float(f[11])} for f in filas]
    return {"datos": {"productos": resumen} if resumen else {"productos": [], "nota": "No hay productos que calcen."},
            "tarjetas": tarjetas}


def ver_producto(persona: Persona, producto_id: str) -> dict:
    """Detalle de un producto (tamaños, alérgenos, días de anticipación), pedido a Catálogo."""
    if not re.fullmatch(r"[0-9a-f-]{36}", producto_id or ""):
        raise ErrorHerramienta("Ese id de producto no es válido.")
    d = _get(f"{config.catalogo_url}/catalogo/productos/{producto_id}")
    return {"datos": {
        "producto": d["nombre"], "pasteleria": d["pasteleria"]["nombre"], "descripcion": d.get("descripcion"),
        "tamanos": [{"nombre": t["nombre"], "porciones": t.get("porciones"), "precio": t["precio"]} for t in d["tamanos"]],
        "alergenos": [a["nombre"] for a in d.get("alergenos", [])], "dias_anticipacion": d.get("diasAnticipo", 0),
        "se_puede_personalizar": d.get("personalizable", False)}}


def _hora_chile(fecha):
    """Convierte la fecha del catalogo a hora de Chile (sirve si viene en UTC con Z o ya con -03:00)."""
    from datetime import datetime
    from zoneinfo import ZoneInfo
    # Si el pack no trae fecha, no hay nada que convertir
    if not fecha:
        return None
    # La Z del final indica UTC
    utc = datetime.fromisoformat(fecha.replace("Z", "+00:00"))
    # Cambia a la zona de Santiago (considera el horario de verano)
    return utc.astimezone(ZoneInfo("America/Santiago")).strftime("%d-%m-%Y a las %H:%M")

def _donde_retirar(k: dict) -> str | None:
    """'Av. Concha y Toro 1234, Puente Alto' con la dirección y comuna del pack (None si el catálogo no las trae)."""
    partes = [x for x in (k.get("direccion"), k.get("comuna")) if x]
    return ", ".join(partes) or None


def ver_packs(persona: Persona) -> dict:
    """Packs sorpresa vigentes cerca (Catálogo), con dónde y hasta qué hora se retiran."""
    packs = _get(f"{config.catalogo_url}/catalogo/packs")
    # Catalogo entrega 'pasteleria' como texto con el nombre, y la dirección pública de la pastelería
    return {"datos": {"packs": [{"titulo": k.get("titulo"), "pasteleria": k.get("pasteleria"),
                                 "precio": k.get("precio"), "precio_original": k.get("precioOriginal"),
                                 "disponibles": k.get("disponibles"), "retiro_en": _donde_retirar(k),
                                 "retiro_hasta": _hora_chile(k.get("retiroHasta"))} for k in packs[:5]]
                      or [], "nota": None if packs else "Ahora no hay packs sorpresa cerca."}}


def mis_pedidos(persona: Persona) -> dict:
    """Los últimos pedidos de la clienta (Pedidos, con su token)."""
    pedidos = _get(f"{config.pedidos_url}/pedidos/mios", persona)
    return {"datos": {"pedidos": [{"codigo": p["codigo"], "pasteleria": p["pasteleria"], "estado": ESTADOS.get(p["estado"], p["estado"]),
                                   "total": p["total"]} for p in pedidos[:5]]} if pedidos else {"pedidos": [], "nota": "Todavía no tiene pedidos."}}


def estado_pedido(persona: Persona, codigo: str) -> dict:
    """Estado de un pedido por su código (Pedidos revisa que sea de la persona o de su pastelería)."""
    codigo = (codigo or "").upper().strip()
    if not re.fullmatch(r"ED-\d{3,8}", codigo):
        raise ErrorHerramienta("El código de pedido tiene la forma ED-12345.")
    p = _get(f"{config.pedidos_url}/pedidos/{codigo}", persona)
    return {"datos": {"codigo": p["codigo"], "pasteleria": p["pasteleria"], "estado": ESTADOS.get(p["estado"], p["estado"]),
                      "entrega": f"{'despacho' if p['tipo_entrega'] == 'despacho' else 'retiro'} el {_fecha(p['entrega_programada'])}",
                      "productos": [f"{i['cantidad']} x {i['nombre']}" for i in p["items"]], "total": p["total"]}}


def pedidos_de_mi_tienda(persona: Persona) -> dict:
    """Para la pastelería: cuántos pedidos tiene en cada estado y los que esperan ser aceptados."""
    lista = _get(f"{config.pedidos_url}/pedidos/panel", persona)
    activos = [p for p in lista if p["estado"] not in ("entregado", "cancelado")]
    cuenta: dict[str, int] = {}
    for p in activos:
        cuenta[ESTADOS.get(p["estado"], p["estado"])] = cuenta.get(ESTADOS.get(p["estado"], p["estado"]), 0) + 1
    return {"datos": {
        "pedidos_activos": len(activos), "por_estado": cuenta,
        "por_aceptar": [{"codigo": p["codigo"], "entrega": _fecha(p["entrega_programada"]),
                         "productos": [f"{i['cantidad']} x {i['nombre']}" for i in p["items"]],
                         "alergia": como_datos(p["alergia_avisada"]) if p.get("alergia_avisada") else None}
                        for p in activos if p["estado"] == "pagado"][:5]}}


def mis_productos(persona: Persona) -> dict:
    """Para la pastelería: sus productos (Catálogo, con su token)."""
    lista = _get(f"{config.catalogo_url}/catalogo/panel/productos", persona)
    return {"datos": {"productos": [{"nombre": p["nombre"], "visible": p["visible"], "precio_desde": p["precioDesde"],
                                     "tiene_foto": bool(p.get("foto"))} for p in lista]}}


def buscar_informacion(persona: Persona, pregunta: str) -> dict:
    """RAG: preguntas frecuentes, políticas y datos de las pastelerías (dirección, horario, despacho)."""
    trozos = conocimiento.buscar(pregunta, cuantos=4)
    return {"datos": {"informacion": [{"titulo": t["titulo"], "texto": como_datos(t["contenido"])} for t in trozos]}
            if trozos else {"informacion": [], "nota": "No hay información sobre eso en Emprendulce."},
            "fuentes": [{"titulo": t["titulo"], "fuente": t["fuente"], "slug": t["slug"]} for t in trozos]}


# Palabras que no dicen qué receta se busca ("dame la receta de...", "cómo hago...")
_GENERICAS = {"receta", "recetas", "hacer", "hago", "preparo", "preparar", "quiero", "quisiera", "dame", "como", "cómo",
              "para", "casera", "casero", "rica", "rico", "facil", "fácil", "simple", "personas", "porciones"}


def _raices(texto: str) -> set[str]:
    """Las primeras 5 letras de cada palabra importante (sin tildes): 'alfajores' -> 'alfaj'."""
    t = texto.lower().translate(str.maketrans("áéíóúü", "aeiouu"))
    return {p[:5] for p in re.findall(r"[a-zñ]{4,}", t) if p not in _GENERICAS}


def buscar_receta(persona: Persona, plato: str) -> dict:
    """
    Busca una receta en el recetario de Miga (conocimiento/recetas.md).
    Devuelve la receta completa (para el papelito) y si es justo la pedida o solo una parecida.
    Si no hay ninguna, devuelve la lista de recetas que sí hay. Nunca se inventa una receta.
    """
    with postgres().connection() as c:
        disponibles = [t for (t,) in c.execute("select titulo from miga_documentos where fuente = 'receta' order by titulo").fetchall()]
    trozos = conocimiento.buscar(plato, cuantos=1, fuentes=("receta",))
    if not trozos or not trozos[0].get("receta"):
        return {"datos": {"nota": "Esa receta no está en el recetario de Miga.", "recetas_disponibles": disponibles}}
    receta = trozos[0]["receta"]
    pedidas = _raices(plato)
    exacta = bool(pedidas) and pedidas <= _raices(receta["titulo"] + " " + " ".join(receta["ingredientes"]))
    return {"datos": {"receta": {k: (como_datos(v) if isinstance(v, str) else [como_datos(x) for x in v]) for k, v in receta.items()},
                      "es_la_pedida": exacta,
                      "nota": None if exacta else "No está la receta pedida; esta es la más parecida del recetario."},
            "receta": receta,
            "fuentes": [{"titulo": receta["titulo"], "fuente": "receta", "slug": None}]}


# ------------------------------------------------------------------ catálogo de herramientas por rol

def _esquema(nombre: str, descripcion: str, propiedades: dict | None = None, requeridas: list | None = None) -> dict:
    """Arma la descripción de una herramienta en el formato que entienden Groq y OpenAI."""
    return {"type": "function", "function": {"name": nombre, "description": descripcion, "parameters": {
        "type": "object", "properties": propiedades or {}, "required": requeridas or [], "additionalProperties": False}}}


_TEXTO = {"type": "string", "maxLength": 200}
HERRAMIENTAS = {
    "buscar_productos": (buscar_productos, _esquema(
        "buscar_productos", "Busca productos a la venta en las pastelerías de Emprendulce. Úsala para cualquier pregunta sobre qué hay, precios o recomendaciones.",
        {"consulta": {**_TEXTO, "description": "Qué busca, en palabras simples. Ej: torta de chocolate"},
         "vegano": {"type": "boolean"}, "sin_gluten": {"type": "boolean"},
         "precio_maximo": {"type": "integer", "minimum": 500, "maximum": 1000000},
         "personas": {"type": "integer", "minimum": 1, "maximum": 200, "description": "Para cuántas personas"}}, ["consulta"])),
    "ver_producto": (ver_producto, _esquema(
        "ver_producto", "Detalle de un producto que apareció en buscar_productos: tamaños, alérgenos y días de anticipación.",
        {"producto_id": {"type": "string", "description": "id del producto (de las tarjetas)"}}, ["producto_id"])),
    "ver_packs": (ver_packs, _esquema("ver_packs", "Packs sorpresa (Merma Cero) disponibles hoy.")),
    "mis_pedidos": (mis_pedidos, _esquema("mis_pedidos", "Los últimos pedidos de la clienta que está hablando.")),
    "estado_pedido": (estado_pedido, _esquema(
        "estado_pedido", "Estado de un pedido por su código (ED-12345).", {"codigo": {"type": "string", "maxLength": 12}}, ["codigo"])),
    "pedidos_de_mi_tienda": (pedidos_de_mi_tienda, _esquema("pedidos_de_mi_tienda", "Resumen de los pedidos activos de la pastelería que está hablando.")),
    "mis_productos": (mis_productos, _esquema("mis_productos", "Los productos de la pastelería que está hablando.")),
    "buscar_receta": (buscar_receta, _esquema(
        "buscar_receta", "Busca una receta de pastelería en el recetario de Miga (ingredientes, cantidades y pasos). Úsala siempre que pidan una receta o cómo preparar algo.",
        {"plato": {**_TEXTO, "description": "Qué receta busca. Ej: torta tres leches"}}, ["plato"])),
    "buscar_informacion": (buscar_informacion, _esquema(
        "buscar_informacion", "Busca en las preguntas frecuentes, políticas (cancelaciones, reembolsos, pagos, despacho) y datos de las pastelerías (dirección, horario).",
        {"pregunta": _TEXTO}, ["pregunta"])),
}
POR_ROL = {
    "cliente": ["buscar_productos", "ver_producto", "ver_packs", "mis_pedidos", "estado_pedido", "buscar_receta", "buscar_informacion"],
    "pasteleria": ["pedidos_de_mi_tienda", "mis_productos", "estado_pedido", "buscar_productos", "buscar_receta", "buscar_informacion"],
    "admin": ["buscar_informacion", "buscar_productos", "buscar_receta"],
}


def esquemas_para(rol: str) -> list[dict]:
    """Las herramientas que puede usar este rol (las demás ni siquiera se le muestran al modelo)."""
    return [HERRAMIENTAS[n][1] for n in POR_ROL.get(rol, [])]


def ejecutar(persona: Persona, nombre: str, argumentos: dict) -> dict:
    """
    Corre una herramienta pedida por el modelo, revisando primero que el rol la tenga permitida.
    Nunca lanza: si algo falla, devuelve {"datos": {"error": ...}} para que el modelo lo explique.
    """
    if nombre not in POR_ROL.get(persona.rol, []):
        return {"datos": {"error": "Esa consulta no está disponible para ti."}}
    funcion = HERRAMIENTAS[nombre][0]
    permitidos = set(HERRAMIENTAS[nombre][1]["function"]["parameters"]["properties"])
    argumentos = {k: v for k, v in (argumentos or {}).items() if k in permitidos and v is not None}
    try:
        return funcion(persona, **argumentos)
    except ErrorHerramienta as e:
        return {"datos": {"error": str(e)}}
    except (TypeError, ValueError) as e:
        log.info("Argumentos raros para %s: %s", nombre, e)
        return {"datos": {"error": "Faltan datos para esa consulta."}}


def _todo_como_datos(valor):
    """Pasa por como_datos cada texto del resultado (nombres, descripciones, historias), sin importar dónde esté."""
    if isinstance(valor, str):
        return como_datos(valor)
    if isinstance(valor, dict):
        return {k: _todo_como_datos(v) for k, v in valor.items()}
    if isinstance(valor, (list, tuple)):
        return [_todo_como_datos(v) for v in valor]
    return valor


def a_texto(resultado: dict) -> str:
    """
    El resultado como JSON compacto para el modelo.
    Todo texto que viene de la base (lo escribieron pastelerías o clientas) se limpia aquí,
    así ninguno puede cerrar la etiqueta <datos> y hacerse pasar por instrucciones.
    """
    return json.dumps(_todo_como_datos(resultado.get("datos", {})), ensure_ascii=False, default=str)
