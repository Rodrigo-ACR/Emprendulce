"""
Prepara las fotos de productos para subirlas (lo llama fotos.ps1 subir, dentro de un contenedor de Python).

Qué hace:
1. Lee la lista (lista-fotos.csv) para saber a qué producto va cada imagen, por su nombre de archivo.
2. Convierte cada imagen igual que el panel web: la endereza, la achica a 1200 px como máximo,
   la guarda en .webp sin datos extra (GPS, cámara) y con un nombre al azar.
3. La deja en la carpeta de Archivos: productos/<id de la pastelería>/<nombre>.webp
4. Escribe fotos.sql para vincularlas: la primera es la principal si el producto no tenía,
   las demás quedan como fotos extra (máximo 4, como en el panel web).
5. Anota qué originales se usaron (procesadas.txt) para moverlos a "subidas" cuando todo termine bien.

Nombres de archivo: <archivo de la lista>.jpg para la principal y <archivo>-2.jpg ... -5.jpg para las extra.
Acepta .jpg, .jpeg, .png y .webp.
"""
import csv
import io
import os
import re
import sys
import uuid
from pathlib import Path

from PIL import Image, ImageOps

# ---------- Reglas (las mismas del panel web y del servicio de Archivos) ----------
LADO_MAXIMO = 1200          # píxeles del lado más largo
LADO_MINIMO = 200           # más chica no se acepta
MAXIMO_BYTES = 2 * 1024 * 1024
MAXIMO_EXTRA = 4            # fotos extra por producto
EXTENSIONES = {".jpg", ".jpeg", ".png", ".webp"}
UUID = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

# Carpetas (en el contenedor; se pueden cambiar para probar)
FOTOS = Path(os.environ.get("FOTOS", "/fotos"))     # donde la persona dejó las imágenes y la lista
DATOS = Path(os.environ.get("DATOS", "/datos"))     # carpeta de Archivos (Emprendulce\archivos)


def leer_lista():
    """Lee la lista y devuelve {archivo: fila}. Revisa que los ids sean UUID (van al SQL)."""
    ruta = FOTOS / "lista-fotos.csv"
    if not ruta.exists():
        sys.exit("No encuentro lista-fotos.csv: corre primero  fotos.ps1 lista")
    filas = {}
    with open(ruta, encoding="utf-8-sig", newline="") as f:
        for fila in csv.DictReader(f):
            if UUID.match(fila["producto_id"]) and UUID.match(fila["pasteleria_id"]):
                filas[fila["archivo"]] = fila
    return filas


def a_que_producto(nombre, lista):
    """
    "dona-rosa__torta-tres-leches" -> (archivo, 1) principal
    "dona-rosa__torta-tres-leches-2" -> (archivo, 2) extra
    Primero busca el nombre exacto (por si el producto termina en número), después con el -N.
    """
    if nombre in lista:
        return nombre, 1
    m = re.match(r"^(.*)-([2-5])$", nombre)
    if m and m.group(1) in lista:
        return m.group(1), int(m.group(2))
    return None, None


def convertir(ruta):
    """Abre, endereza, achica y convierte a .webp. Devuelve los bytes o lanza un error con el motivo."""
    with Image.open(ruta) as img:
        img = ImageOps.exif_transpose(img)   # la gira según cómo se sacó la foto
        if img.width < LADO_MINIMO or img.height < LADO_MINIMO:
            raise ValueError(f"muy chica ({img.width} x {img.height}); mínimo 200 x 200")
        tiene_transparencia = img.mode in ("RGBA", "LA") or (img.mode == "P" and "transparency" in img.info)
        img = img.convert("RGBA" if tiene_transparencia else "RGB")
        img.thumbnail((LADO_MAXIMO, LADO_MAXIMO), Image.LANCZOS)
        # Si queda pesada baja la calidad, igual que la web. Sin exif: no guarda GPS ni datos de la cámara.
        for calidad in (82, 70, 55):
            salida = io.BytesIO()
            img.save(salida, "WEBP", quality=calidad, method=6)
            if salida.tell() <= MAXIMO_BYTES:
                return salida.getvalue()
    raise ValueError("sigue pesando más de 2 MB después de convertirla")


