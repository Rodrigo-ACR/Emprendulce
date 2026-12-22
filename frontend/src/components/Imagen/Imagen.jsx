import styled from 'styled-components';

// Imagen .webp con carga diferida. Si falla, muestra un fondo suave en vez de un ícono roto.
const Img = styled.img`
  width: 100%;
  height: 100%;
  object-fit: cover;
  background: var(--color-borde);
`;

// Imagen que se descarga solo cuando aparece en pantalla (loading="lazy").
// Si la foto no carga, la esconde para no mostrar el ícono de imagen rota.
export default function Imagen({ src, alt, ...resto }) {
  return (
    <Img
      src={src}
      alt={alt}
      loading="lazy"
      decoding="async"
      onError={(e) => { e.currentTarget.style.visibility = 'hidden'; }}
      {...resto}
    />
  );
}
