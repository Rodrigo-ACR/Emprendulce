"""Conexiones a PostgreSQL, Redis y MongoDB, creadas una sola vez y compartidas."""
import atexit
import logging
from functools import lru_cache

import redis
from pgvector.psycopg import register_vector
from psycopg_pool import ConnectionPool
from pymongo import MongoClient

from .config import config

log = logging.getLogger("miga.bd")


def _preparar(conexion):
    """Esta parte se corre en cada conexión nueva: habilita el tipo vector y busca las tablas en los esquemas de cada servicio."""
    # El tipo vector está en el esquema común (emprendulce); las tablas, en el esquema de su servicio (archivo 30)
    conexion.execute("set search_path to miga, catalogo, usuarios, emprendulce, public")
    register_vector(conexion)
    conexion.commit()


@lru_cache
def postgres() -> ConnectionPool:
    """Pool de conexiones a PostgreSQL (máximo 5 a la vez)."""
    conninfo = (f"host={config.pg_host} port={config.pg_puerto} dbname={config.pg_base} "
                f"user={config.pg_usuario} password={config.pg_clave}")
    pool = ConnectionPool(conninfo, min_size=1, max_size=5, configure=_preparar, open=True)
    atexit.register(pool.close)      # al apagar Miga, cierra las conexiones ordenadamente
    return pool


@lru_cache
def cache() -> redis.Redis:
    """Cliente de Redis que devuelve texto (no bytes)."""
    return redis.Redis(host=config.redis_host, port=config.redis_puerto, password=config.redis_clave or None,
                       decode_responses=True, socket_timeout=3)


@lru_cache
def mongo():
    """Base de MongoDB de Emprendulce. Si Mongo no está, Miga sigue funcionando (solo no registra)."""
    return MongoClient(config.mongo_uri, serverSelectionTimeoutMS=2000).get_default_database("emprendulce")
