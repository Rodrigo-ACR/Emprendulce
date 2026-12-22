"""
Indexador: mantiene al día lo que Miga sabe, con embeddings en pgvector.

Cada minuto revisa:
1. Las preguntas frecuentes y políticas (archivos .md de la carpeta conocimiento): una fila por sección.
2. Las pastelerías activas: una fila con su dirección, horario, despacho e historia.
3. Los productos sin embedding (los nuevos, o los que Catálogo marcó al editarlos).

Para no gastar el cupo gratis de Gemini, cada trozo guarda un "hash" de su texto: si no cambió, no se recalcula.
Si cambia el modelo de embeddings (por ejemplo, se agrega la llave de Gemini), se recalcula todo.
"""
import hashlib
import json
import logging
import os
import re

from pgvector import Vector
from psycopg.types.json import Jsonb

from . import embeddings
from .bd import cache, postgres
from .config import config

log = logging.getLogger("miga.conocimiento")
CLAVE_MODELO = "ed:miga:modelo_embeddings"
DIAS = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"]


def _hash(*partes: str) -> str:
    """Huella corta del texto + el modelo: si algo cambia, cambia la huella."""
    return hashlib.sha256("\n".join(partes).encode()).hexdigest()[:24]


def leer_archivos() -> list[dict]:
    """
    Esta parte lee los .md de la carpeta conocimiento y los corta en secciones (## Título).
    La fuente es el nombre del archivo (preguntas o politicas).
    """
    trozos = []
    for nombre in sorted(os.listdir(config.carpeta_conocimiento)):
        fuente = nombre.removesuffix(".md")
        if not nombre.endswith(".md") or fuente not in ("preguntas", "politicas"):
            continue
        with open(os.path.join(config.carpeta_conocimiento, nombre), encoding="utf-8") as f:
            texto = f.read()
        for bloque in re.split(r"^## ", texto, flags=re.M)[1:]:
            titulo, _, contenido = bloque.partition("\n")
            contenido = " ".join(contenido.split())
            if titulo.strip() and contenido:
                trozos.append({"fuente": fuente, "titulo": titulo.strip()[:120], "contenido": contenido, "pasteleria_id": None})
    return trozos


def separar_receta(titulo: str, cuerpo: str) -> dict:
    """
    Esta parte separa una receta en sus partes: porciones, tiempo, dificultad, ingredientes, pasos y alérgenos.
    Así la web la puede mostrar ordenada en el papelito y Miga nunca tiene que inventar cantidades.
    """
    receta = {"titulo": titulo, "porciones": "", "tiempo": "", "dificultad": "", "ingredientes": [], "pasos": [], "alergenos": ""}
    parte = None
    for linea in (l.strip() for l in cuerpo.splitlines()):
        if not linea:
            continue
        if linea.startswith("Porciones:"):
            for trozo in linea.split("|"):
                clave, _, valor = trozo.partition(":")
                clave = sin_tildes_simple(clave.strip())
                if clave in ("porciones", "tiempo", "dificultad"):
                    receta[clave] = valor.strip()
        elif linea.startswith("Ingredientes:"):
            parte = "ingredientes"
        elif linea.startswith("Preparación:"):
            parte = "pasos"
        elif linea.startswith("Alérgenos:"):
            receta["alergenos"] = linea.partition(":")[2].strip()
            parte = None
        elif parte == "ingredientes" and linea.startswith("-"):
            receta["ingredientes"].append(linea.lstrip("- ").strip())
        elif parte == "pasos" and re.match(r"^\d+\.", linea):
            receta["pasos"].append(re.sub(r"^\d+\.\s*", "", linea))
    return receta


def sin_tildes_simple(texto: str) -> str:
    """'Preparación' -> 'preparacion' (para comparar nombres de campos)."""
    return texto.lower().translate(str.maketrans("áéíóú", "aeiou"))


def leer_recetas() -> list[dict]:
    """Lee recetas.md: una fila por receta, con la receta ya separada en partes dentro de metadata."""
    ruta = os.path.join(config.carpeta_conocimiento, "recetas.md")
    if not os.path.exists(ruta):
        return []
    with open(ruta, encoding="utf-8") as f:
        texto = f.read()
    trozos = []
    for bloque in re.split(r"^## ", texto, flags=re.M)[1:]:
        titulo, _, cuerpo = bloque.partition("\n")
        receta = separar_receta(titulo.strip(), cuerpo)
        if not receta["ingredientes"] or not receta["pasos"]:
            log.warning("La receta '%s' no tiene el formato esperado y se omite", titulo.strip())
            continue
        # Lo que se compara por significado: el nombre y los ingredientes
        contenido = f"Receta de {receta['titulo']}. Ingredientes: {'; '.join(receta['ingredientes'])}."
        trozos.append({"fuente": "receta", "titulo": receta["titulo"][:120], "contenido": contenido, "pasteleria_id": None,
                       "extra": {"receta": receta}})
    return trozos


