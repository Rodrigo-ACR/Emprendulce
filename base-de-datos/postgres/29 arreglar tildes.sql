/* =====================================================================
   EMPRENDULCE, archivo 29: arreglar tildes y eñes de los datos de prueba
   Si un archivo .sql se corre con "Get-Content ... | docker compose exec", PowerShell 5 cambia cada
   letra con tilde, eñe o signo (á, ñ, ¡, ¿...) por "?" o "??". Este archivo busca esos textos
   dañados (de los datos de prueba de los archivos 05 al 28) y les devuelve sus letras.
   Solo cambia textos que calzan EXACTO con uno dañado; lo que escribió la gente en la web no se toca.
   Correr con "docker compose cp" + "psql -f" (así este archivo no se daña también).
   Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO emprendulce, public;

-- 1. Pares (texto dañado, texto correcto), sacados de los archivos de datos de prueba
BEGIN;
CREATE TEMP TABLE arreglo (malo TEXT PRIMARY KEY, bueno TEXT NOT NULL) ON COMMIT DROP;
INSERT INTO arreglo (malo, bueno) VALUES
  ('11. Bloqueado: la pasteler??a debe tener la verificaci??n en dos pasos', '11. Bloqueado: la pastelería debe tener la verificación en dos pasos'),
  ('11. Bloqueado: la pasteler?a debe tener la verificaci?n en dos pasos', '11. Bloqueado: la pastelería debe tener la verificación en dos pasos'),
  ('24 cupcakes armados como torta, con el dise??o que quieras.', '24 cupcakes armados como torta, con el diseño que quieras.'),
  ('24 cupcakes armados como torta, con el dise?o que quieras.', '24 cupcakes armados como torta, con el diseño que quieras.'),
  ('5. Leche condensada qued? en % (m?nimo 3, se avisa a la app)', '5. Leche condensada quedó en % (mínimo 3, se avisa a la app)'),
  ('5. Leche condensada qued?? en % (m??nimo 3, se avisa a la app)', '5. Leche condensada quedó en % (mínimo 3, se avisa a la app)'),
  ('7. Do??a Rosa: % estrellas con % rese??a(s). Texto guardado: "%"', '7. Doña Rosa: % estrellas con % reseña(s). Texto guardado: "%"'),
  ('7. Do?a Rosa: % estrellas con % rese?a(s). Texto guardado: "%"', '7. Doña Rosa: % estrellas con % reseña(s). Texto guardado: "%"'),
  ('8. Rese??a oculta: el total volvi?? a 0', '8. Reseña oculta: el total volvió a 0'),
  ('8. Rese?a oculta: el total volvi? a 0', '8. Reseña oculta: el total volvió a 0'),
  ('?????????????????????', 'áéíóúüñàèìòùâêîôûäëïö'),
  ('??????????????????????????????????????????', 'áéíóúüñàèìòùâêîôûäëïö'),
  ('??Gracias por la confianza! Nos encanta tenerte por aqu??.', '¡Gracias por la confianza! Nos encanta tenerte por aquí.'),
  ('??Lo mejor que he probado este a??o! Lleg?? a la hora y se notaba reci??n hecho.', '¡Lo mejor que he probado este año! Llegó a la hora y se notaba recién hecho.'),
  ('??Qu?? alegr??a! Saludos a tu mam?? y gracias por elegirnos para su d??a.', '¡Qué alegría! Saludos a tu mamá y gracias por elegirnos para su día.'),
  ('??clairs de chocolate', 'Éclairs de chocolate'),
  ('??u??oa', 'Ñuñoa'),
  ('?Gracias por la confianza! Nos encanta tenerte por aqu?.', '¡Gracias por la confianza! Nos encanta tenerte por aquí.'),
  ('?Lo mejor que he probado este a?o! Lleg? a la hora y se notaba reci?n hecho.', '¡Lo mejor que he probado este año! Llegó a la hora y se notaba recién hecho.'),
  ('?Qu? alegr?a! Saludos a tu mam? y gracias por elegirnos para su d?a.', '¡Qué alegría! Saludos a tu mamá y gracias por elegirnos para su día.'),
  ('?clairs de chocolate', 'Éclairs de chocolate'),
  ('?u?oa', 'Ñuñoa'),
  ('Acept? un pago con monto distinto', 'Aceptó un pago con monto distinto'),
  ('Acept?? un pago con monto distinto', 'Aceptó un pago con monto distinto'),
  ('Alfajores ba??ados en chocolate', 'Alfajores bañados en chocolate'),
  ('Alfajores ba?ados en chocolate', 'Alfajores bañados en chocolate'),
  ('Andrea P??rez', 'Andrea Pérez'),
  ('Andrea P?rez', 'Andrea Pérez'),
  ('Ar??ndanos frescos y crumble.', 'Arándanos frescos y crumble.'),
  ('Ar?ndanos frescos y crumble.', 'Arándanos frescos y crumble.'),
  ('Av. Ej??rcito Libertador 1200', 'Av. Ejército Libertador 1200'),
  ('Av. Ej?rcito Libertador 1200', 'Av. Ejército Libertador 1200'),
  ('Av. Irarr??zaval 2940', 'Av. Irarrázaval 2940'),
  ('Av. Irarr?zaval 2940', 'Av. Irarrázaval 2940'),
  ('Av. Vicu??a Mackenna 7750', 'Av. Vicuña Mackenna 7750'),
  ('Av. Vicu?a Mackenna 7750', 'Av. Vicuña Mackenna 7750'),
  ('Az??car Morena', 'Azúcar Morena'),
  ('Az?car Morena', 'Azúcar Morena'),
  ('Base de galleta y mousse de maracuy?.', 'Base de galleta y mousse de maracuyá.'),
  ('Base de galleta y mousse de maracuy??.', 'Base de galleta y mousse de maracuyá.'),
  ('Base de galleta, queso crema y salsa de maracuy?.', 'Base de galleta, queso crema y salsa de maracuyá.'),
  ('Base de galleta, queso crema y salsa de maracuy??.', 'Base de galleta, queso crema y salsa de maracuyá.'),
  ('Benjam??n Silva', 'Benjamín Silva'),
  ('Benjam?n Silva', 'Benjamín Silva'),
  ('Bizcocho de vainilla, manjar casero y crema de l??cuma.', 'Bizcocho de vainilla, manjar casero y crema de lúcuma.'),
  ('Bizcocho de vainilla, manjar casero y crema de l?cuma.', 'Bizcocho de vainilla, manjar casero y crema de lúcuma.'),
  ('Bizcocho de vainilla, pi??a en alm??bar y crema chantilly.', 'Bizcocho de vainilla, piña en almíbar y crema chantilly.'),
  ('Bizcocho de vainilla, pi?a en alm?bar y crema chantilly.', 'Bizcocho de vainilla, piña en almíbar y crema chantilly.'),
  ('Bizcocho enrollado con manjar y az??car flor.', 'Bizcocho enrollado con manjar y azúcar flor.'),
  ('Bizcocho enrollado con manjar y az?car flor.', 'Bizcocho enrollado con manjar y azúcar flor.'),
  ('Bizcocho h??medo, merengue y canela.', 'Bizcocho húmedo, merengue y canela.'),
  ('Bizcocho h?medo, merengue y canela.', 'Bizcocho húmedo, merengue y canela.'),
  ('Buenas, pero esperaba que vinieran m??s en el pack.', 'Buenas, pero esperaba que vinieran más en el pack.'),
  ('Buenas, pero esperaba que vinieran m?s en el pack.', 'Buenas, pero esperaba que vinieran más en el pack.'),
  ('Cacao y M??s', 'Cacao y Más'),
  ('Cacao y M?s', 'Cacao y Más'),
  ('Caja de 12, ba??adas en cacao.', 'Caja de 12, bañadas en cacao.'),
  ('Caja de 12, ba?adas en cacao.', 'Caja de 12, bañadas en cacao.'),
  ('Capas de almendra, caf? y ganache.', 'Capas de almendra, café y ganache.'),
  ('Capas de almendra, caf?? y ganache.', 'Capas de almendra, café y ganache.'),
  ('Catalina N????ez', 'Catalina Núñez'),
  ('Catalina N??ez', 'Catalina Núñez'),
  ('Cheesecake de maracuy?', 'Cheesecake de maracuyá'),
  ('Cheesecake de maracuy??', 'Cheesecake de maracuyá'),
  ('Chocolate de origen y mucho cari??o. Brownies, trufas y tortas para los m??s chocolateros.', 'Chocolate de origen y mucho cariño. Brownies, trufas y tortas para los más chocolateros.'),
  ('Chocolate de origen y mucho cari?o. Brownies, trufas y tortas para los m?s chocolateros.', 'Chocolate de origen y mucho cariño. Brownies, trufas y tortas para los más chocolateros.'),
  ('Ciruelas moradas y crumble de az??car rubia.', 'Ciruelas moradas y crumble de azúcar rubia.'),
  ('Ciruelas moradas y crumble de az?car rubia.', 'Ciruelas moradas y crumble de azúcar rubia.'),
  ('Con mi pareja abrimos este rinc??n en 2019. Nuestras galletas de avena se acaban antes del mediod??a.', 'Con mi pareja abrimos este rincón en 2019. Nuestras galletas de avena se acaban antes del mediodía.'),
  ('Con mi pareja abrimos este rinc?n en 2019. Nuestras galletas de avena se acaban antes del mediod?a.', 'Con mi pareja abrimos este rincón en 2019. Nuestras galletas de avena se acaban antes del mediodía.'),
  ('Crema de lim??n y merengue italiano.', 'Crema de limón y merengue italiano.'),
  ('Crema de lim?n y merengue italiano.', 'Crema de limón y merengue italiano.'),
  ('Crujientes, con ralladura de naranja y harta az??car flor. Bolsa de 12.', 'Crujientes, con ralladura de naranja y harta azúcar flor. Bolsa de 12.'),
  ('Crujientes, con ralladura de naranja y harta az?car flor. Bolsa de 12.', 'Crujientes, con ralladura de naranja y harta azúcar flor. Bolsa de 12.'),
  ('Cupcakes arco??ris', 'Cupcakes arcoíris'),
  ('Cupcakes arco?ris', 'Cupcakes arcoíris'),
  ('Cupcakes de caf?', 'Cupcakes de café'),
  ('Cupcakes de caf??', 'Cupcakes de café'),
  ('Cupcakes de todos los sabores y colores, en el coraz??n de Santiago.', 'Cupcakes de todos los sabores y colores, en el corazón de Santiago.'),
  ('Cupcakes de todos los sabores y colores, en el coraz?n de Santiago.', 'Cupcakes de todos los sabores y colores, en el corazón de Santiago.'),
  ('Cupcakes veganos de lim??n', 'Cupcakes veganos de limón'),
  ('Cupcakes veganos de lim?n', 'Cupcakes veganos de limón'),
  ('Cupcakes y galletas del d??a.', 'Cupcakes y galletas del día.'),
  ('Cupcakes y galletas del d?a.', 'Cupcakes y galletas del día.'),
  ('Dej? cambiar un pedido entregado', 'Dejó cambiar un pedido entregado'),
  ('Dej? rese?ar sin entregar', 'Dejó reseñar sin entregar'),
  ('Dej? reservar packs de m?s', 'Dejó reservar packs de más'),
  ('Dej?? cambiar un pedido entregado', 'Dejó cambiar un pedido entregado'),
  ('Dej?? rese??ar sin entregar', 'Dejó reseñar sin entregar'),
  ('Dej?? reservar packs de m??s', 'Dejó reservar packs de más'),
  ('Dejar en conserjer??a', 'Dejar en conserjería'),
  ('Dejar en conserjer?a', 'Dejar en conserjería'),
  ('Dos tapitas suaves rellenas de manjar y espolvoreadas con harina tostada, como los de la panader??a del barrio.', 'Dos tapitas suaves rellenas de manjar y espolvoreadas con harina tostada, como los de la panadería del barrio.'),
  ('Dos tapitas suaves rellenas de manjar y espolvoreadas con harina tostada, como los de la panader?a del barrio.', 'Dos tapitas suaves rellenas de manjar y espolvoreadas con harina tostada, como los de la panadería del barrio.'),
  ('Duraznos en alm??bar y crema.', 'Duraznos en almíbar y crema.'),
  ('Duraznos en alm?bar y crema.', 'Duraznos en almíbar y crema.'),
  ('El pack no se descont?', 'El pack no se descontó'),
  ('El pack no se descont??', 'El pack no se descontó'),
  ('El pago no actualiz? el pedido', 'El pago no actualizó el pedido'),
  ('El pago no actualiz?? el pedido', 'El pago no actualizó el pedido'),
  ('El pedido % ya est? %, no se puede cambiar', 'El pedido % ya está %, no se puede cambiar'),
  ('El pedido % ya est?? %, no se puede cambiar', 'El pedido % ya está %, no se puede cambiar'),
  ('El pedido ya no est? esperando pago: no se puede aprobar otro pago', 'El pedido ya no está esperando pago: no se puede aprobar otro pago'),
  ('El pedido ya no est?? esperando pago: no se puede aprobar otro pago', 'El pedido ya no está esperando pago: no se puede aprobar otro pago'),
  ('El sabor estaba bien, pero lleg? media hora tarde y un poco desarmado.', 'El sabor estaba bien, pero llegó media hora tarde y un poco desarmado.'),
  ('El sabor estaba bien, pero lleg?? media hora tarde y un poco desarmado.', 'El sabor estaba bien, pero llegó media hora tarde y un poco desarmado.'),
  ('Estaba rico, pero la porci??n me pareci?? chica para el precio.', 'Estaba rico, pero la porción me pareció chica para el precio.'),
  ('Estaba rico, pero la porci?n me pareci? chica para el precio.', 'Estaba rico, pero la porción me pareció chica para el precio.'),
  ('Estudi? pasteler?a francesa y me enamor? de los macarons. Los hago de a poquito y con colores.', 'Estudié pastelería francesa y me enamoré de los macarons. Los hago de a poquito y con colores.'),
  ('Estudi?? pasteler??a francesa y me enamor?? de los macarons. Los hago de a poquito y con colores.', 'Estudié pastelería francesa y me enamoré de los macarons. Los hago de a poquito y con colores.'),
  ('Falta la resoluci??n sanitaria del local.', 'Falta la resolución sanitaria del local.'),
  ('Falta la resoluci?n sanitaria del local.', 'Falta la resolución sanitaria del local.'),
  ('Gracias por contarnos, lo vamos a tener en cuenta para la pr??xima.', 'Gracias por contarnos, lo vamos a tener en cuenta para la próxima.'),
  ('Gracias por contarnos, lo vamos a tener en cuenta para la pr?xima.', 'Gracias por contarnos, lo vamos a tener en cuenta para la próxima.'),
  ('Gran Avenida Jos? Miguel Carrera 5300', 'Gran Avenida José Miguel Carrera 5300'),
  ('Gran Avenida Jos?? Miguel Carrera 5300', 'Gran Avenida José Miguel Carrera 5300'),
  ('Hojarasca crujiente en forma de cachito, rellena de crema pastelera y az??car flor por encima.', 'Hojarasca crujiente en forma de cachito, rellena de crema pastelera y azúcar flor por encima.'),
  ('Hojarasca crujiente en forma de cachito, rellena de crema pastelera y az?car flor por encima.', 'Hojarasca crujiente en forma de cachito, rellena de crema pastelera y azúcar flor por encima.'),
  ('Ideal para compartir, lleg? muy bien presentado.', 'Ideal para compartir, llegó muy bien presentado.'),
  ('Ideal para compartir, lleg?? muy bien presentado.', 'Ideal para compartir, llegó muy bien presentado.'),
  ('Incre??ble <script>alert(1)</script>', 'Increíble <script>alert(1)</script>'),
  ('Incre?ble <script>alert(1)</script>', 'Increíble <script>alert(1)</script>'),
  ('Javiera Mu??oz', 'Javiera Muñoz'),
  ('Javiera Mu?oz', 'Javiera Muñoz'),
  ('Kuchen de ar??ndanos', 'Kuchen de arándanos'),
  ('Kuchen de ar?ndanos', 'Kuchen de arándanos'),
  ('La Cupcaker??a', 'La Cupcakería'),
  ('La Cupcaker?a', 'La Cupcakería'),
  ('La crema estaba riqu??sima y no muy dulce.', 'La crema estaba riquísima y no muy dulce.'),
  ('La crema estaba riqu?sima y no muy dulce.', 'La crema estaba riquísima y no muy dulce.'),
  ('La cuenta ya ten??a sus pedidos de prueba: no se agregan otra vez.', 'La cuenta ya tenía sus pedidos de prueba: no se agregan otra vez.'),
  ('La cuenta ya ten?a sus pedidos de prueba: no se agregan otra vez.', 'La cuenta ya tenía sus pedidos de prueba: no se agregan otra vez.'),
  ('La masa crocante y el relleno justo. Volver??a a pedirlo.', 'La masa crocante y el relleno justo. Volvería a pedirlo.'),
  ('La masa crocante y el relleno justo. Volver?a a pedirlo.', 'La masa crocante y el relleno justo. Volvería a pedirlo.'),
  ('La pasteler??a pudo apagar los dos pasos', 'La pastelería pudo apagar los dos pasos'),
  ('La pasteler?a pudo apagar los dos pasos', 'La pastelería pudo apagar los dos pasos'),
  ('La pedimos para la once del domingo y no sobr? nada.', 'La pedimos para la once del domingo y no sobró nada.'),
  ('La pedimos para la once del domingo y no sobr?? nada.', 'La pedimos para la once del domingo y no sobró nada.'),
  ('La receta de la abuela, bien h??meda.', 'La receta de la abuela, bien húmeda.'),
  ('La receta de la abuela, bien h?meda.', 'La receta de la abuela, bien húmeda.'),
  ('La torta lleg? perfecta, h?meda y nada empalagosa. Todos en el cumplea?os pidieron repetir.', 'La torta llegó perfecta, húmeda y nada empalagosa. Todos en el cumpleaños pidieron repetir.'),
  ('La torta lleg?? perfecta, h??meda y nada empalagosa. Todos en el cumplea??os pidieron repetir.', 'La torta llegó perfecta, húmeda y nada empalagosa. Todos en el cumpleaños pidieron repetir.'),
  ('Las tortas de cumplea??os que me ped??an los vecinos se volvieron un negocio. Sigo usando el horno de mi abuela.', 'Las tortas de cumpleaños que me pedían los vecinos se volvieron un negocio. Sigo usando el horno de mi abuela.'),
  ('Las tortas de cumplea?os que me ped?an los vecinos se volvieron un negocio. Sigo usando el horno de mi abuela.', 'Las tortas de cumpleaños que me pedían los vecinos se volvieron un negocio. Sigo usando el horno de mi abuela.'),
  ('Lindos, aunque uno lleg? un poco aplastado.', 'Lindos, aunque uno llegó un poco aplastado.'),
  ('Lindos, aunque uno lleg?? un poco aplastado.', 'Lindos, aunque uno llegó un poco aplastado.'),
  ('Lleg? a la hora y muy bien presentada.', 'Llegó a la hora y muy bien presentada.'),
  ('Lleg?? a la hora y muy bien presentada.', 'Llegó a la hora y muy bien presentada.'),
  ('Los cupcakes ven??an preciosos y s??per esponjosos. A los ni??os les encantaron.', 'Los cupcakes venían preciosos y súper esponjosos. A los niños les encantaron.'),
  ('Los cupcakes ven?an preciosos y s?per esponjosos. A los ni?os les encantaron.', 'Los cupcakes venían preciosos y súper esponjosos. A los niños les encantaron.'),
  ('Los packs sorpresa son productos del d??a a mitad de precio. Se retiran en la pasteler??a.', 'Los packs sorpresa son productos del día a mitad de precio. Se retiran en la pastelería.'),
  ('Los packs sorpresa son productos del d?a a mitad de precio. Se retiran en la pasteler?a.', 'Los packs sorpresa son productos del día a mitad de precio. Se retiran en la pastelería.'),
  ('Maip?', 'Maipú'),
  ('Maip??', 'Maipú'),
  ('Man?', 'Maní'),
  ('Man??', 'Maní'),
  ('Martina Gonz??lez', 'Martina González'),
  ('Martina Gonz?lez', 'Martina González'),
  ('Masa crocante, crema de lim??n y merengue tostado.', 'Masa crocante, crema de limón y merengue tostado.'),
  ('Masa crocante, crema de lim?n y merengue tostado.', 'Masa crocante, crema de limón y merengue tostado.'),
  ('Masa frita esponjosa, rellena de crema pastelera y pasada por az??car.', 'Masa frita esponjosa, rellena de crema pastelera y pasada por azúcar.'),
  ('Masa frita esponjosa, rellena de crema pastelera y pasada por az?car.', 'Masa frita esponjosa, rellena de crema pastelera y pasada por azúcar.'),
  ('Mat??as Contreras', 'Matías Contreras'),
  ('Mat?as Contreras', 'Matías Contreras'),
  ('Me record? a los de mi abuela. Lo vuelvo a pedir.', 'Me recordó a los de mi abuela. Lo vuelvo a pedir.'),
  ('Me record?? a los de mi abuela. Lo vuelvo a pedir.', 'Me recordó a los de mi abuela. Lo vuelvo a pedir.'),
  ('Merengue tostado y lim??n de Pica.', 'Merengue tostado y limón de Pica.'),
  ('Merengue tostado y lim?n de Pica.', 'Merengue tostado y limón de Pica.'),
  ('Muy rica y bien decorada, tal como la ped?. El bizcocho estaba suavecito.', 'Muy rica y bien decorada, tal como la pedí. El bizcocho estaba suavecito.'),
  ('Muy rica y bien decorada, tal como la ped??. El bizcocho estaba suavecito.', 'Muy rica y bien decorada, tal como la pedí. El bizcocho estaba suavecito.'),
  ('Nadie se dio cuenta de que era vegano, qued? perfecto.', 'Nadie se dio cuenta de que era vegano, quedó perfecto.'),
  ('Nadie se dio cuenta de que era vegano, qued?? perfecto.', 'Nadie se dio cuenta de que era vegano, quedó perfecto.'),
  ('No est? Pastel Suggar (corre primero el archivo 18): se saltan sus pedidos.', 'No está Pastel Suggar (corre primero el archivo 18): se saltan sus pedidos.'),
  ('No est?? Pastel Suggar (corre primero el archivo 18): se saltan sus pedidos.', 'No está Pastel Suggar (corre primero el archivo 18): se saltan sus pedidos.'),
  ('No hay una cuenta de clienta con el correo %. Primero cr??ala desde la web (Registrarse).', 'No hay una cuenta de clienta con el correo %. Primero créala desde la web (Registrarse).'),
  ('No hay una cuenta de clienta con el correo %. Primero cr?ala desde la web (Registrarse).', 'No hay una cuenta de clienta con el correo %. Primero créala desde la web (Registrarse).'),
  ('No limpi? el HTML', 'No limpió el HTML'),
  ('No limpi?? el HTML', 'No limpió el HTML'),
  ('No se descont? el inventario', 'No se descontó el inventario'),
  ('No se descont?? el inventario', 'No se descontó el inventario'),
  ('No se encontr? el producto "%" en la pasteler?a del pedido', 'No se encontró el producto "%" en la pastelería del pedido'),
  ('No se encontr? la pasteler?a Suggar: no se cambi? nada.', 'No se encontró la pastelería Suggar: no se cambió nada.'),
  ('No se encontr? la pasteler?a Suggar: se saltan sus productos.', 'No se encontró la pastelería Suggar: se saltan sus productos.'),
  ('No se encontr?? el producto "%" en la pasteler??a del pedido', 'No se encontró el producto "%" en la pastelería del pedido'),
  ('No se encontr?? la pasteler??a Suggar: no se cambi?? nada.', 'No se encontró la pastelería Suggar: no se cambió nada.'),
  ('No se encontr?? la pasteler??a Suggar: se saltan sus productos.', 'No se encontró la pastelería Suggar: se saltan sus productos.'),
  ('No se recalcul? el promedio', 'No se recalculó el promedio'),
  ('No se recalcul?? el promedio', 'No se recalculó el promedio'),
  ('Ocultar no recalcul?', 'Ocultar no recalculó'),
  ('Ocultar no recalcul??', 'Ocultar no recalculó'),
  ('Pack de 2, con centro l??quido.', 'Pack de 2, con centro líquido.'),
  ('Pack de 2, con centro l?quido.', 'Pack de 2, con centro líquido.'),
  ('Pack de 6, con glas? y dise?o a pedido.', 'Pack de 6, con glasé y diseño a pedido.'),
  ('Pack de 6, con glas?? y dise??o a pedido.', 'Pack de 6, con glasé y diseño a pedido.'),
  ('Pack de 6, con glaseado de lim??n.', 'Pack de 6, con glaseado de limón.'),
  ('Pack de 6, con glaseado de lim?n.', 'Pack de 6, con glaseado de limón.'),
  ('Pack de 6, h??medos y con nueces.', 'Pack de 6, húmedos y con nueces.'),
  ('Pack de 6, h?medos y con nueces.', 'Pack de 6, húmedos y con nueces.'),
  ('Pack de 6, ideales para cumplea??os.', 'Pack de 6, ideales para cumpleaños.'),
  ('Pack de 6, ideales para cumplea?os.', 'Pack de 6, ideales para cumpleaños.'),
  ('Pack de 6, reci??n horneadas.', 'Pack de 6, recién horneadas.'),
  ('Pack de 6, reci?n horneadas.', 'Pack de 6, recién horneadas.'),
  ('Pack de 8, endulzadas con d??tiles.', 'Pack de 8, endulzadas con dátiles.'),
  ('Pack de 8, endulzadas con d?tiles.', 'Pack de 8, endulzadas con dátiles.'),
  ('Part? haciendo tortas veganas para mi hermana, que es al?rgica a la leche. Hoy todo lo que horneo es sin productos animales.', 'Partí haciendo tortas veganas para mi hermana, que es alérgica a la leche. Hoy todo lo que horneo es sin productos animales.'),
  ('Part?? haciendo tortas veganas para mi hermana, que es al??rgica a la leche. Hoy todo lo que horneo es sin productos animales.', 'Partí haciendo tortas veganas para mi hermana, que es alérgica a la leche. Hoy todo lo que horneo es sin productos animales.'),
  ('Pasteler??a Do??a Rosa', 'Pastelería Doña Rosa'),
  ('Pasteler??a vegana y sin gluten: que nadie se quede sin postre por una alergia.', 'Pastelería vegana y sin gluten: que nadie se quede sin postre por una alergia.'),
  ('Pasteler?a Do?a Rosa', 'Pastelería Doña Rosa'),
  ('Pasteler?a vegana y sin gluten: que nadie se quede sin postre por una alergia.', 'Pastelería vegana y sin gluten: que nadie se quede sin postre por una alergia.'),
  ('Ped? para el cumplea?os de mi mam? y qued? feliz. S?per buena atenci?n por WhatsApp.', 'Pedí para el cumpleaños de mi mamá y quedó feliz. Súper buena atención por WhatsApp.'),
  ('Ped?? para el cumplea??os de mi mam?? y qued?? feliz. S??per buena atenci??n por WhatsApp.', 'Pedí para el cumpleaños de mi mamá y quedó feliz. Súper buena atención por WhatsApp.'),
  ('Pedido de prueba: celebraci??n en la oficina', 'Pedido de prueba: celebración en la oficina'),
  ('Pedido de prueba: celebraci?n en la oficina', 'Pedido de prueba: celebración en la oficina'),
  ('Pedido de prueba: cumplea??os de la abuela', 'Pedido de prueba: cumpleaños de la abuela'),
  ('Pedido de prueba: cumplea?os de la abuela', 'Pedido de prueba: cumpleaños de la abuela'),
  ('Perfectos para el cumplea??os de la oficina.', 'Perfectos para el cumpleaños de la oficina.'),
  ('Perfectos para el cumplea?os de la oficina.', 'Perfectos para el cumpleaños de la oficina.'),
  ('Pie de lim??n', 'Pie de limón'),
  ('Pie de lim?n', 'Pie de limón'),
  ('Pie de maracuy?', 'Pie de maracuyá'),
  ('Pie de maracuy??', 'Pie de maracuyá'),
  ('Posible rese??a falsa', 'Posible reseña falsa'),
  ('Posible rese?a falsa', 'Posible reseña falsa'),
  ('Puedes cancelar sin costo hasta que la pasteler??a acepte el pedido.', 'Puedes cancelar sin costo hasta que la pastelería acepte el pedido.'),
  ('Puedes cancelar sin costo hasta que la pasteler?a acepte el pedido.', 'Puedes cancelar sin costo hasta que la pastelería acepte el pedido.'),
  ('Receta del sur, con nueces de Curacav?.', 'Receta del sur, con nueces de Curacaví.'),
  ('Receta del sur, con nueces de Curacav??.', 'Receta del sur, con nueces de Curacaví.'),
  ('Reci??n horneadas, se nota la diferencia.', 'Recién horneadas, se nota la diferencia.'),
  ('Reci?n horneadas, se nota la diferencia.', 'Recién horneadas, se nota la diferencia.'),
  ('Rellenos de manjar y ba??ados en chocolate semiamargo. Pack de 6.', 'Rellenos de manjar y bañados en chocolate semiamargo. Pack de 6.'),
  ('Rellenos de manjar y ba?ados en chocolate semiamargo. Pack de 6.', 'Rellenos de manjar y bañados en chocolate semiamargo. Pack de 6.'),
  ('Reposter??a con panela y az??car rubia, menos dulce y con m??s sabor.', 'Repostería con panela y azúcar rubia, menos dulce y con más sabor.'),
  ('Reposter?a con panela y az?car rubia, menos dulce y con m?s sabor.', 'Repostería con panela y azúcar rubia, menos dulce y con más sabor.'),
  ('Rese??as listas: % pasteler??as recibieron 6 rese??as cada una.', 'Reseñas listas: % pastelerías recibieron 6 reseñas cada una.'),
  ('Rese?as listas: % pasteler?as recibieron 6 rese?as cada una.', 'Reseñas listas: % pastelerías recibieron 6 reseñas cada una.'),
  ('Rico, aunque esperaba un poco m??s de relleno por el precio.', 'Rico, aunque esperaba un poco más de relleno por el precio.'),
  ('Rico, aunque esperaba un poco m?s de relleno por el precio.', 'Rico, aunque esperaba un poco más de relleno por el precio.'),
  ('Riqu??sima, volver??a a pedir.', 'Riquísima, volvería a pedir.'),
  ('Riqu??simo y se nota que usan buenos ingredientes.', 'Riquísimo y se nota que usan buenos ingredientes.'),
  ('Riqu?sima, volver?a a pedir.', 'Riquísima, volvería a pedir.'),
  ('Riqu?simo y se nota que usan buenos ingredientes.', 'Riquísimo y se nota que usan buenos ingredientes.'),
  ('Rosa Mu??oz', 'Rosa Muñoz'),
  ('Rosa Mu?oz', 'Rosa Muñoz'),
  ('Se acabaron en un d??a, muy ricas con caf??.', 'Se acabaron en un día, muy ricas con café.'),
  ('Se acabaron en un d?a, muy ricas con caf?.', 'Se acabaron en un día, muy ricas con café.'),
  ('Sin leche ni huevo, igual de h??meda.', 'Sin leche ni huevo, igual de húmeda.'),
  ('Sin leche ni huevo, igual de h?meda.', 'Sin leche ni huevo, igual de húmeda.'),
  ('Sof??a Reyes', 'Sofía Reyes'),
  ('Sof?a Reyes', 'Sofía Reyes'),
  ('Somos nuevas en el barrio: cupcakes y tortas de colores para cumplea??os.', 'Somos nuevas en el barrio: cupcakes y tortas de colores para cumpleaños.'),
  ('Somos nuevas en el barrio: cupcakes y tortas de colores para cumplea?os.', 'Somos nuevas en el barrio: cupcakes y tortas de colores para cumpleaños.'),
  ('Todo parti? en 2012 en la cocina de mi casa. Mi abuela me dej? su cuaderno de recetas.', 'Todo partió en 2012 en la cocina de mi casa. Mi abuela me dejó su cuaderno de recetas.'),
  ('Todo parti?? en 2012 en la cocina de mi casa. Mi abuela me dej?? su cuaderno de recetas.', 'Todo partió en 2012 en la cocina de mi casa. Mi abuela me dejó su cuaderno de recetas.'),
  ('Tom??s Fuentes', 'Tomás Fuentes'),
  ('Tom??s Herrera', 'Tomás Herrera'),
  ('Tom?s Fuentes', 'Tomás Fuentes'),
  ('Tom?s Herrera', 'Tomás Herrera'),
  ('Torta ??pera', 'Torta ópera'),
  ('Torta ?pera', 'Torta ópera'),
  ('Torta de manjar l??cuma', 'Torta de manjar lúcuma'),
  ('Torta de manjar l?cuma', 'Torta de manjar lúcuma'),
  ('Torta de pi??a', 'Torta de piña'),
  ('Torta de pi?a', 'Torta de piña'),
  ('Treinta a??os horneando para la familia y ahora para el barrio. Todo con mantequilla de verdad.', 'Treinta años horneando para la familia y ahora para el barrio. Todo con mantequilla de verdad.'),
  ('Treinta a?os horneando para la familia y ahora para el barrio. Todo con mantequilla de verdad.', 'Treinta años horneando para la familia y ahora para el barrio. Todo con mantequilla de verdad.'),
  ('Tres pisos de colores, decoraci??n a pedido.', 'Tres pisos de colores, decoración a pedido.'),
  ('Tres pisos de colores, decoraci?n a pedido.', 'Tres pisos de colores, decoración a pedido.'),
  ('Una persona es al??rgica al man??', 'Una persona es alérgica al maní'),
  ('Una persona es al?rgica al man?', 'Una persona es alérgica al maní'),
  ('Valentina P??rez', 'Valentina Pérez'),
  ('Valentina P?rez', 'Valentina Pérez'),
  ('Volc??n de chocolate', 'Volcán de chocolate'),
  ('Volc?n de chocolate', 'Volcán de chocolate'),
  ('Ya es mi pasteler??a de confianza, siempre cumplen.', 'Ya es mi pastelería de confianza, siempre cumplen.'),
  ('Ya es mi pasteler?a de confianza, siempre cumplen.', 'Ya es mi pastelería de confianza, siempre cumplen.');

-- 2. Arregla cada columna de texto donde pueden estar (si la columna existe)
DO $$
DECLARE
    n INT;
    total INT := 0;
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'resenas' AND column_name = 'texto') THEN
        UPDATE resenas x SET texto = a.bueno FROM arreglo a WHERE x.texto = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'resenas' AND column_name = 'respuesta') THEN
        UPDATE resenas x SET respuesta = a.bueno FROM arreglo a WHERE x.respuesta = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'usuarios' AND column_name = 'nombre') THEN
        UPDATE usuarios x SET nombre = a.bueno FROM arreglo a WHERE x.nombre = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'productos' AND column_name = 'nombre') THEN
        UPDATE productos x SET nombre = a.bueno FROM arreglo a WHERE x.nombre = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'productos' AND column_name = 'descripcion') THEN
        UPDATE productos x SET descripcion = a.bueno FROM arreglo a WHERE x.descripcion = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'tamanos_producto' AND column_name = 'nombre') THEN
        UPDATE tamanos_producto x SET nombre = a.bueno FROM arreglo a WHERE x.nombre = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'pastelerias' AND column_name = 'nombre') THEN
        UPDATE pastelerias x SET nombre = a.bueno FROM arreglo a WHERE x.nombre = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'pastelerias' AND column_name = 'historia') THEN
        UPDATE pastelerias x SET historia = a.bueno FROM arreglo a WHERE x.historia = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'pastelerias' AND column_name = 'direccion') THEN
        UPDATE pastelerias x SET direccion = a.bueno FROM arreglo a WHERE x.direccion = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'pastelerias' AND column_name = 'comuna') THEN
        UPDATE pastelerias x SET comuna = a.bueno FROM arreglo a WHERE x.comuna = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'pastelerias' AND column_name = 'mensaje_pausa') THEN
        UPDATE pastelerias x SET mensaje_pausa = a.bueno FROM arreglo a WHERE x.mensaje_pausa = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'packs_merma' AND column_name = 'titulo') THEN
        UPDATE packs_merma x SET titulo = a.bueno FROM arreglo a WHERE x.titulo = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'packs_merma' AND column_name = 'descripcion') THEN
        UPDATE packs_merma x SET descripcion = a.bueno FROM arreglo a WHERE x.descripcion = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'direcciones' AND column_name = 'alias') THEN
        UPDATE direcciones x SET alias = a.bueno FROM arreglo a WHERE x.alias = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'direcciones' AND column_name = 'comuna') THEN
        UPDATE direcciones x SET comuna = a.bueno FROM arreglo a WHERE x.comuna = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'postulaciones' AND column_name = 'nombre_pasteleria') THEN
        UPDATE postulaciones x SET nombre_pasteleria = a.bueno FROM arreglo a WHERE x.nombre_pasteleria = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'postulaciones' AND column_name = 'descripcion') THEN
        UPDATE postulaciones x SET descripcion = a.bueno FROM arreglo a WHERE x.descripcion = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'postulaciones' AND column_name = 'direccion') THEN
        UPDATE postulaciones x SET direccion = a.bueno FROM arreglo a WHERE x.direccion = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'postulaciones' AND column_name = 'comuna') THEN
        UPDATE postulaciones x SET comuna = a.bueno FROM arreglo a WHERE x.comuna = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'dias_cerrados' AND column_name = 'motivo') THEN
        UPDATE dias_cerrados x SET motivo = a.bueno FROM arreglo a WHERE x.motivo = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'pedidos' AND column_name = 'nota') THEN
        UPDATE pedidos x SET nota = a.bueno FROM arreglo a WHERE x.nota = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'pedido_items' AND column_name = 'nombre') THEN
        UPDATE pedido_items x SET nombre = a.bueno FROM arreglo a WHERE x.nombre = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'categorias' AND column_name = 'nombre') THEN
        UPDATE categorias x SET nombre = a.bueno FROM arreglo a WHERE x.nombre = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'emprendulce' AND table_name = 'alergenos' AND column_name = 'nombre') THEN
        UPDATE alergenos x SET nombre = a.bueno FROM arreglo a WHERE x.nombre = a.malo;
        GET DIAGNOSTICS n = ROW_COUNT; total := total + n;
    END IF;
    RAISE NOTICE 'Textos arreglados: %', total;
END $$;
COMMIT;