def sql_principal(producto, url):
    """Si el producto no tiene foto principal, esta queda como principal; si ya tiene, pasa a extra."""
    return (f"update catalogo.productos set foto = '{url}', actualizado_en = now() where id = '{producto}' and foto is null;\n"
            + sql_extra(producto, url, solo_si_no_es_principal=True))


def sql_extra(producto, url, solo_si_no_es_principal=False):
    """Agrega una foto extra al final, solo si quedan lugares (máximo 4)."""
    condicion = f" and exists (select 1 from catalogo.productos where id = '{producto}' and foto <> '{url}')" if solo_si_no_es_principal else ""
    return (f"insert into archivos.producto_fotos (producto_id, foto, orden) "
            f"select '{producto}', '{url}', coalesce(max(orden), 0) + 1 from archivos.producto_fotos "
            f"where producto_id = '{producto}' having coalesce(max(orden), 0) < {MAXIMO_EXTRA}{condicion};\n")


def main():
    lista = leer_lista()

    # 1. Junta las imágenes por producto (la principal primero, después -2, -3...)
    por_producto, sin_dueno, ignoradas = {}, [], []
    for ruta in sorted(FOTOS.iterdir()):
        if not ruta.is_file() or ruta.name in ("lista-fotos.csv", "fotos.sql", "procesadas.txt"):
            continue
        if ruta.suffix.lower() not in EXTENSIONES:
            ignoradas.append(ruta.name)
            continue
        archivo, numero = a_que_producto(ruta.stem, lista)
        if archivo is None:
            sin_dueno.append(ruta.name)
            continue
        por_producto.setdefault(archivo, []).append((numero, ruta))

    # 2. Convierte, guarda y arma el SQL
    sql = ["-- Fotos de productos subidas con fotos.ps1 (generado, no editar)\nbegin;\n"]
    procesadas, listas, errores = [], 0, []
    for archivo, imagenes in por_producto.items():
        fila = lista[archivo]
        producto, pasteleria = fila["producto_id"], fila["pasteleria_id"]
        lugares = MAXIMO_EXTRA - int(fila["fotos_extra"] or 0) + (1 if fila["tiene_foto"] == "no" else 0)
        principal_libre = fila["tiene_foto"] == "no"
        for numero, ruta in sorted(imagenes):
            if lugares <= 0:
                errores.append(f"{ruta.name}: {fila['producto']} ya tiene todas sus fotos (1 principal + 4 extra)")
                continue
            try:
                datos = convertir(ruta)
            except Exception as e:   # imagen dañada, muy chica, formato raro
                errores.append(f"{ruta.name}: {e}")
                continue
            nombre = f"{uuid.uuid4()}.webp"
            destino = DATOS / "productos" / pasteleria / nombre
            destino.parent.mkdir(parents=True, exist_ok=True)
            destino.write_bytes(datos)
            url = f"/api/archivos/productos/{pasteleria}/{nombre}"
            sql.append(sql_principal(producto, url) if principal_libre else sql_extra(producto, url))
            principal_libre = False
            lugares -= 1
            listas += 1
            procesadas.append(ruta.name)
            print(f"  OK  {ruta.name}  ->  {fila['producto']} ({fila['pasteleria']}), {len(datos) // 1024} KB")
    sql.append("commit;\n")

    # 3. Guarda el SQL y la lista de originales usados
    (FOTOS / "fotos.sql").write_text("".join(sql), encoding="utf-8")
    (FOTOS / "procesadas.txt").write_text("\n".join(procesadas), encoding="utf-8")

    # 4. Resumen
    for n in sin_dueno:
        print(f"  ??  {n}: el nombre no calza con ningún producto de la lista")
    for n in ignoradas:
        print(f"  --  {n}: formato no aceptado (usa .jpg, .png o .webp)")
    for e in errores:
        print(f"  NO  {e}")
    print(f"\nListas: {listas}. Sin producto: {len(sin_dueno)}. Con problemas: {len(errores)}.")
    sys.exit(0 if listas > 0 else 2)


if __name__ == "__main__":
    main()
