import styled from 'styled-components';

// Carga cualquier SVG de assets/svg por carpeta y nombre:
// <Icono carpeta="svg-iconos" nombre="carrito" />
const svgs = import.meta.glob('../../assets/svg/**/*.svg', { eager: true, query: '?url', import: 'default' });

// Estilo de la imagen: mismo ancho y alto, sin deformar el dibujo.
const Img = styled.img`
  width: ${(p) => p.$tam}px;
  height: ${(p) => p.$tam}px;
  object-fit: contain;
`;

// Busca el SVG pedido en la lista de svgs y lo muestra del tamaño indicado.
// Si el nombre no existe, no muestra nada (y en desarrollo avisa en la consola).
export default function Icono({ carpeta = 'svg-iconos', nombre, tam = 22, alt = '' }) {
  const url = svgs[`../../assets/svg/${carpeta}/${nombre}.svg`];
  if (!url) {
    if (import.meta.env.DEV) console.warn(`No existe el SVG ${carpeta}/${nombre}`);
    return null;
  }
  return <Img src={url} alt={alt} $tam={tam} aria-hidden={alt ? undefined : true} />;
}
