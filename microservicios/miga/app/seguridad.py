"""
Quién está hablando con Miga.

Aunque el BFF ya revisó el token, Miga lo vuelve a revisar (si alguien llegara directo al servicio,
igual no entra):
1. Verifica la firma del token de Firebase con las llaves públicas de Google.
2. Revisa que ese ingreso haya pasado por Usuarios (la marca de los dos pasos en Redis).
3. Busca a la persona en PostgreSQL: su nombre, su rol y su pastelería si tiene.
"""
from dataclasses import dataclass

import jwt
from fastapi import HTTPException, Request

from .bd import cache, postgres
from .config import config

# Cliente que baja y guarda las llaves públicas de Google (las renueva solo)
_llaves = jwt.PyJWKClient(config.jwk_uri, cache_keys=True, lifespan=3600)


@dataclass(frozen=True)
class Persona:
    id: str
    nombre: str
    rol: str                      # cliente, pasteleria o admin
    pasteleria_id: str | None
    token: str                    # se reenvía a Catálogo y Pedidos, que revisan sus propios permisos

    @property
    def primer_nombre(self) -> str:
        return self.nombre.split(" ")[0]


def _negar(estado: int, mensaje: str):
    """Corta la petición con un mensaje claro."""
    raise HTTPException(status_code=estado, detail=mensaje)


def persona_actual(request: Request) -> Persona:
    """Se usa en cada ruta de Miga (Depends). Devuelve la persona o responde 401/404."""
    # 1. ¿Viene un token y es válido?
    cabecera = request.headers.get("authorization", "")
    if not cabecera.lower().startswith("bearer "):
        _negar(401, "Inicia sesión para hablar con Miga.")
    token = cabecera[7:].strip()
    try:
        llave = _llaves.get_signing_key_from_jwt(token)
        datos = jwt.decode(token, llave.key, algorithms=["RS256"], audience=config.firebase_proyecto,
                           issuer=f"https://securetoken.google.com/{config.firebase_proyecto}",
                           options={"require": ["exp", "iat", "sub"]})
    except Exception:
        _negar(401, "Tu sesión venció. Vuelve a iniciar sesión.")

    # 2. ¿Pasó por Usuarios? La marca dice cómo entró: "codigo", "dispositivo" o "directo"
    nivel = cache().get(f"ed:2fa:ok:{datos['sub']}:{datos.get('auth_time')}")
    if nivel is None:
        _negar(401, "Falta la verificación en dos pasos.")
    nivel = nivel.decode() if isinstance(nivel, bytes) else nivel

    # 3. ¿Quién es?
    with postgres().connection() as c:
        fila = c.execute("""
            select u.id::text, u.nombre, u.rol::text, pa.id::text
            from usuarios u left join pastelerias pa on pa.usuario_id = u.id
            where u.firebase_uid = %s and u.eliminado_en is null""", (datos["sub"],)).fetchone()
    if not fila:
        _negar(404, "Completa tu registro para hablar con Miga.")
    # 4. Pastelerías y admin siempre necesitan el código: una marca "directo" (de cuando era clienta) no sirve
    if fila[2] in ("pasteleria", "admin") and nivel not in ("codigo", "dispositivo"):
        _negar(401, "Falta la verificación en dos pasos.")
    return Persona(id=fila[0], nombre=fila[1], rol=fila[2], pasteleria_id=fila[3], token=token)