def leer_pastelerias(c) -> list[dict]:
    """Esta parte arma un trozo por pastelería activa con lo que una clienta suele preguntar."""
    filas = c.execute("""
        select pa.id::text, pa.nombre, pa.slug, pa.direccion, pa.comuna, coalesce(pa.historia, ''), pa.costo_despacho,
               pa.radio_despacho_km, pa.verificada,
               coalesce((select string_agg(h.dia || ' ' || to_char(h.abre, 'HH24:MI') || '-' || to_char(h.cierra, 'HH24:MI'), ';' order by h.dia)
                         from horarios h where h.pasteleria_id = pa.id), '')
        from pastelerias pa where pa.estado = 'activa'""").fetchall()
    trozos = []
    for pid, nombre, slug, direccion, comuna, historia, costo, radio, verificada, horas in filas:
        horario = ", ".join(f"{DIAS[int(h.split(' ')[0])]} de {h.split(' ')[1].replace('-', ' a ')}" for h in horas.split(";") if h) or "sin horario publicado"
        despacho = "solo retiro en el local" if float(radio) == 0 else f"despacho hasta {float(radio):g} km por ${costo:,}".replace(",", ".")
        contenido = (f"{nombre} está en {direccion}, {comuna}. Horario: {horario}. Hace {despacho}. "
                     f"{'Es una pastelería verificada. ' if verificada else ''}{historia}").strip()
        trozos.append({"fuente": "pasteleria", "titulo": nombre[:120], "contenido": contenido, "pasteleria_id": pid,
                       "extra": {"slug": slug}})
    return trozos


def sincronizar_documentos(c) -> int:
    """
    Deja miga_documentos igual a los archivos + las pastelerías:
    borra los trozos que ya no existen o cambiaron, y agrega los nuevos con su embedding.
    Devuelve cuántos trozos calculó.
    """
    modelo = embeddings.modelo_actual()
    deseados = leer_archivos() + leer_recetas() + leer_pastelerias(c)
    for t in deseados:
        # La receta completa entra en la huella: si cambia un paso, se vuelve a guardar
        t["hash"] = _hash(t["fuente"], t["titulo"], t["contenido"], json.dumps(t.get("extra", {}), ensure_ascii=False, sort_keys=True), modelo)

    actuales = {h for (h,) in c.execute(
        "select metadata->>'hash' from miga_documentos where fuente in ('preguntas', 'politicas', 'pasteleria', 'receta')").fetchall()}
    hashes = {t["hash"] for t in deseados}
    # 1. Fuera lo viejo (incluye los de ejemplo de la base, que no tienen hash)
    c.execute("delete from miga_documentos where fuente in ('preguntas', 'politicas', 'pasteleria', 'receta') "
              "and (metadata->>'hash' is null or not (metadata->>'hash' = any(%s)))", (list(hashes),))
    # 2. Adentro lo nuevo
    nuevos = [t for t in deseados if t["hash"] not in actuales]
    vectores = embeddings.documentos([f"{t['titulo']}. {t['contenido']}" for t in nuevos])
    for t, v in zip(nuevos, vectores):
        c.execute("""insert into miga_documentos (fuente, pasteleria_id, titulo, contenido, embedding, metadata)
                     values (%s, %s, %s, %s, %s, %s)""",
                  (t["fuente"], t["pasteleria_id"], t["titulo"], t["contenido"], Vector(v),
                   Jsonb({"hash": t["hash"], "modelo": modelo, **t.get("extra", {})})))
    return len(nuevos)


def texto_producto(nombre, categoria, descripcion, vegano, sin_gluten, tamanos, pasteleria) -> str:
    """El texto que representa a un producto para buscarlo por significado."""
    marcas = " ".join(m for m, si in (("vegano", vegano), ("sin gluten", sin_gluten)) if si)
    return f"{nombre}. {categoria}. {marcas}. {descripcion or ''} Tamaños: {tamanos}. De {pasteleria}."


