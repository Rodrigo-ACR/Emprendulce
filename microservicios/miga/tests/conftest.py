"""
Preparación de las pruebas de Miga:
- Llaves RSA propias y un servidor local de "llaves públicas" (como el de Google) para firmar tokens de prueba.
- PostgreSQL y Redis locales de prueba (base ed, Redis en el puerto 6380).
- MongoDB simulado (mongomock): no hace falta tener Mongo.
"""
import json
import os
import threading
import time
from http.server import BaseHTTPRequestHandler, HTTPServer

import jwt
import mongomock
import pytest
from cryptography.hazmat.primitives.asymmetric import rsa

# --- Llaves y servidor de llaves públicas (antes de importar la app, que lee la configuración) ---
_LLAVE = rsa.generate_private_key(public_exponent=65537, key_size=2048)
_JWK = json.loads(jwt.algorithms.RSAAlgorithm.to_jwk(_LLAVE.public_key()))
_JWK.update({"kid": "prueba", "alg": "RS256", "use": "sig"})


class _Llaves(BaseHTTPRequestHandler):
    def do_GET(self):
        cuerpo = json.dumps({"keys": [_JWK]}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(cuerpo)

    def log_message(self, *a):
        pass


_servidor = HTTPServer(("127.0.0.1", 0), _Llaves)
threading.Thread(target=_servidor.serve_forever, daemon=True).start()

os.environ.update({
    "PG_HOST": "localhost", "PG_PUERTO": "5432", "PG_BASE": "ed", "PG_USUARIO": os.environ.get("PG_USUARIO_PRUEBA", "emprendulce"), "PG_CLAVE": os.environ.get("PG_CLAVE_PRUEBA", "prueba"),
    "REDIS_HOST": "localhost", "REDIS_PUERTO": "6380", "REDIS_CLAVE": "prueba",
    "FIREBASE_PROJECT_ID": "proyecto-prueba", "JWK_URI": f"http://127.0.0.1:{_servidor.server_port}/",
    "GROQ_API_KEY": "", "GEMINI_API_KEY": "", "MIGA_LIMITE_DIARIO": "40",
})

from app import bd  # noqa: E402  (se importa después de configurar)

_mongo = mongomock.MongoClient().get_database("emprendulce")
bd.mongo.cache_clear()
bd.mongo = lambda: _mongo   # MongoDB simulado


def token(uid: str, auth_time: int = 100, verificado: bool = True) -> str:
    """Token como los de Firebase, firmado con la llave de prueba. Si verificado, deja la marca de dos pasos."""
    if verificado:
        bd.cache().set(f"ed:2fa:ok:{uid}:{auth_time}", "codigo")
        _dejar_persona(uid)
    ahora = int(time.time())
    return jwt.encode({"iss": "https://securetoken.google.com/proyecto-prueba", "aud": "proyecto-prueba", "sub": uid,
                       "auth_time": auth_time, "iat": ahora, "exp": ahora + 3600}, _LLAVE, algorithm="RS256",
                      headers={"kid": "prueba"})


def _dejar_persona(uid: str):
    """Hace lo que hace Usuarios al iniciar sesión: deja ed:persona:<uid> en Redis (sacado de los datos de prueba)."""
    import json
    with bd.postgres().connection() as c:
        fila = c.execute("select id::text, nombre, correo::text, rol::text, pasteleria_id::text from emprendulce.usuarios where firebase_uid = %s",
                         (uid,)).fetchone()
    if fila:
        bd.cache().set(f"ed:persona:{uid}", json.dumps({"id": fila[0], "nombre": fila[1], "correo": fila[2],
                                                        "rol": fila[3], "pasteleriaId": fila[4]}))


@pytest.fixture
def mongo_prueba():
    return _mongo


@pytest.fixture(autouse=True)
def limpiar_redis():
    """Cada prueba parte sin memoria ni contadores de Miga."""
    for clave in bd.cache().scan_iter("ed:miga:limite:*"):
        bd.cache().delete(clave)
    for clave in bd.cache().scan_iter("ed:miga:contexto:*"):
        bd.cache().delete(clave)
    yield
