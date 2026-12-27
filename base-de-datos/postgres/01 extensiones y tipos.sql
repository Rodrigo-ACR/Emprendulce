/* =====================================================================
   EMPRENDULCE, base de datos PostgreSQL
   Archivo 01: extensiones y tipos
   ---------------------------------------------------------------------
   Orden para correrlos: 01, 02, 03, 04 y (opcional) 05 con datos de prueba.
   Requiere PostgreSQL 16 o superior con PostGIS y pgvector.
   Con Docker ya viene todo: ver docker-compose.yml.
   ===================================================================== */

CREATE EXTENSION IF NOT EXISTS pgcrypto;   -- gen_random_uuid() y cifrado
CREATE EXTENSION IF NOT EXISTS citext;     -- correos sin importar mayúsculas
CREATE EXTENSION IF NOT EXISTS postgis;    -- ubicaciones y distancias (packs cerca)
CREATE EXTENSION IF NOT EXISTS vector;     -- pgvector: búsqueda por significado para Miga

CREATE SCHEMA IF NOT EXISTS emprendulce;
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;

/* ---------- Tipos (listas cerradas de valores) ---------- */
CREATE TYPE rol_usuario        AS ENUM ('cliente', 'pasteleria', 'admin');
CREATE TYPE metodo_dos_pasos   AS ENUM ('correo', 'app');
CREATE TYPE estado_postulacion AS ENUM ('recibida', 'en_revision', 'aprobada', 'rechazada');
CREATE TYPE estado_pasteleria  AS ENUM ('activa', 'pausada', 'vacaciones', 'suspendida');
CREATE TYPE nivel_merma        AS ENUM ('oro', 'plata', 'bronce');
CREATE TYPE tipo_entrega       AS ENUM ('retiro', 'despacho');
CREATE TYPE estado_pedido      AS ENUM ('pendiente_pago', 'pagado', 'aceptado', 'preparando',
                                        'listo', 'en_camino', 'entregado', 'cancelado');
CREATE TYPE estado_cotizacion  AS ENUM ('enviada', 'respondida', 'aceptada', 'rechazada', 'vencida');
CREATE TYPE estado_pago        AS ENUM ('iniciado', 'aprobado', 'rechazado', 'reembolsado');
CREATE TYPE estado_resena      AS ENUM ('publicada', 'oculta', 'reportada');
CREATE TYPE unidad_medida      AS ENUM ('g', 'kg', 'ml', 'l', 'unidad');