def sincronizar_productos(c, cuantos: int = 100) -> int:
    """Calcula el embedding de los productos que no tienen (hasta 'cuantos' por vuelta)."""
    filas = c.execute("""
        select pr.id, pr.nombre, ca.nombre, pr.descripcion, pr.es_vegano, pr.sin_gluten,
               coalesce((select string_agg(t.nombre, ', ') from tamanos_producto t where t.producto_id = pr.id), ''),
               pa.nombre
        from productos pr join categorias ca on ca.id = pr.categoria_id join pastelerias pa on pa.id = pr.pasteleria_id
        where pr.embedding is null and pr.eliminado_en is null
        limit %s""", (cuantos,)).fetchall()
    if not filas:
        return 0
    vectores = embeddings.documentos([texto_producto(*f[1:]) for f in filas])
    for f, v in zip(filas, vectores):
        c.execute("update productos set embedding = %s where id = %s", (Vector(v), f[0]))
    return len(filas)


def sincronizar() -> dict:
    """
    Una vuelta completa del indexador. Si cambió el modelo de embeddings, primero borra los
    vectores viejos de los productos para que se recalculen con el modelo nuevo.
    """
    modelo = embeddings.modelo_actual()
    with postgres().connection() as c:
        if cache().get(CLAVE_MODELO) != modelo:
            c.execute("update productos set embedding = null")
            cache().set(CLAVE_MODELO, modelo)
            log.info("Modelo de embeddings: %s (se recalcula todo)", modelo)
        docs = sincronizar_documentos(c)
        prods = sincronizar_productos(c)
        c.commit()
    if docs or prods:
        log.info("Indexados: %s trozos de conocimiento y %s productos", docs, prods)
    return {"documentos": docs, "productos": prods, "modelo": modelo}


def buscar(pregunta: str, pasteleria_id: str | None = None, cuantos: int = 4,
           fuentes: tuple[str, ...] = ("preguntas", "politicas", "pasteleria")) -> list[dict]:
    """
    El "R" del RAG: los trozos de conocimiento más parecidos a la pregunta, solo los que pasan el umbral.
    fuentes: de dónde buscar (por defecto preguntas, políticas y pastelerías; las recetas se buscan aparte).
    Si no hay embedding de la pregunta (Gemini sin cupo), busca por palabras con el buscador de PostgreSQL.
    """
    vector = embeddings.pregunta(pregunta)
    vector = Vector(vector) if vector is not None else None   # así PostgreSQL lo recibe como tipo vector
    # Consulta de palabras en español con "o" entre ellas: "cancelar pedido" -> cancel | ped
    # (el título pesa más que el contenido)
    palabras = """to_tsquery('spanish', coalesce(nullif(array_to_string(tsvector_to_array(to_tsvector('spanish', %(q)s)), ' | '), ''), 'zzzz'))"""
    documento = "setweight(to_tsvector('spanish', titulo), 'A') || setweight(to_tsvector('spanish', contenido), 'B')"
    with postgres().connection() as c:
        if vector is not None:
            # Búsqueda híbrida: parecido por significado + un extra si comparte palabras con la pregunta
            filas = c.execute(f"""
                select id::text, fuente, titulo, contenido,
                       (1 - (embedding <=> %(v)s)) + 0.5 * ts_rank({documento}, {palabras}) puntaje, metadata->>'slug', metadata
                from miga_documentos
                where fuente = any(%(f)s) and (pasteleria_id is null or %(pa)s::uuid is null or pasteleria_id = %(pa)s::uuid)
                order by puntaje desc limit %(n)s""", {"v": vector, "q": pregunta, "pa": pasteleria_id, "n": cuantos, "f": list(fuentes)}).fetchall()
            minimo = embeddings.umbral()
        else:
            # Sin embedding de la pregunta: solo por palabras
            filas = c.execute(f"""
                select id::text, fuente, titulo, contenido, ts_rank({documento}, {palabras}) puntaje, metadata->>'slug', metadata
                from miga_documentos where fuente = any(%(f)s) and {documento} @@ {palabras}
                order by puntaje desc limit %(n)s""", {"q": pregunta, "n": cuantos, "f": list(fuentes)}).fetchall()
            minimo = 0.0
    return [{"id": f[0], "fuente": f[1], "titulo": f[2], "contenido": f[3], "parecido": round(float(f[4]), 3), "slug": f[5],
             "receta": (f[6] or {}).get("receta")}
            for f in filas if float(f[4]) >= minimo]
