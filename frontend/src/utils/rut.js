// Valida un RUT chileno con su dígito verificador. Acepta "12.345.678-5" o "123456785".
// Deja solo números y la K: "12.345.678-5" -> "123456785".
export function limpiarRut(rut) {
  return String(rut).replace(/[^0-9kK]/g, '').toUpperCase();
}

// Calcula el dígito verificador con el módulo 11 y lo compara con el escrito.
// Multiplica cada número, de derecha a izquierda, por 2, 3, 4, 5, 6, 7, 2, 3...
export function validarRut(rut) {
  const r = limpiarRut(rut);
  if (r.length < 8 || r.length > 9) return false;
  const cuerpo = r.slice(0, -1);
  const dv = r.slice(-1);
  let suma = 0;
  let mult = 2;
  for (let i = cuerpo.length - 1; i >= 0; i--) {
    suma += Number(cuerpo[i]) * mult;
    mult = mult === 7 ? 2 : mult + 1;
  }
  const resto = 11 - (suma % 11);
  const esperado = resto === 11 ? '0' : resto === 10 ? 'K' : String(resto);
  return dv === esperado;
}

// Formato con puntos y guion: 12.345.678-5
export function formatearRut(rut) {
  const r = limpiarRut(rut);
  if (r.length < 2) return r;
  const cuerpo = r.slice(0, -1).replace(/\B(?=(\d{3})+(?!\d))/g, '.');
  return `${cuerpo}-${r.slice(-1)}`;
}
