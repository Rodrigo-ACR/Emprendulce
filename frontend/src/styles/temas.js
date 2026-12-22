// Temas que cada pastelería puede elegir para su página pública (Mi tienda).
// principal: franja y detalles; fondo: fondo de la cabecera; acento: tercer color de la muestra;
// suave: fondo de las fotos cuando no hay foto subida.
export const TEMAS = {
  'frutilla-crema': { nombre: 'Frutilla con crema', principal: '#E8708A', fondo: '#FFF6EC', acento: '#5A3A2E', suave: '#FBE3E9' },
  'chocolate-caramelo': { nombre: 'Chocolate y caramelo', principal: '#5A3A2E', fondo: '#F6E3C5', acento: '#C68B59', suave: '#EED3B0' },
  macaron: { nombre: 'Macaron', principal: '#F8BBD0', fondo: '#F3FAF9', acento: '#B39DDB', suave: '#DDF1EE' },
};

// Devuelve el tema pedido, o el de siempre si no existe
export const tema = (id) => TEMAS[id] || TEMAS['frutilla-crema'];
