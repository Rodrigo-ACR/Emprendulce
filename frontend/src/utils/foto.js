// Prepara una foto en el navegador antes de subirla:
// 1. Revisa que sea una imagen y que no sea gigante.
// 2. La gira según el celular (orientación), la achica a máximo 1200 px por lado (o lo que se pida).
// 3. La convierte a .webp. Al redibujarla se pierden los datos de la cámara (GPS, modelo del celular).
// El servidor vuelve a revisar todo: esto es para que suba rápido y liviana.

const LADO_MAXIMO = 1200;
const LADO_MINIMO = 200;
const MAXIMO_ORIGINAL = 15 * 1024 * 1024;   // 15 MB antes de achicar
const MAXIMO_FINAL = 2 * 1024 * 1024;       // 2 MB, lo mismo que acepta el servidor

// Convierte el dibujo del canvas en un archivo con el formato y calidad pedidos
function aArchivo(canvas, calidad) {
  return new Promise((listo) => canvas.toBlob(listo, 'image/webp', calidad));
}

/**
 * Devuelve un Blob .webp listo para subir, o lanza un Error con un mensaje para mostrar.
 * Ejemplo: const webp = await prepararFoto(input.files[0]);
 * Opciones (para el banner de la portada, que es más grande y horizontal):
 * - ladoMaximo: hasta cuántos píxeles se achica el lado más largo (1200 si no se dice).
 * - minimo: { ancho, alto, mensaje } medidas mínimas propias.
 * - horizontal: true si tiene que ser más ancha que alta.
 */
export async function prepararFoto(archivo, { ladoMaximo = LADO_MAXIMO, minimo = null, horizontal = false } = {}) {
  // 1. Revisiones rápidas
  if (!archivo) throw new Error('Elige una foto.');
  if (!archivo.type.startsWith('image/')) throw new Error('El archivo no es una imagen.');
  if (archivo.size > MAXIMO_ORIGINAL) throw new Error('La foto pesa más de 15 MB. Elige otra.');

  // 2. La abre respetando la orientación del celular
  let imagen;
  try {
    imagen = await createImageBitmap(archivo, { imageOrientation: 'from-image' });
  } catch {
    throw new Error('No pudimos abrir esa foto. Prueba con una JPG o PNG.');
  }
  if (imagen.width < LADO_MINIMO || imagen.height < LADO_MINIMO) {
    imagen.close();
    throw new Error('La foto es muy chica: debe medir al menos 200 x 200 píxeles.');
  }
  // Esta parte revisa las reglas extra (por ejemplo, las del banner) antes de gastar tiempo en convertirla
  if (minimo && (imagen.width < minimo.ancho || imagen.height < minimo.alto)) {
    imagen.close();
    throw new Error(minimo.mensaje);
  }
  if (horizontal && imagen.width <= imagen.height) {
    imagen.close();
    throw new Error('Usa una imagen horizontal (más ancha que alta).');
  }

  // Esta parte calcula el tamaño nuevo sin deformarla
  const escala = Math.min(1, ladoMaximo / Math.max(imagen.width, imagen.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(imagen.width * escala);
  canvas.height = Math.round(imagen.height * escala);
  const ctx = canvas.getContext('2d');
  ctx.imageSmoothingQuality = 'high';
  ctx.drawImage(imagen, 0, 0, canvas.width, canvas.height);
  imagen.close();

  // 3. La convierte a .webp; si quedó pesada, baja un poco la calidad
  for (const calidad of [0.82, 0.7, 0.55]) {
    const webp = await aArchivo(canvas, calidad);
    // Algunos navegadores antiguos no saben hacer .webp y devuelven otro formato
    if (!webp || webp.type !== 'image/webp') throw new Error('Tu navegador no puede preparar fotos .webp. Prueba con Chrome, Edge o Firefox.');
    if (webp.size <= MAXIMO_FINAL) return webp;
  }
  throw new Error('La foto sigue muy pesada. Prueba con otra.');
}
