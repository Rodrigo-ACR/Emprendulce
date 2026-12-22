import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useCarrito } from '../../hooks/useCarrito.jsx';
import { pesos } from '../../utils/formato.js';

const Marco = styled.div`
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: var(--esp-5);
  align-items: start;
  h1 { font-size: var(--tam-xl); margin-bottom: var(--esp-4); }
  @media (max-width: 860px) { grid-template-columns: 1fr; }
`;
const Lista = styled.div`
  display: grid;
  gap: var(--esp-3);
  .item { display: grid; grid-template-columns: 64px 1fr auto auto; gap: var(--esp-3); align-items: center; background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-3); }
  .item h3 { font-size: var(--tam-m); }
  .item p { margin: 0; font-size: var(--tam-s); color: var(--color-texto-suave); }
  .cantidad { display: flex; align-items: center; gap: var(--esp-2); }
  .cantidad button { width: 32px; height: 32px; border-radius: 50%; border: 1.5px solid var(--color-borde); background: var(--color-fondo); font-weight: 700; }
  .quitar { border: none; background: none; padding: 6px; }
  @media (max-width: 560px) { .item { grid-template-columns: 48px 1fr; } .cantidad, .precio { grid-column: 2; } }
`;
const Resumen = styled.aside`
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-l);
  padding: var(--esp-4);
  display: grid;
  gap: var(--esp-3);
  position: sticky;
  top: calc(var(--alto-barra) + var(--esp-4));
  .fila { display: flex; justify-content: space-between; }
  .total { font-family: var(--fuente-botones); font-size: var(--tam-l); font-weight: 700; }
  small { color: var(--color-texto-suave); }
`;

export default function Carrito() {
  const { pasteleria, items, subtotal, cambiarCantidad, quitar, vaciar } = useCarrito();
  const ir = useNavigate();
  const [params] = useSearchParams();

  if (!items.length) {
    return (
      <>
        {params.get('pago') === 'anulado' && <p role="status" style={{ textAlign: 'center' }}>Anulaste el pago. Tu carrito sigue guardado.</p>}
        <Estado icono="cupcake" texto="Tu carrito está vacío." />
        <div style={{ display: 'flex', justifyContent: 'center' }}><Boton as={Link} to="/buscar">Ver productos</Boton></div>
      </>
    );
  }

  return (
    <Marco>
      <section>
        <h1>Tu carrito</h1>
        {params.get('pago') === 'anulado' && <p role="status">Anulaste el pago. Puedes intentarlo de nuevo cuando quieras.</p>}
        <p style={{ marginTop: 0 }}>De <Link to={`/p/${pasteleria.slug}`} style={{ color: 'var(--color-primario)', fontWeight: 600 }}>{pasteleria.nombre}</Link></p>
        <Lista>
          {items.map((x) => (
            <div className="item" key={x.tamanoId}>
              <Icono carpeta="svg-categorias" nombre={x.icono} tam={56} />
              <div>
                <h3>{x.nombre}</h3>
                <p>{x.tamano}{x.textoTorta && `. Escribir: "${x.textoTorta}"`}</p>
              </div>
              <div className="cantidad">
                <button type="button" aria-label={`Una menos de ${x.nombre}`} onClick={() => cambiarCantidad(x.tamanoId, x.cantidad - 1)} disabled={x.cantidad === 1}>-</button>
                <span aria-live="polite">{x.cantidad}</span>
                <button type="button" aria-label={`Una más de ${x.nombre}`} onClick={() => cambiarCantidad(x.tamanoId, x.cantidad + 1)} disabled={x.cantidad === 20}>+</button>
              </div>
              <div className="precio" style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <b>{pesos(x.cantidad * x.precio)}</b>
                <button type="button" className="quitar" aria-label={`Quitar ${x.nombre}`} onClick={() => quitar(x.tamanoId)}><Icono nombre="eliminar" tam={20} /></button>
              </div>
            </div>
          ))}
        </Lista>
        <Boton variante="texto" onClick={vaciar} style={{ marginTop: 12 }}>Vaciar carrito</Boton>
      </section>
      <Resumen aria-label="Resumen">
        <div className="fila"><span>Productos</span><b>{pesos(subtotal)}</b></div>
        <small>El despacho y el total final se calculan al pagar, con los precios de la pastelería.</small>
        <div className="fila total"><span>Subtotal</span><span>{pesos(subtotal)}</span></div>
        <Boton grande ancho onClick={() => ir('/pago')}>Continuar al pago</Boton>
      </Resumen>
    </Marco>
  );
}
