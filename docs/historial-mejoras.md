# Historial de mejoras (desde el 10 dic 2026)

> Se movió tal cual desde `CLAUDE.md` el 24 dic 2026 (estaba dentro de "Estado actual"). Cuando el texto dice
> "arriba", "abajo", "más abajo" o "el resumen", se refiere a cómo estaba en `CLAUDE.md`.
> De lo más nuevo a lo más viejo. El "Resumen rápido" de `CLAUDE.md` dice en qué estado está cada cosa.

**PDF por WhatsApp y delivery con mapa (1 ene 2027)**

Pedido del dueño, con 4 capturas (ya había probado el envío por WhatsApp y le llegó como texto): que vaya en **PDF**,
que en "Cuenta cobrada" el número esté **a la vista**, y que **Nuevo delivery** sea como su ejemplo, con Google Maps o
Apple Maps.

- **PDF:** se arma en el navegador a partir del mismo documento que se imprime (logo, mensaje, papel de 58 u 80 mm y lo
  oculto en Configuración), sin librerías nuevas (`core/{pdf,ticket-pdf}.ts`).
- **Envío:** WhatsApp **no deja que una página adjunte un archivo** a un chat. Dos caminos: **Enviar** (descarga el PDF
  y abre el chat de ese número; se adjunta a mano) y **Compartir** (solo donde el navegador lo permite: celular, o
  Windows con la app de WhatsApp; lleva el archivo pero hay que elegir el contacto). Adjuntarlo solo pediría la API de
  WhatsApp Business (con costo). El recuadro está en "Cuenta cobrada" y en "Boletas y facturas".
- **Delivery:** dos columnas (datos y mapa) que entran sin deslizar. Casilla para la **ubicación que manda el cliente**
  (si se pega en Dirección, pasa sola), "Abrir en Google Maps", "Apple Maps", y para el motorizado "Copiar enlace" y
  "Enviar por WhatsApp". "Ver mapa" en la tarjeta del tablero y en el pedido. Para llevar: ventana angosta, sin mapa.
- **Mapa dentro de la ventana:** con la clave de Google (opcional, ver `docs/mapas.md`). Sin clave se usa la vista
  antigua de Google, **que puede no mostrarse**.
- No entró: distancia y costo de envío calculados por YUZU (API de Google de pago), ni el mapa de Apple incrustado.
- Base: `V45__ubicacion_delivery.sql` (`pedidos.ubicacion`).

**Verificado de verdad:** `mvn clean test` (376 pruebas, 1 nueva), `ng build` de los 2 frontends, navegador
(Playwright): PDF descargado, leído y convertido a imagen (80 y 58 mm, con logo y anulado), envío desde los dos lados;
delivery a 1535 × 693, 1366 × 640 y celular, claro y oscuro, enlaces, guardado y edición. **No probado:** el mapa de
Google de verdad (aquí no hay acceso), WhatsApp de verdad, "Compartir" en un celular o en Windows, ni en la PC del
dueño.

**Archivos:** `backend/`: `V45`, `pedido/{Pedido,EntregaRequest,EntregaDto,ReglasEntrega,PedidosService}`,
`pedido/{OrigenController,OrigenDto}` (nuevos), `ReglasEntregaTest`. `app-cliente/`: `core/{pdf,ticket-pdf,mapas}.ts`
(nuevos), `pages/comprobantes/enviar-comprobante.*` (nuevo) y `enviar-whatsapp.*`, `pages/llevar/`
(`datos-entrega.{ts,html}`, `datos-entrega-mapa.css` y `llevar-mapa.css` nuevos, `llevar.{ts,html}`),
`pages/salon/{pedido.ts,pedido.html,pedido-cobro.css}`, `core/{whatsapp,pedidos.api}.ts`. Raíz: `docker-compose.yml`,
`.env.example`, `docs/mapas.md`.

**Consola rediseñada, correcciones y envío por WhatsApp (1 ene 2027)**

Pedido del dueño, con 3 capturas: la lista de restaurantes y "Nuevo restaurante" como sus ejemplos, ver la contraseña,
poder corregir un plan mal puesto en pagos hechos por fuera de Culqi, optimizar todo eso y enviar comprobantes por
WhatsApp vinculando el suyo.

- **Lista:** precio del plan, aviso amarillo si vence en 10 días o menos (y contador en "Revisar vencimientos"), botones
  Renovar / Entrar como soporte / Administradores y enlaces Pagos, Editar, Plan, Agregar sucursal, Suspender. En
  angosto, una tarjeta por restaurante.
- **Nuevo restaurante:** dos columnas en tres pasos, sufijo del dominio, fecha del primer vencimiento a la vista,
  WhatsApp opcional y ojo para ver la contraseña.
- **Renovar:** se puede elegir otro plan (se le cambia en el mismo paso, con la revisión de límites), meses, cuánto pagó
  de verdad, método y operación; muestra la nueva fecha y al final la constancia para enviar.
- **Pagos:** historial; el **último pago hecho a mano** se puede **corregir** (plan, meses, monto, método, operación) o
  **anular** con motivo. El vencimiento se recalcula; si alguien lo cambió a mano después, no se toca. Nada se borra:
  lo anulado queda tachado, no cuenta en las métricas y su número de operación queda libre. Los de Culqi no se tocan.
- **Editar:** nombre, RUC, WhatsApp y fecha de vencimiento (con motivo). El subdominio no (rompería enlaces y QR).
- **Cambios hechos a mano:** quedan anotados con quién y cuándo (también el cambio de plan).
- **WhatsApp:** abre `wa.me` con el mensaje ya escrito y **la persona lo envía** desde su WhatsApp (se vincula en
  WhatsApp Web). En la consola, la constancia de pago; en el restaurante, boletas, facturas y notas desde "Boletas y
  facturas" y desde "Cuenta cobrada". El número sale del pedido, del cliente frecuente o del dueño.
- No entró: envío automático sin tocar nada (pide la API de WhatsApp Business de Meta: verificación, plantillas y costo
  por mensaje) ni adjuntar PDF. Las librerías no oficiales no se usaron: Meta puede bloquear el número.
- Base: `V44__correcciones_plataforma.sql` (`restaurantes.whatsapp`, columnas de anulación y corrección en `pagos`,
  tabla `cambios_consola`).

**Verificado de verdad:** `mvn clean test` (375 pruebas, 4 nuevas), `ng build` de los 2 frontends y navegador
(Playwright): alta, renovar con otro plan, corregir, anular, editar, suspender y reactivar, 1535 × 693, 1200 y celular,
claro y oscuro; el enlace de WhatsApp y su mensaje en los dos lados. **No probado:** abrir WhatsApp de verdad (aquí no
hay acceso) ni en la PC del dueño.

**Archivos:** `backend/`: `V44`, `plataforma/` (`Correcciones{Service,Controller}`, `ReglasCorrecciones`,
`CambioConsola*`, DTOs nuevos; `PlataformaService`, `PlataformaController`, `MetricasService`, `RenovarRequest`,
`RestauranteCrearRequest`, `RestauranteResumenDto`), `pago/{Pago,PagoRepository}`, `restaurante/Restaurante`,
`caja/{TicketService,TicketVentaDto}`, 2 pruebas. `app-plataforma/`: `pages/restaurantes/` (`nuevo-restaurante`,
`renovar-restaurante`, `pagos-restaurante`, `editar-restaurante`, `formulario-pago`, `enviar-whatsapp`, `ventana.css`,
`restaurantes-lista.css` nuevos; `restaurantes.{ts,html}`), `core/{pagos,whatsapp}.ts` (nuevos),
`core/plataforma.api.ts`. `app-cliente/`: `core/whatsapp.ts` y `pages/comprobantes/enviar-whatsapp.*` (nuevos),
`comprobantes.{ts,html}`, `pedido.{ts,html}`, `pedido-cobro.css`, `core/caja.api.ts`.

**Cobro en dos columnas y "Boletas y facturas" (1 ene 2027)**

Pedido del dueño, con 4 capturas: un apartado junto a "Ver mi plan" para ver boletas, facturas y notas de crédito (como
su ejemplo de facturación SUNAT), y que la ventana de cobrar no obligue a deslizar (como su ejemplo de pago).

- **SUNAT sigue en pausa: YUZU no envía nada.** No se inventan estados "Aceptado", XML ni CDR. La pantalla, la ventana
  de cobro y lo impreso dicen "No se envía a SUNAT / sin validez tributaria", y que **lo registrado ahora no se podrá
  enviar después** (SUNAT solo recibe en los días siguientes a emitir). Para conectar hace falta que el dueño decida el
  camino (proveedor OSE/PSE o envío propio con certificado digital) y el RUC emisor de cada restaurante.
- **Cobrar:** dos columnas (a la izquierda los platos y el total; a la derecha comprobante, cliente y puntos, forma de
  pago, propina y efectivo). Formas de pago en botones: tocar cambia; si se bajó un monto, tocar otra completa la
  diferencia. En celular va en una columna, con Confirmar siempre visible.
- **Comprobante:** Nota de venta (por defecto, el ticket de siempre), Boleta (DNI opcional; con más de S/ 700 piden DNI
  y nombre) o Factura (RUC con dígito verificador y razón social). Boleta y factura piden que el negocio tenga RUC.
  Los datos usados antes con un DNI o RUC vuelven solos.
- **Numeración** por restaurante: B001 y F001; al anular una venta con boleta o factura queda su nota de crédito (BC01 o
  FC01). El número nunca se reutiliza.
- **Boletas y facturas** (enlace en la franja del plan; administrador y cajero): tarjetas, pestañas por tipo, fechas,
  buscador, Ver e Imprimir (también guarda PDF). Las ventas de antes salen como notas de venta.
- **Menú en pantallas bajas:** en la PC del dueño (1535 × 693 con el zoom de Windows) la tarjeta de sesión quedaba
  cortada. "En vivo" pasó junto al logo y "Cambiar de sucursal" es un cuarto botón, "Sucursal".
- No entró: envío a SUNAT, XML/CDR, correo al cliente, resumen diario, bajas, ni "Izipay / POS" como forma de pago
  aparte (hoy es "Tarjeta").

**Verificado de verdad:** `mvn clean test` (371 pruebas, 6 nuevas: reglas y recorrido contra MySQL con numeración,
nota de crédito, permisos y otro restaurante), `ng build` de los 2 frontends y navegador (Playwright) a 1535 × 693: sin
deslizar en nota, boleta, factura, puntos, propina y división; combinar pagos; cobro por separado; lista, filtros, vista
y nota de crédito; celular; menú con dos sucursales. **No probado:** en la PC del dueño ni en una impresora térmica.

**Archivos:** `backend/`: `V43__comprobantes.sql`, paquete `comprobante/` (nuevo), `caja/{CobroService,CobrarRequest,
CobrarParteRequest,CobroDto,AnulacionVentaService,TicketService,TicketVentaDto}`, `pedido/PedidoRepository`,
`config/SecurityConfig`, pruebas en `comprobante/`. `app-cliente/`: `pages/comprobantes/` (nuevo), `pages/salon/`
(`comprobante-cobro.{ts,html,css}` y `pedido-cobro.css` nuevos, `pedido.{ts,html}`), `core/comprobantes.api.ts` (nuevo),
`core/{caja.api,ticket}.ts`, `app.routes.ts`, `pages/shell/{shell.html,shell-pie.css,shell-plan-cobro.css}`.

**Precio según el día, buscadores y menú compacto (1 ene 2027)**

Pedido del dueño, con capturas de ejemplo: buscador en Platos y Toppings (como en Insumos), achicar la parte de abajo
del menú, y que un plato pueda costar distinto según el día (10 de lunes a viernes y otro precio sábado y domingo), o
igual todos los días.

- **Precio de venta** (Productos > Editar): "Todos los días" o "Según el día", y dentro "Lun–Vie / Sáb–Dom" o "Por cada
  día (L–D)", con "Aplicar a todos" (copia el primer precio escrito a los 7 días). Dice qué día es hoy y cuánto se
  cobra. Con precios distintos, el margen de la receta sale como rango; en la lista dice "según el día".
- **Qué precio se cobra:** el del día **en hora de Lima** al agregar el plato a la cuenta (cambia a medianoche). Lo ya
  agregado no cambia; solo se vuelve a calcular si se cambian los toppings de algo sin enviar. La carta QR muestra el de
  hoy. Copiar la carta a otra sucursal copia los precios por día.
- Base: `V42__precios_por_dia.sql` (`productos.precios_dia`, 7 valores de lunes a domingo; vacío = `precio` siempre).
  Con precios por día, `precio` guarda el del lunes. `ProductoDto.precio` es **el de hoy** (así la pantalla de pedido no
  cambió) y `preciosDia` los 7. La regla está en `ReglasPrecio`.
- **Buscadores** en Platos y bebidas y en Toppings (sin tildes ni mayúsculas, dentro de la categoría o grupo elegido).
- **Menú:** tres botones (Sonido, Impr., Oscuro) y una tarjeta con iniciales, restaurante, rol y nombre, y cerrar
  sesión. "Cambiar de sucursal" sigue igual.
- No entró: precio por hora, por fechas especiales (feriados) ni precio por día en los toppings.

**Verificado de verdad:** `mvn clean test` (365 pruebas, 3 nuevas: regla por día y recorrido contra MySQL: pedido, carta
QR, copia a sucursal y vuelta a "todos los días"), `ng build` de los 2 frontends y navegador (Playwright): guardar y
reabrir, error si falta un día, cobro y carta QR con el precio de hoy, margen en rango, buscadores, botones del menú,
oscuro, claro y celular. **No probado:** en la PC del dueño, ni el cambio de precio pasando la medianoche de verdad.

**Archivos:** `backend/`: `V42__precios_por_dia.sql`, `catalogo/{ReglasPrecio,PreciosDiaConverter}` (nuevos),
`Producto`, `ProductoDto`, `ProductoRequest`, `CatalogoService`, `CopiaCartaService`, `pedido/PedidosService`,
`carta/CartaService`, pruebas `ReglasPrecioTest` y `PrecioPorDiaTest`. `app-cliente/`: `configuracion/productos/`
(`precio-dias.{ts,html,css}` nuevos, `productos.{ts,html}`, `productos-editar.css`, `receta-producto.{ts,html}`),
`configuracion/toppings/toppings.{ts,html}`, `configuracion/catalogo/buscador.css` (nuevo), `pages/shell/`
(`shell-pie.css` nuevo, `shell.{html,ts}`), `core/catalogo.api.ts` y dos textos de ayuda (`impresion.html`,
`impresiones-cuenta.html`).

**Mesas: un salón a la vez (1 ene 2027)**

Pedido del dueño, con dos capturas de otro sistema (salones a la izquierda, mesas a la derecha): no estar bajando para
llegar al siguiente salón.

- A la izquierda la lista de salones (en celular, arriba): cuántas mesas ocupadas tiene cada uno y sus avisos (por
  cobrar, listos, llaman), para no perder de vista el salón que no se mira. Con un solo salón no aparece la lista.
- A la derecha, solo las mesas del salón elegido, con las mismas tarjetas (un poco más juntas). Los filtros y sus
  números son del salón elegido.
- Se recuerda el salón en ese equipo; al volver de cobrar, se muestra el salón de la mesa cobrada.

**Verificado de verdad:** `ng build` y navegador (Playwright): 1 y 2 salones (10 y 20 mesas), filtros, volver de una
mesa, atajo Cobrar, 1919 sin bajar, 1366 (claro) y celular. En 1366 × 768 un salón de 20 mesas todavía baja un poco.
**No probado:** en la PC del dueño, ni la lluvia de billetes tras cambiar de salón.

**Archivos:** solo `app-cliente/`: `pages/salon/salon.{ts,html}` y `salon-por-salon.css` (nuevo).

**Inicio, Inventario, Clientes y Caja como los ejemplos del dueño (1 ene 2027)**

- **Inicio:** ventas de hoy (y cambio contra ayer), mesas, para llevar y cocina, caja del turno, "Por cobrar o entregar
  ahora" (precuentas, platos listos y pedidos para llevar terminados), ventas por canal, lo más vendido, inventario y
  compras por pagar. Por rol: ventas y compras solo el administrador; la caja, administrador y cajero; la cocina ve
  platos por preparar e inventario. Del ejemplo no se hizo "Turno tarde" (no hay turnos con nombre) ni "Reservas" como
  canal de venta (los canales son Mesas, Para llevar y Delivery).
- **Inventario:** tarjetas (activos, valorizado, agotados, sin costo), filtro "Sin costo", columnas Stock/Mín., Costo y
  Valorizado, y **Conteo físico** (`POST /api/inventario/conteo`, solo administrador: ajusta lo que no coincide). Se
  actualiza solo (se quitó "Actualizar") y se quitó el botón "Recetas" (la receta está en cada plato;
  `/inventario/recetas` sigue para los enlaces de Informes). En laptop angosta se oculta la columna "Valorizado".
- **Clientes:** lista a la izquierda y ficha a la derecha (en celular, primero la lista).
- **Caja:** efectivo con su fórmula, cifras del turno, cobrado por método con barra, y pestañas (cobradas,
  ingresos/egresos, anuladas) con buscador. "Cuentas sin cobrar" cuenta mesas y para llevar. La caja cerrada quedó igual.
- Nuevo: `GET /api/inicio/cocina` (platos de hoy y tiempo promedio; sin montos).

**Verificado de verdad:** `mvn clean test` (362, incluida `ConteoYCocinaTest`), `ng build` de los 2 frontends y
recorridos en navegador (Playwright) con un día de ventas armado: 1919, 1366 (claro) y celular, los 4 roles, conteo,
ajuste de puntos, cobrar desde Inicio y cerrar caja. **No probado:** en la PC del dueño.

**Archivos:**
- `backend/`: `inicio/` (nuevo), `inventario/ConteoRequest` y `ConteoDto` (nuevos), `InventarioController`,
  `InventarioService`, `pedido/PedidoItemRepository`; `ConteoYCocinaTest`.
- `app-cliente/`: `pages/inicio/inicio.{ts,html,css}`, `core/inicio.api.ts`, `inventario.{ts,html}` e
  `inventario-panel.css`, `core/inventario.api.ts`, `clientes.{ts,html}` y `clientes-panel.css`, `caja.{ts,html}` y
  `caja-panel.css`, `llevar.ts` (abre el pedido nuevo desde Inicio).

**El costo de cada insumo, en su ficha (31 dic 2026)**

El dueño no veía el margen de sus platos porque no había dónde escribir cuánto le cuesta cada insumo. Pidió la ventana
como su ejemplo.

- **Editar / Nuevo insumo** en dos columnas: "Datos e inventario" (con "Stock actual > Ajustar" y proveedor habitual) y
  "Costos y rendimiento": costo unitario, costo real neto, valor en stock, **¿Cómo lo compras?** (presentación, cuánto
  trae, cuánto costó), **merma %**, última compra y **en qué recetas se usa**.
- El costo que vale es **el más nuevo**: lo escrito en la ficha o la última compra o entrada con precio. Guardar sin
  cambiar los números de una compra no los vuelve "escritos a mano".
- **Merma:** costo real = costo / (1 − merma). Recetas, margen y el informe de margen usan el **costo real** (en el
  ejemplo del dueño las recetas salían sin merma; se decidió incluirla y avisarle). La merma no cambia el descuento de
  stock.
- La lista de insumos tiene la columna **Costo** ("Poner costo" si falta). Los costos son solo del administrador.
- Al copiar la carta con insumos a otra sucursal, viajan el costo y la merma (no el proveedor).

**Verificado de verdad:** `mvn clean test` (360, incluidas `CostoInsumoTest` y `ReglasCostoTest`), `ng build` de los 2
frontends y un recorrido en navegador (Playwright): poner costo, merma, ajustar stock desde la ficha, el margen del
plato, una compra más nueva, insumo nuevo, computadora (oscuro y claro, 1366 y 1919), celular y rol cocina.
**No probado:** en la PC del dueño.

**Archivos:**
- `backend/`: `V41__costo_insumos.sql`; en `inventario/`: `CostosInsumoService`, `CostosInsumoController`,
  `FichaCostoDto`, `CostoInsumoRequest`, `ReglasCosto` (nuevos), `Insumo`, `InsumoRequest`, `CostoInsumoDto`,
  `InventarioService`, `MovimientoInsumoRepository`, `RecetaRepository`, `RecetasService`, `RecetasController`;
  `compra/CompraLineaRepository`, `catalogo/CopiaCartaService`, `informes/` (`InformesDetalleService`,
  `InformesRepositorio`, `CalculosDetalle`, `FilasDetalle`), `config/SecurityConfig`; pruebas.
- `app-cliente/`: `inventario/costo-insumo.{ts,html,css}`, `insumo-ficha.css` y `configuracion/catalogo/ventana-doble.css`
  (nuevos), `inventario.{ts,html}`, `core/inventario.api.ts`, `receta-producto.{ts,html}`, `productos.{ts,html}` y
  `productos-editar.css`.

**La receta dentro del producto (31 dic 2026)**

Pedido del dueño, con un ejemplo de la ventana que quería: que la receta esté en Platos y bebidas, al editar el plato,
"todo ordenado".

- La ventana **Editar / Nuevo producto** tiene dos columnas (en celular, una debajo de la otra): "Datos generales" y
  "Receta e insumos", con **costo de receta**, **margen bruto**, cada insumo con su costo, y la fila "Elige un insumo /
  cantidad / + Agregar". Se guarda todo con un solo botón.
- El costo de cada insumo es el de su **última compra o entrada con precio** (igual que el informe de margen). Si a
  alguno le falta, el costo y el margen salen "—" y dice cuál es. El margen es sobre el precio de venta, sin separar
  IGV. Los costos solo los ve el administrador.
- **"Descontar inventario al vender"** (nuevo): apagado, al cobrar no se descuenta el stock de ese plato; la receta se
  queda para ver su costo. Encendido por defecto.
- Se quitó la pestaña **Recetas** de Productos (la lista tiene la columna "Receta"). La página **Inventario > Recetas**
  sigue como estaba.
- Si el producto se guarda pero la receta falla, la ventana lo dice y queda editando ese producto (no crea otro).

**Verificado de verdad:** `mvn clean test` (357, incluida `RecetaDelProductoTest`: costos, permisos, aislamiento y que
con el interruptor apagado vender no mueve el stock), `ng build` de los 2 frontends y un recorrido en navegador
(Playwright) en computadora (oscuro y claro), celular y rol cocina. **No probado:** en la PC del dueño.

**Archivos:**
- `backend/`: `V40__productos_descuenta_inventario.sql`; `inventario/CostoInsumoDto` (nuevo), `RecetaDto`,
  `RecetaRequest`, `RecetasService`, `RecetasController`, `ConsumoService`; `catalogo/Producto`, `ProductoRepository`,
  `CopiaCartaService`; `RecetaDelProductoTest`.
- `app-cliente/`: `configuracion/productos/receta-producto.{ts,html,css}` y `productos-editar.css` (nuevos),
  `productos.{ts,html}`, `core/inventario.api.ts`, `catalogo/catalogo.ts`, `app.routes.ts`, `inventario/recetas.{ts,html}`.

**Categorías en Insumos, Recetas y Toppings (31 dic 2026)**

Pedido del dueño, con capturas de las tres pestañas: que tengan categorías, "como el de los productos", para que no
esté todo suelto.

- **Insumos:** categorías propias (Verduras, Carnes…), con "Nueva categoría". En la ventana se marcan de una vez los
  insumos que van ahí; también se elige en la ficha de cada insumo (si hay una categoría abierta, el insumo nuevo sale
  ya con esa). Al eliminar una categoría sus insumos no se borran: quedan "Sin categoría". La ven administrador, caja y
  cocina; solo el administrador la cambia. Vale igual para el menú **Inventario**.
- **Recetas:** no lleva categorías nuevas; la lista de la izquierda son las de la carta. Al armar una receta, los
  insumos salen agrupados por su categoría.
- **Toppings:** no se agregó un nivel encima de los grupos: **el grupo es la categoría**. A la izquierda los grupos y a
  la derecha sus toppings en tabla, con "Nuevo topping", precio, "Se acabó / Ya hay" y Editar. "Cambiar platos y
  reglas" abre la ventana del grupo de siempre.
- Al copiar la carta con insumos a otra sucursal, se copian también sus categorías.

**Verificado de verdad:** `mvn clean test` (356, incluida `CategoriasInsumoTest`: permisos, aislamiento entre
restaurantes, copiar a sucursal y eliminar sin perder insumos), `ng build` de los 2 frontends y un recorrido en
navegador (Playwright) en computadora, celular y con el rol cocina, en modo oscuro. **No probado:** en la PC del dueño;
el modo claro no se revisó con capturas.

**Archivos:**
- `backend/`: `V39__categorias_insumo.sql`; en `inventario/`: `CategoriaInsumo`, `CategoriaInsumoDto`,
  `CategoriaInsumoRepository`, `CategoriaInsumoRequest`, `CategoriasInsumoController`, `CategoriasInsumoService`
  (nuevos), `Insumo`, `InsumoDto`, `InsumoRequest`, `InventarioService`; `catalogo/CopiaCartaService`;
  `CategoriasInsumoTest`.
- `app-cliente/`: `configuracion/catalogo/panel-categorias.{ts,css}` y `con-categorias.css` (nuevos),
  `core/inventario.api.ts`, `inventario.{ts,html}` e `inventario-categorias.css`, `recetas.{ts,html}`,
  `toppings.{ts,html}` y `toppings-tabla.css`.

**Productos en pestañas: platos, insumos, recetas y toppings (31 dic 2026)**

Pedido del dueño, con la captura de otro sistema (pestañas "Platos y bebidas, Combos, Insumos, Toppings"): no estar
saliendo y volviendo a entrar, y que en Configuración se vea solo "Productos" con su descripción.

- **Configuración > Productos** abre con pestañas: **Platos y bebidas, Insumos, Recetas y Toppings**. Se cambia sin salir.
  En Configuración ya no hay una tarjeta aparte de toppings (buscar "topping" lleva a Productos).
- "Insumos" y "Recetas" son las mismas pantallas de Inventario (el menú **Inventario** sigue igual). Se agregó Recetas,
  que no estaba en el ejemplo, porque va con la carta.
- Por rol: administrador ve las 4; cajero y cocina, Platos e Insumos; mozo, solo los platos (sin pestañas).
  `/configuracion/toppings` redirige a la pestaña.
- **No se hizo Combos:** YUZU todavía no tiene combos (sería un módulo aparte).
- De paso se arreglaron tres pantallas que en celular se salían de ancho desde antes: Productos, Inventario y Recetas.

**Verificado de verdad:** `ng build` y un recorrido en navegador (Playwright) con los 4 roles, computadora y celular.
El backend no cambió. **No probado:** en la PC del dueño.

**Archivos:** solo `app-cliente/`: `pages/configuracion/catalogo/` (nuevo), `app.routes.ts`, `configuracion.ts`,
`productos` (más `productos-celular.css`), `toppings.html`, `inventario` y `recetas` (más `tabla-celular.css`).

**Toppings y opciones de los platos (31 dic 2026)**

El dueño pidió toppings. **Decidió:** grupos de opciones (sirven para extras, tamaños o presentaciones y término) y que
por ahora **no** descuenten inventario.

- **Configuración > Toppings y opciones** (solo administrador): cada grupo tiene nombre, si es obligatorio, si se elige
  una o varias (hasta N), sus opciones con precio (vacío = sin costo), "Hay" (desmarcar = agotada) y en qué platos va
  (con "todos" por categoría).
- **Al pedir:** el plato con grupos abre una ventana (opciones, cantidad y nota) con el total en el botón. "Cambiar
  opciones" en los platos sin enviar. Iguales con las mismas opciones se suman en una línea; distintas van aparte.
- **El precio:** el recargo va dentro del precio unitario de la línea, así caja, descuentos, división, puntos e informes
  no cambian. Lo elegido se copia en `pedido_items.opciones`: cambiar la carta no altera lo ya pedido.
- **Dónde sale:** la cuenta, Cocina, comanda (sin precios de fábrica), precuenta y ticket (con el precio de cada uno),
  nota de entrega, cobro por separado, reimpresión, la carta del QR y al copiar la carta a otra sucursal. En
  Configuración de papeles hay dos casillas nuevas: "Toppings y opciones" y "Precio de cada topping".

**No incluido:** descontar insumos (así que el informe de margen suma lo que se cobra por toppings pero no su costo),
pedir dos veces la misma opción (se crea, por ejemplo, "Doble huevo") y un informe de toppings más vendidos.

**Verificado de verdad:** `mvn clean test` (355 pruebas, 5 nuevas), `ng build` de los 2 frontends y un recorrido en
navegador (Playwright): crear grupos, pedir desde el celular, cambiar, Cocina, comanda, precuenta, ticket, carta QR y
modo oscuro. **No probado:** en la PC del dueño ni en una impresora térmica.

**Archivos:** `backend/`: `V38__toppings.sql`, paquete `opciones/` y sus pruebas, `pedido/`, `cocina/`, `caja/`,
`impresion/`, `carta/`, `catalogo/CopiaCartaService.java`, `config/SecurityConfig.java`. `app-cliente/`:
`core/opciones.api.ts`, `pages/configuracion/toppings/`, `pages/salon/` (con `elegir-opciones.*`), `cocina`, `carta`,
`core/ticket.ts`, `core/documentos.ts`. `app-plataforma/`: el mensaje al crear una sucursal.

**Formatos de comanda, precuenta y ticket con más detalle (26 dic 2026)**

Pedido del dueño, con dos capturas de otro sistema (BrainPOS) como ejemplo: "modifícalos y que sea mejor".

- **Configuración > Comandas, precuenta y ticket:** los datos se eligen en casillas agrupadas (negocio, atención,
  cliente, platos, diseño), cada sección puede ir **grande** y/o en **negrita**, la vista previa se ve como **Mesa, Para
  llevar o Delivery** y se queda a la vista al bajar, y "Volver a lo de fábrica".
- **Comanda:** ahora puede salir con cliente, teléfono, dirección, referencia y observación (la nota del pedido para
  llevar o delivery), precio unitario y total, agrupada por categoría, con líneas dobles en la cabecera y líneas al
  final. De fábrica: agrupada y sin precios.
- **Precuenta y ticket:** nombre comercial y razón social por separado, "Atención: salón · mesa" o tipo de pedido,
  datos del cliente (DNI, teléfono, dirección, referencia), notas, total en letras, "Forma de pago" y **desglose de
  IGV opcional** (se escribe la tasa; vacío no se muestra).
- **Lo ya guardado** sigue igual salvo que la comanda trae las líneas y las categorías nuevas (`V37` deja oculto lo que
  de fábrica no se imprime). Las comandas antiguas se siguen abriendo.

**No incluido a propósito:** toppings/extras, combos o menús, presentaciones ("Fuente", "Personal") y tiempos (1.er,
2.º): la carta de YUZU no tiene esos datos (sería un módulo aparte). Tampoco "boleta electrónica" ni QR: el ticket es
interno hasta que se haga SUNAT. Las mesas no tienen observación general (cada plato tiene su nota).

**Verificado de verdad:** `mvn clean test` (350 pruebas), `ng build` de los 2 frontends y un recorrido en navegador
(Playwright) donde se imprimieron (capturado, sin papel) una comanda de delivery, una precuenta y un ticket. Total en
letras probado con varios montos. **No probado:** en una impresora térmica.

**Archivos:** `backend/`: `V37__formatos_detalle.sql`, `impresion/`, `caja/TicketService.java` y `TicketVentaDto.java`
con sus pruebas. `app-cliente/`: `core/ticket.ts`, `core/documentos.ts`, `core/en-letras.ts`,
`pages/configuracion/impresion/` (con `opciones.ts` e `impresion-detalle.css`), `impresion.api.ts`, `caja.api.ts`,
`pages/shell/impresora-equipo.ts`.

**Soporte a clientes desde la consola, dirección de cada restaurante y login sin "Restaurante" (26 dic 2026)**

Pedido del dueño. **Decidió:** entrar con un botón en la consola (no escribiendo una contraseña en la página del
cliente), con permisos de administrador, y que el registro de entradas se vea solo en la consola.

- **Consola > Restaurantes:** bajo cada nombre está su dirección (clic: se abre aparte) y su RUC; el buscador encuentra
  por nombre, razón social, RUC o dirección; "Nuevo restaurante" tiene RUC opcional (se guarda en sus Datos del
  negocio). En los que ya existen, el RUC aparece cuando lo llenan en Datos del negocio (o lo llena soporte).
- **Entrar como soporte:** abre el sistema del cliente en otra pestaña, ya dentro como "Soporte YUZU" (administrador),
  con un aviso arriba y "Salir del soporte". Dura 60 minutos (`yuzu.soporte.minutos`). "Historial de soporte" muestra
  las últimas 50 entradas (restaurante, fecha y quién).
- **Cómo es seguro:** la consola pide un código de un solo uso que dura 2 minutos (en la base solo su huella) y la
  página del cliente lo cambia por la sesión; no hay ninguna contraseña compartida. La sesión deja de servir si el
  SUPERADMIN cambia su contraseña o se desactiva.
- **La cuenta de soporte** (una escondida por restaurante, usuario `soporte@yuzu`): no entra con contraseña, no recupera
  contraseña, no sale en Usuarios ni en Administradores, no cuenta para el límite del plan y no puede poner correo ni
  2FA. Lo que hace queda a nombre de "Soporte YUZU" (pedidos, caja, informes).
- **Login del restaurante:** se quitó el campo "Restaurante" (y en "Olvidé mi contraseña"). Lo dice la dirección
  (`demo.localhost:4200`, `frankie.yuzusato.com`). Sin subdominio (`localhost:4200`, `yuzusato.com`, `www`) no se puede
  iniciar sesión: se explica que hay que entrar por la dirección del restaurante.
- De paso: "Ver mi plan" en modo oscuro ahora sí sale amarillo.

**Límites:** un restaurante suspendido sigue mostrando solo "Mi plan", también para soporte.

**Verificado de verdad:** `mvn clean test` (348 pruebas, con 7 nuevas del soporte), `ng build` de los 2 frontends y un
recorrido en navegador (Playwright): consola, búsqueda, enlace, entrar como soporte, historial, salir, login con y sin
subdominio, y celular. **No probado:** en la PC del dueño ni en internet (subdominios reales con HTTPS).

**Archivos:** `backend/`: `V36__soporte.sql`, paquete `soporte/` y su prueba, `auth/` (sesión de soporte), `config/`,
`plataforma/`, `usuario/`, `suscripcion/`. `app-cliente/`: `pages/soporte/`, `shell`, `login`, `recuperar`,
`configuracion.ts`, `auth.service.ts`, `app.routes.ts`. `app-plataforma/`: `restaurantes` (con `soporte-historial.ts`),
`plataforma.api.ts`, `config.ts`, `environments/`.

**Modo oscuro en el restaurante y en la consola (26 dic 2026)**

Pedido del dueño, con una maqueta HTML de Mesas en oscuro y una captura de la consola.

- **Interruptor:** en `app-cliente`, abajo en el menú lateral ("Modo oscuro: activado / apagado"); en `app-plataforma`,
  arriba junto a "Mi cuenta". Se recuerda en cada equipo (`localStorage` `yuzu.tema`), se pone antes de dibujar para que
  no parpadee y arranca en claro. Al imprimir se usa siempre el claro.
- **Cómo está hecho:** en los `.css` cada color quedó como `var(--noche-ROL, colorClaro)`. En claro se usa el color de
  ahí mismo (se sigue editando a mano como antes); en oscuro manda la paleta de `src/tema-oscuro.css` de cada app (la del
  diseño: fondo `#0E1311`, tarjetas `#161D1A`, menú `#0A2618`, atención `#1F1733`/`#A855F7`, cobrar `#0D261D`/`#10B981`).
  La letra que va sobre amarillo queda oscura (`--texto-fijo`).
- **Color nuevo:** escribirlo también con su `var(--noche-…, claro)`; si no, en oscuro se queda claro.
- Se subió el tope de tamaño de estilos de `app-cliente` en `angular.json` (de 8 a 16 kB): `pedido.css` lo pasaba.

**Decidido al construir (cambiable):** no sigue solo el modo del Windows o del celular; se cambia con el botón. La carta
pública del comensal se ve clara (solo cambia en un equipo donde alguien encendió el modo).

**Verificado de verdad:** `ng build` de los 2 frontends, `mvn clean compile` (el backend no cambió); quitando los
`var(--noche-…)` los estilos quedan idénticos a los de antes (modo claro sin cambios); y en un navegador (Playwright) un
revisor de contraste en todas las pantallas y en las ventanas principales de las dos aplicaciones, más capturas. **No
probado:** en la PC ni en celulares del dueño.

**Compras más sencilla: tabla de deudas y "Registrar compra" en dos columnas (25 dic 2026)**

Pedido del dueño, con dos maquetas HTML.

- **Lista** (`/compras`): pestañas "Compras y deudas" y "Proveedores", 4 cifras (Por pagar, Vencido, Vence en 7 días,
  Comprado) y una tabla con buscador, estado y periodo. Columnas: fecha, proveedor, comprobante, vencimiento (o el día
  que se pagó), total, estado y **"Registrar pago"** (abre directo el formulario de pago). Guía para empezar cuando no
  hay nada. En el celular cada compra es una tarjeta.
- **Proveedores:** tarjetas con RUC y **rubro** (campo nuevo), "Debe S/ X" o "Al día", Ver compras, Registrar compra y
  Cambiar.
- **Registrar compra** (`/compras/nueva`, antes era una ventana): a la izquierda contado/crédito, documento (se agregó
  **Nota de venta**), serie y número, fecha, vencimiento o con qué se pagó, proveedor y nota; a la derecha se agregan los
  insumos uno por uno (cantidad y precio por unidad, o el importe), **descuento**, **IGV** (incluido, sumar 18 % o
  exonerada), "Actualizar precio de compra" y "Registrar como egreso en caja abierta".
- **Al stock entra lo que de verdad costó:** el total (con descuento e IGV) repartido entre los insumos según su importe;
  la compra guarda el importe de cada línea como en el comprobante. Sin "Actualizar precio", esos precios no se usan como
  "última vez" ni en el informe de margen.

**Decidido al construir (cambiable):** el IGV son tres opciones (la maqueta tenía dos casillas que podían marcarse a la
vez); se agregó el campo "Importe" para cuando solo se sabe cuánto costó todo; se conservan "Guía de remisión", "Sin
comprobante", las compras anuladas y el filtro "Todo lo que debo"; el interruptor "Ver estado sin datos" de la maqueta no
se copió. Las compras de antes quedan sin dato de IGV.

**Archivos:** backend `V35__compra_igv_rubro.sql`, `compra/*` (`ReglasCompras`, `ComprasService`,
`ProveedoresService`, entidades y DTOs), `informes/InformesRepositorio`; pruebas `ComprasTest` (nueva) y
`ReglasComprasTest`. app-cliente `pages/compras/` (nuevos `compra-nueva.*`, `compras-panel.css`, `compras-tabla.css`;
quitados `compra-form.*` y `compras.css`), `core/compras.api.ts`, `core/compras.ts`, `app.routes.ts`.

**Verificado de verdad:** `mvn clean test` (341 pruebas en verde), `ng build` de los 2 frontends sin errores y, en un
navegador (Playwright, computadora y celular de 390 px): la guía sin datos, la tabla y sus filtros, pagar desde la
tabla, proveedores, registrar a crédito con descuento e IGV sumado, al contado en efectivo desde la caja (quedó el egreso)
y que un mozo no puede entrar. **No probado:** en la PC del dueño.

**Informes por categorías, con 12 informes (25 dic 2026)**

Pedido del dueño, con una maqueta HTML: que Informes no sea una sola página larga, sino un panel ordenado.

- **Panel** (`/informes`): buscador, "Exportar CSV" (resumen de ventas), píldoras de sucursal y periodo, 6 cifras
  (total, cuentas, ticket promedio, descuentos, propinas, anuladas), índice por categoría y 12 tarjetas.
- **Cada informe** tiene su página (`/informes/{id}`) con el mismo filtro de periodo, cifras, tablas, buscador en la
  tabla y su CSV (sale de lo mismo que se ve). En el celular cada fila es una tarjeta.
- **Ventas:** ventas por día, formas de pago, propinas (por mozo, forma de pago y una por una), descuentos y cortesías
  (motivo y quién lo dio), cuentas anuladas (quién y motivo).
- **Productos:** productos vendidos, margen y rentabilidad (estimado con la receta actual y el precio de la última
  entrada de cada insumo; dice "Sin receta" o "Sin precio de compra"), por canal (salón, para llevar, delivery).
- **Insumos:** consumidos (el de antes) y kardex (hasta 2000 movimientos por sucursal).
- **Caja y equipo:** cierres de caja (sobrantes y faltantes) y ventas por mozo (quien abrió la cuenta).
- "Todas las sucursales" funciona en los 12 (solo el dueño). Todo sigue siendo solo del administrador.

**Decidido al construir (cambiable):** la maqueta decía "Salón, para llevar y reservas": una reserva no es un canal de
venta, así que van salón, para llevar y delivery. Se conserva el periodo "Mes pasado". Al anular una cuenta **sin
cobrar** no se pide motivo (no cambió la pantalla del mozo); desde ahora se guarda quién la anuló.

**Archivos:** backend `V34__anulado_por.sql`, `informes/{InformesDetalleService,CalculosDetalle,DetalleDtos,
FilasDetalle}.java` (nuevos), `InformesController`, `InformesRepositorio`, `InformesService`, `Pedido`,
`PedidosService`; pruebas `CalculosDetalleTest`, `InformesDetalleTest` (nuevas) y `SucursalesTest`. app-cliente
`pages/informes/*` (se quitaron los 3 CSS de la pantalla anterior), `core/informes.api.ts`, `app.routes.ts`.

**Verificado de verdad:** `mvn clean test` (337 pruebas en verde; las nuevas revisan cada informe contra MySQL real,
que otro restaurante no vea nada, que el cajero reciba 403 y "todas las sucursales"), `ng build` de los 2 frontends sin
errores (quedan advertencias de tamaño de CSS) y, en un navegador (Playwright, computadora y celular de 390 px), los 12
informes con ventas de todo tipo, el buscador, el CSV de cada uno y que un mozo no puede entrar. **No probado:** en la
PC del dueño, "todas las sucursales" en el navegador, ni con muchos meses de datos.

**Yuzito animado en los puntos de venta y Configuración por grupos (25 dic 2026)**

Pedido del dueño, con dos referencias: una maqueta HTML con el personaje por estado de la mesa y la lluvia de billetes,
y una captura de Configuración en tres columnas. Pidió las animaciones también en para llevar y delivery. Solo cambió
`app-cliente` (ni backend ni consola).

- **El personaje** (`core/yuzito.*`): aburrido (libre), jugando (en atención o en preparación), con su ticket (por
  cobrar o listo) y, además de la maqueta, **en moto** (delivery en camino) y **contento** (entregado). Solo se mueven
  `transform` y `opacity`, y se apagan si el equipo pide "menos movimiento".
- **Mapa de mesas** (`salon-tarjetas.css`): nombre, etiqueta del estado, personaje, y abajo el total con mozo y tiempo.
  Se mantienen llamadas, platos listos, sin enviar, reservas y mesas unidas. El resumen ahora **filtra** ("Todas",
  libres, en atención, por cobrar, reservadas). Las mesas por cobrar tienen un botón **"Cobrar"** (solo ADMIN y CAJERO,
  sin nada pendiente de enviar) que abre el cobro (`/mesas/{id}?cobrar=1`). En el celular salen 2 mesas por fila.
- **Para llevar y delivery:** un personaje en cada tarjeta según la columna, y uno dormido en las columnas vacías.
- **Lluvia de billetes** (`core/lluvia-billetes.ts`): al cobrar, sobre la mesa o el pedido, con un aviso "¡Cobro en
  Mesa 2!". La pantalla del pedido pasa el dato en el estado de la navegación; al recargar no se repite. En un cobro por
  separado salen desde la cuenta. Una cortesía (total 0) no la lanza.
- **Configuración** (`configuracion.{ts,html,css}`): tres grupos ("Carta y salón", "Operación e impresión", "Equipo y
  cuenta") en 3, 2 o 1 columnas, con buscador y un dato de cada ajuste (productos activos, salones y mesas, puntos,
  ancho del ticket y logo, áreas, RUC, usuarios, 2FA y días del plan). Cada rol ve lo mismo que antes; los datos usan
  los endpoints que ya existían.

**Decidido al construir (cambiable):** la etiqueta dice "Por cobrar" (la maqueta decía "Precuenta"), se conserva "Unida",
"Reservada" y "Tomando pedido", y en Datos del negocio dice "Con RUC" / "Sin RUC" (la captura decía "RUC activo", pero
YUZU no consulta a SUNAT si está activo). No se copió el botón de demostración "Probar cobro" ni el menú lateral de la
maqueta.

**Verificado de verdad:** `mvn clean compile`, `ng build` de `app-cliente` sin errores (las 8 advertencias de tamaño de
CSS de antes) y, en un navegador (Playwright, computadora y celular de 390 y 360 px): cada estado del mapa, los filtros,
cobrar desde la tarjeta, los billetes al cobrar una mesa, un para llevar y una parte, que no se repiten al recargar, el
modo "menos movimiento", el tablero, y Configuración (grupos, búsqueda y lo que ve un mozo). **No probado:** en la PC ni
en celulares del dueño, ni cuánto pesan las animaciones en un equipo lento.

**Cuenta ordenada y comanda automática sí/no (25 dic 2026)**

Pedido del dueño después de probar la precuenta en su PC, con un diseño de referencia: que la pantalla de la mesa no
amontone botones y que se pueda elegir si la comanda se imprime sola.

- **Pantalla de la mesa:** "Anular cuenta" pequeño arriba a la derecha; "% Descuento cuenta" junto al total; con la
  comanda enviada, "Precuenta" y "Comandas" en una fila, "Servir listo (N)" solo si hay platos listos, y **un solo botón
  principal abajo**: "Enviar a cocina" mientras haya algo sin enviar ("Enviar nuevos a cocina" si ya se había enviado) y
  "Cobrar" cuando no queda nada pendiente. "Precuenta" se apaga mientras haya productos nuevos. "Cobrar por separado"
  queda como enlace. El diseño traía además un botón gris "Sin nuevos": no se puso, porque su texto pedía que el botón
  principal cambie.
- **Mapa:** una cuenta sin nada enviado se ve **"Tomando pedido"** (crema con línea ciruela punteada); pasa a ciruela
  sólida recién al enviar la comanda.
- **Configuración > Comandas, precuenta y ticket > Comanda:** interruptor **"Imprimir comanda automáticamente al enviar
  a cocina"** (encendido por defecto). Apagado, ni las comandas ni los avisos de anulación salen solos (tampoco al
  volver a encenderlo); se pueden reimprimir a mano. La ventana "Impresora de este equipo" avisa si está apagado. La
  precuenta no depende de esto.
- Backend: `V33__comanda_automatica.sql` (`formatos_impresion.automatica`), `Formato.automatica` y
  `PedidoResumenDto.conComanda`.

**Verificado de verdad:** `mvn clean test` (332 pruebas en verde; `PrecuentaComandaTest` ahora revisa también
`conComanda` y la impresión automática apagada y vuelta a encender), `ng build` de los 2 frontends sin errores, y en un
navegador (Playwright, 1536 × 698 y celular de 390 px) cada estado de la cuenta, el mapa y el interruptor. **No
probado:** en la PC del dueño ni en una impresora térmica.

Archivos — `backend/`: nueva migración `V33`; `impresion/` (formato e impresiones), `pedido/PedidoResumenDto`,
`pedido/PedidosService` y la prueba. `app-cliente/`: nuevos `pages/salon/pedido-acciones.css`, `salon-sin-comanda.css`,
`pages/configuracion/impresion/impresion-interruptor.css`; modificados `pages/salon/pedido.html` y `pedido.ts`,
`salon.html` y `salon.ts`, la página de formatos, la ventana de impresora, `core/impresion.api.ts`,
`core/pedidos.api.ts` y `core/ticket.ts`. `app-plataforma/`: sin cambios.

**Precuenta, comandas por área y formatos de impresión (25 dic 2026)**

Pedido del dueño (con un ejemplo de otro sistema): la mesa con 3 fases (libre, comanda enviada y precuenta entregada),
poder **imprimir la precuenta** (solo después de enviar una comanda), **reimprimir comanda y precuenta**, y
**configurar la comanda, la precuenta y el comprobante**. Decisiones del dueño: la comanda sale sola **en la PC de
cocina**; **áreas** separadas (Cocina, Bar…) desde ya; colores propios (libre crema/piedra `#F7F7F5` `#D6D6D0`
`#4A4A45`, en atención ciruela `#F5F3FF` `#7E22CE`, por cobrar jade `#ECFDF5` `#047857`); y en los formatos poder
mostrar u ocultar datos, elegir tamaño de letra, número de copias y logo.

- **Mapa de mesas:** "Libre", "En atención" y "Por cobrar", cada una con su color; la mesa unida toma el de su cuenta y
  la reservada sigue en azul. El resumen de arriba cuenta las tres.
- **Precuenta** (pantalla de la mesa; mozo, cajero y administrador): aparece cuando ya se envió algo y no queda nada sin
  enviar. Deja la mesa "Por cobrar" y entra a la cola de la impresora de caja; la segunda sale marcada "COPIA". **Si la
  cuenta cambia** (agregar, quitar, anular, descuento, juntar, cobrar una parte), la precuenta deja de valer y la mesa
  vuelve a "En atención".
- **Comandas:** cada envío crea una comanda por área, con número del día (hora de Lima). Anular un plato ya enviado saca
  un papel "ANULADO · NO PREPARAR". Se reimprimen desde la mesa ("Comandas (reimprimir)": en la impresora del área o en
  este equipo) y desde Cocina ("Imprimir comanda").
- **Impresora de este equipo** (botón del menú, todos los roles): se marca qué sale solo ahí (comandas de cada área,
  precuentas). Se guarda en el equipo; el servidor entrega cada hoja **a un solo equipo**, solo lo creado desde que se
  activó (hora del servidor) y en las últimas 3 horas. La ventana explica cómo hacer que Chrome imprima sin preguntar
  en Windows (`--kiosk-printing`).
- **Áreas** (Configuración > Áreas de preparación): la Cocina está siempre; hasta 6 más. Cada categoría elige "¿Dónde se
  prepara?" (un área o "No se prepara"). No se puede apagar un área con categorías. La pantalla Cocina filtra por área y
  lo recuerda en cada equipo. "Copiar la carta" crea en la sucursal las áreas que falten.
- **Formatos** (Configuración > Comandas, precuenta y ticket): ancho 58/80, letra normal/grande/muy grande, 1 a 3
  copias, título, mensaje, qué datos se muestran, logo, vista previa e "Imprimir prueba". El ancho y el mensaje del
  ticket salieron de "Datos del negocio" (se guardan en el mismo lugar de antes). El aviso "no es comprobante de pago" no
  se puede quitar.
- Para llevar y delivery: sus comandas salen igual (con el nombre del cliente); no tienen botón de precuenta (ya tienen
  la nota de entrega).
- Backend: `V32__precuenta_comanda_formatos.sql` (`areas_preparacion`, `categorias.area_id`, `pedido_items.area_id`,
  precuenta en `pedidos`, `impresiones`, `contador_comandas`, `formatos_impresion`, `logos_negocio`). Paquete nuevo
  `impresion`. Endpoints: `POST /api/pedidos/{id}/precuenta`; `/api/impresiones` (`/pendientes`, `/ahora`, `/{id}`,
  `/{id}/tomar`, `/{id}/reimprimir`); `/api/areas` (cambiar: ADMIN); `/api/formatos` y `/api/formatos/logo` (cambiar:
  ADMIN). `PedidoDto.precuenta`, `PedidoResumenDto.precuentaEn`, `CategoriaDto.areaId`, el ticket trae `formato` y
  `logo`, Cocina trae `areas`. Tema en vivo nuevo `IMPRESION`. `PUT /api/negocio` ya no exige ancho ni mensaje.

**Verificado de verdad:** `mvn clean test` (**332 pruebas en verde**, 7 nuevas: `ReglasImpresionTest` (5) y
**`PrecuentaComandaTest`** (2) contra un MySQL 8 real con Testcontainers: comandas por área, precuenta solo tras enviar,
cada hoja la toma un solo equipo, se invalida al cambiar la cuenta, juntar mueve las comandas, copiar la carta crea las
áreas, formatos y logo por restaurante, y otro restaurante no ve nada), `ng build` de los 2 frontends sin errores.
**Probado en un navegador** (Playwright) con backend y base temporales (ya borrados) y tres "equipos" a la vez (PC de
cocina, PC de caja y el celular del mozo), **capturando lo que se mandaba a imprimir**: las comandas de Cocina y Bar
salieron en la PC de cocina en 0.6 s, la precuenta pedida desde el celular salió en la de caja, la mesa pasó de ciruela a
jade, la reimpresión y el aviso de anulación salieron solos, el ticket salió con 2 copias, título y logo, y en celular
(390 px) las pantallas nuevas se ven sin scroll de lado. **No probado:** en una impresora térmica real, la impresión sin
preguntar de Chrome en Windows, ni en tu PC.

Archivos — `backend/`: nuevos `V32__precuenta_comanda_formatos.sql`, paquete `impresion/`, `pedido/PrecuentaDto.java`,
`pedido/PrecuentaEstadoDto.java`, pruebas `impresion/`; modificados en `pedido/`, `cocina/`, `caja/`, `catalogo/`,
`negocio/NegocioService`, `carta/ProcesadorFotos`, `config/SecurityConfig`, `envivo/ReglasEnVivo` y su prueba.
`app-cliente/`: nuevos `core/impresion.api.ts`, `core/documentos.ts`, `core/estacion-impresion.service.ts`,
`pages/shell/impresora-equipo.*`, `pages/salon/impresiones-cuenta.*`, `pages/configuracion/impresion/`,
`pages/configuracion/areas/` y CSS aparte (`salon-fases`, `pedido-impresion`, `cocina-areas`, `productos-areas`,
`negocio-enlace`); modificados `core/ticket.ts` y las pantallas de mesas, cuenta, cocina, menú, productos y datos del
negocio. Ningún `.css` existente se tocó. `app-plataforma/`: sin cambios.

**Recuperar la contraseña por correo (18 dic 2026)**

Pedido del dueño: si el administrador de un restaurante olvida su contraseña, hoy no tenía cómo volver a entrar.
Decisiones del dueño: **por correo, con un código** (le llega un código a su correo, por ejemplo su Gmail, y recién con
ese código elige su contraseña nueva); **el correo de cada cuenta se confirma con un código** antes de guardarlo (así
nadie recupera una cuenta con un correo mal escrito o ajeno); y **al cambiar una contraseña se cierran las otras
sesiones** de esa persona.

- **Login > "¿Olvidaste tu contraseña?"** (pantalla nueva `/recuperar`, sin sesión): escribe su usuario (el
  restaurante sale de la dirección, como en el login) → "Enviarme un código" → **siempre la misma respuesta**, exista o
  no el usuario ("Si ese usuario existe y tiene un correo confirmado, le mandamos un código…"), para que nadie averigüe
  qué usuarios hay → escribe el código (con o sin espacios), la contraseña nueva y la repite ("Mostrar las
  contraseñas") → vuelve al login con "Listo: ya puedes entrar con tu contraseña nueva." y el usuario ya escrito. Si
  tiene el 2FA, el login se lo sigue pidiendo (recuperar la contraseña no se salta el 2FA). "¿No te llegó? Pedir otro
  código" y "Es otro usuario". Sin correo confirmado: pedírselo a otro administrador (Configuración > Usuarios) o al
  soporte.
- **Los códigos**: 6 números, **vencen a los 15 minutos**, sirven **una sola vez**, aguantan **5 intentos** y se mandan
  **como mucho 3 por hora** (por persona y para lo mismo); uno nuevo anula el anterior. En la base solo se guarda su
  huella (HMAC-SHA256 con el secreto del JWT), nunca el código. Recuperar la contraseña también **desbloquea** a quien
  se equivocó 5 veces en el login. Al cambiarla le llega un correo **"Tu contraseña de YUZU cambió"** (con la hora de
  Lima y "Si no fuiste tú, avisa…").
- **Configuración > Seguridad > "Correo para recuperar tu contraseña"** (administradores): "Todavía no tienes un
  correo" / "kenji@… · sin confirmar" / "✓ kenji@gmail.com · confirmado", con "Agregar mi correo", "Confirmar este
  correo", "Usar otro correo" o "Cambiar mi correo". La ventana pide el correo → manda el código → se escribe → recién ahí
  se guarda ("✓ Tu correo quedó confirmado"). Si hay un código pendiente, la tarjeta lo dice y deja escribirlo. Si el
  servidor no tiene correo configurado, lo avisa y los botones quedan apagados. **Los correos que ya estaban guardados
  quedan sin confirmar**: cada administrador lo confirma una vez.
- **Configuración > Usuarios**: junto al correo de un administrador sin confirmar, "Correo sin confirmar"; si el
  administrador le cambia el correo a alguien, queda sin confirmar. **Cambiarle la contraseña a alguien cierra sus
  sesiones abiertas** (y le avisa por correo si lo tiene confirmado). Si el administrador **se cambia la suya ahí**, su
  pestaña recibe una cookie nueva y sigue dentro; sus otras sesiones se cierran.
- **Las sesiones cerradas** vuelven al login con **"Tu contraseña cambió. Vuelve a entrar con la nueva."** (el login de
  app-cliente ahora muestra el motivo cuando el servidor cierra una sesión y lo dice, igual que la consola).
- **Consola > Restaurantes > Administradores**: junto al correo, "· confirmado" o "· sin confirmar (no puede recuperar
  su contraseña solo)", y "Sin correo…" si no tiene.
- **Para producción:** el correo saliente se configura en el `.env` (`SPRING_MAIL_*` y `YUZU_CORREO_REMITENTE`; el
  `.env.example` explica cómo con una cuenta de Gmail y una "contraseña de aplicación"). Un `SPRING_MAIL_HOST` vacío
  cuenta como "sin configurar".
- Backend: `V31__recuperar_clave.sql` (en `usuarios`: `email_confirmado_en`, `clave_version`, `clave_cambiada_en`; tabla
  `codigos_correo`). Nuevos en `auth`: `ReglasCodigosCorreo` (lógica pura: generar, normalizar y comparar códigos,
  vigencia, límites, el correo y la contraseña nueva (8 a 64, sin espacios pegados ni el usuario), y los textos de los 3
  correos), `CodigoCorreo` y su repositorio, `CodigosCorreoService`, `CorreoSaliente`, `RecuperarClaveController`
  (`POST /api/auth/recuperar/pedir` y `/cambiar`, públicos), `MiCorreoController` (`GET /api/usuarios/mi-correo`,
  `POST …/codigo` y `…/confirmar`, solo ADMIN por la regla de `/api/usuarios/**`), `MiCorreoDto`,
  `RecuperarClaveRequests` y `SesionUsuarioInterceptor` (el token de los restaurantes ahora lleva la versión de la
  contraseña, `cv`; si no coincide, 401; los tokens de antes de V31 cuentan como versión 0, así que **nadie tiene que
  volver a entrar al actualizar**). `CookieBearerTokenResolver` ignora la cookie en `/api/auth/recuperar/` (una cookie
  vencida no debe impedir recuperar la contraseña). `UsuarioDto` y `AdministradorRestauranteDto` traen
  `emailConfirmado`.

**Verificado de verdad:** `mvn clean test` (**325 pruebas en verde**, 13 nuevas: `ReglasCodigosCorreoTest` (7),
`CorreoSalienteTest` (2) y **`RecuperarClaveTest`** (4) contra un MySQL 8 real con Testcontainers, cookies de verdad y un
correo simulado del que se leen los códigos: confirmar un correo (el equivocado no, el bueno con espacios sí); sin
correo confirmado no se manda nada; el usuario que no existe, el de otro restaurante y el que no tiene correo reciben
la misma respuesta; el 4.º código en una hora no se manda; 5 intentos agotan el código; código equivocado o contraseña
corta no cambian nada; con el bueno cambia, la anterior ya no entra, llega el aviso y **las sesiones de la PC y del
celular dan 401 con el aviso**; el código no sirve dos veces; recuperar desbloquea; un token sin `cv` sirve hasta el
cambio; cambiarle la contraseña al mozo cierra sus sesiones y no la del administrador; el administrador que se cambia la
suya sigue con su cookie nueva y su otra pestaña se cierra; cambiar el correo lo deja sin confirmar; el mozo recibe 403
en Seguridad; una cookie vencida no impide pedir el código; la migración V31 corrió ahí). **Las 312 pruebas de antes
siguieron en verde con el control nuevo de sesiones.** `ng build` de los 2 frontends sin errores (app-cliente con las
mismas 8 advertencias de tamaño de CSS de siempre). **Probado en un navegador** (Playwright) con backend (jar real,
perfil local, V31), base temporal y **Mailpit** (un servidor de correo de prueba; de ahí se leyeron los códigos como en
una bandeja), todo ya borrado: con la misma cuenta abierta en una PC y un celular, en Seguridad avisó el correo mal
escrito, mandó el código a `kenji.dueno@gmail.com` (en minúsculas), el equivocado no confirmó y el bueno sí; en otro
equipo "¿Olvidaste tu contraseña?" llevó a la pantalla con el usuario escrito, llegó el código, avisó la repetida
distinta, cambió la contraseña y volvió al login con el aviso; la anterior no entró y la nueva sí; llegó "Tu contraseña
de YUZU cambió"; la PC y el celular volvieron al login con "Tu contraseña cambió…"; en el celular (390 px) el login,
"Recuperar tu contraseña" y la ventana del correo se ven sin scroll de lado. Se arregló de paso la casilla "Mostrar las
contraseñas", que salía enorme por el estilo de los campos del login. **No probado:** con un correo de verdad (Gmail u
otro) ni en tu PC.

Archivos — `backend/`: nueva migración `V31__recuperar_clave.sql`; nuevos `auth/ReglasCodigosCorreo.java`,
`auth/CodigoCorreo.java`, `auth/CodigoCorreoRepository.java`, `auth/CodigosCorreoService.java`, `auth/CorreoSaliente.java`,
`auth/RecuperarClaveController.java`, `auth/MiCorreoController.java`, `auth/MiCorreoDto.java`,
`auth/RecuperarClaveRequests.java`, `auth/SesionUsuarioInterceptor.java` y las pruebas `ReglasCodigosCorreoTest`,
`CorreoSalienteTest` y `RecuperarClaveTest`; modificados `usuario/Usuario.java`, `usuario/UsuarioDto.java`,
`usuario/UsuarioService.java`, `usuario/UsuarioController.java`, `auth/EmisorSesion.java`, `config/SecurityConfig.java`,
`config/CookieBearerTokenResolver.java`, `config/WebConfig.java`, `plataforma/AdministradorRestauranteDto.java` y
`plataforma/AdministradoresRestauranteService.java`. `app-cliente/`: nuevos `core/correo-cuenta.api.ts`,
`core/recuperar-clave.ts`, `pages/recuperar/recuperar.ts/.html/.css`, `pages/login/login-recuperar.css`,
`pages/configuracion/seguridad/correo-recuperacion.ts/.html/.css` y `pages/configuracion/usuarios/usuarios-correo.css`;
modificados `app.routes.ts`, `core/auth.service.ts`, `core/auth.interceptor.ts`, `pages/login/login.ts` y `login.html`,
`pages/configuracion/seguridad/seguridad.ts` y `seguridad.html`, `pages/configuracion/usuarios/usuarios.ts`,
`usuarios.html` y `usuarios.api.ts`. `app-plataforma/`: nuevo `pages/restaurantes/administradores-correo.css`;
modificados `core/plataforma.api.ts`, `pages/restaurantes/administradores.ts` y `administradores.html`. Ningún `.css`
existente se tocó. Raíz del repo: `.env.example` (cómo configurar el correo saliente, por ejemplo con Gmail).

**Respaldos de la base (18 dic 2026)**

Parte del plan del despliegue acordado (backups diarios del Droplet + un `mysqldump` diario fuera del servidor y
comprobar que se puede restaurar). Decisiones del dueño: **los respaldos van cifrados** (con una frase suya) y el aviso
si un día no se hace es **Healthchecks.io** (servicio gratuito que manda un correo si no recibe el "estoy vivo" del día;
también detecta el servidor apagado). Guía para el dueño, paso a paso: **`docs/respaldos.md`**.

- **`scripts/respaldo.sh`** (todos los días a las 3:00 a. m. de Lima): `mysqldump` dentro del contenedor de MySQL
  (`--single-transaction`, sin parar el sistema; con `--hex-blob` por las fotos) → `gzip` → `gpg` simétrico AES-256 con
  `YUZU_RESPALDO_FRASE` (la frase pasa por un descriptor de archivo: no se ve en la lista de procesos), sin que la copia
  sin cifrar toque nunca el disco. Comprueba que se abre y que termina en "-- Dump completed" antes de guardarla.
  Guarda `respaldos/yuzu-AAAA-MM-DD_HHMM.sql.gz.gpg` (7 días) y la sube a Spaces (`<bucket>/yuzu/`, 30 días) con
  **rclone en un contenedor** (`rclone/rclone:1`: no hay que instalar nada en el servidor), comprueba que allá quedó
  del mismo tamaño y recién ahí borra los viejos (nunca se queda sin ninguno). Un solo respaldo a la vez (`flock`).
  Avisa a Healthchecks.io al empezar, al terminar y si falla (con el motivo). Si Spaces no responde, se rinde en
  menos de 30 s y el respaldo del día queda en el servidor.
- **`scripts/probar-restauracion.sh`** (el día 1 de cada mes, y a mano cuando se quiera; `--lista` muestra los que hay
  en Spaces): baja el más reciente (o el que se diga), lo carga en un MySQL temporal **sin puertos ni conexión con
  nada** y muestra una tabla respaldo vs producción (versión de migraciones, tablas, restaurantes, usuarios, ventas
  pagadas, fotos y administradores de la consola). Falla si trae una migración fallida o ningún administrador.
- **`scripts/restaurar-produccion.sh`** (solo para una emergencia): comprueba primero que el respaldo se abre y está
  completo, pide escribir `RESTAURAR`, guarda una copia de cómo estaba la base (`respaldos/antes-de-restaurar-…`, que
  no se borra sola), para el backend, reemplaza la base y lo vuelve a arrancar.
- **`scripts/programar-respaldos.sh`**: instala las 2 tareas en el `crontab` del usuario (08:00 y 09:00 UTC = 3:00 y
  4:00 de Lima; si el servidor no está en UTC, avisa), sin duplicarlas ni tocar otras; `--quitar` las saca.
- Lo común (`scripts/respaldo-comun.sh`) lee el mismo `.env` de Docker Compose. Variables nuevas en `.env.example`:
  `YUZU_RESPALDO_FRASE` (mínimo 20 caracteres; **guardarla también fuera del servidor**: sin ella los respaldos no se
  abren), `YUZU_SPACES_BUCKET`, `YUZU_SPACES_REGION` (`nyc3`), `YUZU_SPACES_KEY`, `YUZU_SPACES_SECRET` y
  `YUZU_HEALTHCHECKS_URL` (opcional). `YUZU_SPACES_ENDPOINT` (no está en el ejemplo) sirve para apuntar a otro servicio
  compatible con S3; se usó para las pruebas. `respaldos/` está en `.gitignore`.

**Verificado de verdad** (con el `docker-compose.yml` real, la imagen del backend con V30 y una base con un restaurante
"Peña Ñuñoa · Cevichería "El Ají"" y una foto de 60 KB; Spaces simulado con `rclone serve s3` y Healthchecks.io con un
servidor que anota los avisos, porque la imagen de MinIO ya no está en Docker Hub y desde aquí no se llega a los
reales): el respaldo salió en 2.5 s y quedó igual en el servidor y en "Spaces"; sin la frase no se lee nada; con la
frase escrita tal cual en el `.env` (con `$`, `#` y espacios) se abre y trae la "ñ" y la foto; la limpieza borró solo
el local de 10 días y el remoto de 47 (dejó el de 29 y un archivo que no era respaldo); la prueba de restauración salió
en 10 s con todo igual a producción y sin dejar nada; frase equivocada, Spaces caído, MySQL apagado y una variable
faltante terminan con su mensaje en español (y los 3 primeros avisan "falla" a Healthchecks.io con el motivo); la
restauración en producción: con otra respuesta no tocó nada, con `RESTAURAR` volvió al respaldo en 11 s (el restaurante
agregado después desapareció; la "ñ" y la huella de la foto quedaron iguales; el backend arrancó y el SUPERADMIN entró),
la copia "antes de restaurar" traía lo borrado, y con un respaldo dañado no tocó nada; las tareas de cron se
instalaron sin duplicarse ni borrar otra, y el respaldo corrió igual con el entorno mínimo de cron y con un usuario
normal (no root) del grupo docker. `shellcheck` sin avisos. **No probado:** contra el Spaces y el Healthchecks.io de
verdad, ni en el Droplet.

Archivos — raíz del repo: nuevos `scripts/respaldo-comun.sh`, `scripts/respaldo.sh`, `scripts/probar-restauracion.sh`,
`scripts/restaurar-produccion.sh`, `scripts/programar-respaldos.sh` y `docs/respaldos.md`; modificados `.env.example`
(las variables de los respaldos) y `.gitignore` (`respaldos/`). `backend/`, `app-cliente/` y `app-plataforma/`: sin
cambios.

**Cambiar la contraseña del SUPERADMIN (18 dic 2026)**

Salió de la prueba de Docker: el SUPERADMIN no podía cambiar su propia contraseña. Decisiones del dueño: **al cambiarla
se cierran sus otras sesiones abiertas de la consola** (la de quien la cambió sigue) y **se pide la contraseña actual**
(equivocarse cuenta como intento fallido, igual que en el login).

- **Consola > Mi cuenta**: tarjeta nueva **"Contraseña"** debajo de la del 2FA ("Es la contraseña con la que entras a la
  consola" o "La cambiaste por última vez el 18/12/2026, 02:13", en hora de Lima) con **"Cambiar contraseña"**. La
  ventana pide la actual, la nueva y repetirla, con "Mostrar las contraseñas", y avisa antes de enviar: de **12 a 64
  caracteres**, sin espacios pegados al inicio o al final, **sin el usuario**, distinta de la actual y las dos iguales
  (sugiere usar una frase, "ceviche con ají los viernes"). Con la actual equivocada: "La contraseña actual no es
  correcta. Te quedan 4 intentos antes de que tu cuenta se bloquee 15 minutos." (y se vacía ese campo); al 5.º, la
  cuenta se bloquea 15 minutos (tampoco entra por el login; la sesión abierta sigue). Al cambiarla: "✓ Cambiaste tu
  contraseña. Se cerraron tus otras sesiones de la consola (otra computadora o tu celular)…".
- **Las otras sesiones**: en la siguiente acción vuelven al login con el aviso **"Tu contraseña de la consola cambió en
  otra sesión. Vuelve a entrar con la nueva."** (el login de la consola ahora muestra el motivo cuando el servidor cierra
  una sesión y lo dice). Las sesiones de otros SUPERADMIN y las de los restaurantes no se tocan.
- **Cómo funciona**: `V30__clave_superadmin.sql` agrega a `administradores_plataforma` `clave_version` (sube en 1 con
  cada cambio) y `clave_cambiada_en`. El token de la consola ahora lleva la versión (`cv`) y
  `plataforma/SesionConsolaInterceptor` la compara en cada petición con un token de la consola (`tipo` PLATAFORMA); si
  no coincide, o el administrador ya no existe, responde 401. Los tokens de antes de V30 no traen `cv` y cuentan como
  versión 0: **nadie tiene que volver a entrar al actualizar**. El cambio responde con la cookie nueva, así que la sesión
  de quien la cambió sigue. Endpoints (regla de `/api/plataforma/**`, SUPERADMIN): `GET /api/plataforma/cuenta`
  (`{usuario, nombre, claveCambiadaEn}`) y `POST /api/plataforma/cuenta/clave` (`{claveActual, claveNueva}`). El log
  dice "El administrador de la consola X cambió su contraseña…" (nunca la contraseña). Lógica pura:
  `plataforma/ReglasClaveSuperadmin.java` (la clave nueva y si la sesión sigue vigente); `ReglasSuperadminInicial` usa
  sus mismos límites (12 y 64).
- **Pruebas que se ajustaron:** `AislamientoEntreRestaurantesTest`, `SucursalesTest`, `MetricasConsolaTest` y
  `PlanesConsolaTest` armaban un token de la consola para el administrador n.° 1 sin crearlo; con el control nuevo eso
  da 401 (bien: una sesión de un administrador que no existe no debe servir). Ahora crean su administrador de verdad.

**Verificado de verdad:** `mvn clean test` (**312 pruebas en verde**, 8 nuevas: `ReglasClaveSuperadminTest` (4) y
**`CambioClaveConsolaTest`** (4) contra un MySQL 8 real con Testcontainers y cookies de verdad: con dos sesiones abiertas
de la misma cuenta y un token sin `cv`, cambiarla desde una deja seguir a esa con su cookie nueva y las otras dan 401 con
el aviso; la sesión de otro SUPERADMIN sigue; la clave anterior ya no entra y la nueva sí (guardada cifrada); clave
corta, igual a la actual, con el usuario o vacía no cambian nada; 5 actuales equivocadas bloquean (403) y ni con la
correcta cambia mientras dure; un ADMIN de restaurante recibe 403; la migración V30 corrió ahí). **Se comprobó que la
prueba detecta el problema**: con el control de sesiones roto a propósito falló (la sesión vieja daba 200) y se restauró
el código. `ng build` de los 2 frontends sin errores (app-cliente con las mismas 8 advertencias de tamaño de CSS).
**Probado en un navegador** (Playwright) con backend (jar real, el SUPERADMIN creado desde las variables del `.env`) y
base temporales (ya borrados), la misma cuenta en una PC y en un celular: los avisos de clave corta, repetida distinta y
con el usuario; la actual equivocada ("Te quedan 4 intentos…", campo vaciado); "Mostrar las contraseñas"; al cambiarla
la PC siguió en Planes y mostró la fecha, y el celular volvió al login con "Tu contraseña de la consola cambió en otra
sesión…", no entró con la anterior y sí con la nueva; en el celular (390 px) el login y la ventana se ven sin scroll de
lado (la ventana se desplaza por dentro hasta "Cancelar") y Esc la cierra. **Ojo, solo de esta prueba:** el nombre
"Dueño de YUZU" se vio como "Due��o" porque aquí Java leyó las variables sin UTF-8 (`LANG` vacío); la imagen de Docker
del servidor trae `LANG=en_US.UTF-8` y en la prueba con Docker el nombre llegó bien. **No probado:** en tu PC.

Archivos — `backend/`: nueva migración `V30__clave_superadmin.sql`; nuevos `plataforma/ReglasClaveSuperadmin.java`,
`plataforma/SesionConsolaInterceptor.java`, `plataforma/CuentaPlataformaController.java`,
`plataforma/CambiarClaveRequest.java`, `plataforma/CuentaPlataformaDto.java` y las pruebas `ReglasClaveSuperadminTest`
y `CambioClaveConsolaTest`; modificados `plataforma/AdministradorPlataforma.java`, `plataforma/PlataformaAuthService.java`
(el token lleva `cv`; `cambiarClave`), `plataforma/ReglasSuperadminInicial.java` (usa los mismos límites),
`plataforma/SuperadminInicial.java` (el consejo del log), `config/WebConfig.java` (el control nuevo) y las pruebas
`AislamientoEntreRestaurantesTest`, `SucursalesTest`, `MetricasConsolaTest` y `PlanesConsolaTest`. `app-plataforma/`:
nuevos `core/cuenta.api.ts`, `core/clave.ts` (las mismas reglas, para avisar antes de enviar) y
`pages/cuenta/cambiar-clave.ts/.html/.css`; modificados `pages/cuenta/cuenta.html` (la tarjeta y el texto de arriba),
`pages/cuenta/cuenta.ts`, `core/auth.service.ts` y `core/auth.interceptor.ts` (el motivo del cierre de sesión) y
`pages/login/login.ts` (lo muestra). Ningún `.css` existente se tocó. `app-cliente/`: sin cambios (no tiene SUPERADMIN).
Raíz del repo: `.env.example` (el consejo de cambiar la contraseña después del primer ingreso).

**Menú "Ventas" (17 dic 2026, pedido del dueño con imágenes de referencia)**

El dueño probó la Mejora 12 en su PC (entró a su sucursal "Frankie Ruíz" y vio "Cambiar de sucursal") y pidió que
**todos los puntos de venta estén en un solo grupo del menú** que al tocarlo muestre los demás. Solo `app-cliente`.

- **Menú lateral:** Mesas, Para llevar y Reservas ya no van sueltos: ahora están dentro de **"Ventas"** (con flecha), que
  se abre y se cierra al tocarlo y muestra **Resumen, Mesas, Para llevar y Reservas**. Cada uno lleva un **contador**
  (mesas ocupadas, pedidos para llevar sin entregar, reservas de hoy por llegar) que se actualiza **en vivo** (en la
  prueba, 0.4 s después de crear un pedido). Estando en un punto de venta, "Ventas" se ve marcado en amarillo y la
  opción elegida, más suave. El grupo **se abre solo** al entrar a cualquiera de esas pantallas (también a una mesa o a
  un pedido) y, fuera de ellas, **se recuerda abierto o cerrado en cada equipo**. Se abre con Enter. Lo ven
  administrador, cajero y mozo (cocina no).
- **Ventas > Resumen** (`/ventas`, página nueva "Puntos de venta"): arriba, **Cuentas abiertas** (en mesas + para llevar
  y delivery), **Por cobrar** (lo que suman las cuentas sin cobrar) y **Reservas de hoy** (personas y cuántas por
  llegar); debajo, una tarjeta por punto de venta con su estado y botón **"Abrir…"**: **Mesas** (salones, "1 / 4
  mesas", lo que hay en cuentas, platos listos para servir), **Para llevar y delivery** (en preparación, listos, en
  camino, entregados hoy) y **Reservas** (de hoy, llegaron, "Próxima: 12:00 pm · Juan (6)"). Se actualiza sola.
- **Ojo en tu pantalla (1536 × 698):** con "Ventas" abierto el menú es un poco más alto que la pantalla y se desplaza
  por dentro para llegar a "Cerrar sesión" (cerrado, entra entero).
- Sin cambios en el backend: usa los mismos datos que las pantallas de mesas (`GET /api/pedidos/abiertos`), para llevar
  (`GET /api/pedidos/llevar`) y reservas (`GET /api/reservas?fecha=`).

**Verificado de verdad:** `mvn clean compile` del backend (sin cambios) y `ng build` de los 2 frontends sin errores
(app-cliente con las mismas 8 advertencias de tamaño de CSS de siempre). **Probado en un navegador** (Playwright) con
backend y base temporales (ya borrados), con una mesa abierta (S/ 60), un para llevar (S/ 35.50) y una reserva: el
grupo empezó cerrado y al tocarlo mostró las 4 opciones con sus contadores (1, 2, 1); el Resumen mostró 3 cuentas
abiertas, S/ 95.50 por cobrar, 1 / 4 mesas, 2 pedidos en preparación y "Próxima: 12:00 pm · Juan (6)"; "Abrir mesas"
llevó al mapa con "Ventas" y "Mesas" marcados; un pedido nuevo subió el contador de Para llevar solo; cerrado en Clientes
se recordó al recargar; entrar a Reservas lo abrió solo; el mozo lo ve y cocina no (y no puede entrar a `/ventas`); en
celular (390 px) el menú y el Resumen se ven sin scroll de lado y el menú se cierra al elegir. **Probado por el dueño
en su PC (18 dic 2026): funciona.**

Archivos — `app-cliente/`: nuevos `core/ventas.ts` (los números de cada punto de venta y el servicio que los mantiene
al día), `pages/ventas/ventas.ts/.html/.css` y `ventas-canales.css`, `pages/shell/shell-ventas.css`; modificados
`pages/shell/shell.html` (el grupo), `pages/shell/shell.ts` y `app.routes.ts` (ruta `/ventas`). Ningún `.css` existente
se tocó. `backend/` y `app-plataforma/`: sin cambios.

**Mejora 12: varias sucursales**

Decisiones del dueño: **cada sucursal paga su propio plan**; el dueño entra con **una sola cuenta a todas** y cambia de
sucursal con un selector (mozos, cajeros y cocina siguen siendo de una sola); **cada sucursal tiene su carta, con un
botón para copiar la de otra**; los **clientes frecuentes y sus puntos se comparten**; y las sucursales **se crean solo
desde la consola**.

- **Qué es una sucursal:** un restaurante más (su subdominio, su plan, su vencimiento, su personal, mesas, caja, carta,
  inventario, proveedores y reservas) que queda **vinculado a la sucursal principal**. Una sucursal de una sucursal queda
  colgando de la principal (no hay niveles).
- **Consola > Restaurantes:** botón **"Agregar sucursal"** en cada restaurante (o "Nuevo restaurante" → "¿Es sucursal de
  otro restaurante?"). Pide nombre, subdominio, plan y días de prueba; el **administrador de la sucursal es opcional** (el
  dueño ya entra con su cuenta; si se escribe, van sus tres datos o ninguno) y **"Copiar la carta de …"** (marcado). Al
  crearla dice: "Se creó la sucursal «Demo Miraflores», de «Restaurante Demo». Paga su propio plan. Ya pueden entrar con
  su misma cuenta: Administrador Demo. Se copió la carta: 3 productos, 1 categoría." En la lista, cada sucursal va
  debajo de su principal ("Sucursal de …" / "Principal · 1 sucursal").
- **Quién entra a todas:** al crear la **primera** sucursal de un restaurante, sus administradores activos reciben el
  permiso **"Puede entrar a todas las sucursales"** (el dueño). Se cambia en **Configuración > Usuarios** (solo un
  administrador; lo cambia solo quien ya entra a todas, y **nadie se lo cambia a sí mismo**). Si se le quita a alguien,
  **su sesión en las otras sucursales deja de servir en ese momento** (se revisa en cada petición).
- **El dueño en app-cliente:** en el menú, debajo del nombre del local, **"Cambiar de sucursal"** abre "Tus sucursales"
  (estado, plan, vencimiento, "Principal", "Estás aquí") con **"Entrar"** (pasa a esa sucursal **sin volver a escribir
  la clave**) o **"En otra pestaña"**. También puede entrar escribiendo su usuario y clave en la dirección de cualquier
  sucursal. **Dos sucursales abiertas en dos pestañas no se mezclan**: cada sucursal tiene su propia cookie de sesión
  (`yuzu_token_<subdominio>`) y cada pantalla le dice al servidor en qué sucursal está (encabezado `X-Yuzu-Sucursal`;
  la conexión en vivo, con `?sucursal=`). **Cerrar sesión en una no cierra la otra.** El mozo o cajero de una sucursal
  no entra a otra ("Usuario o contraseña incorrectos").
- **Informes:** el dueño ve **"Esta sucursal / Todas las sucursales"**. Con "todas" suma ventas, métodos de pago y
  productos (los mismos platos se juntan por nombre) y agrega la tabla **"Por sucursal"** (ventas, total, promedio y qué
  parte del total hizo cada una, con su barra); los insumos se juntan por nombre y unidad. El CSV trae la tabla por
  sucursal. Para quien no entra a todas, "todas" responde 403.
- **Configuración > Productos > "Copiar de otra sucursal"** (solo el dueño): elige de cuál, y si también insumos (con
  **stock 0**: cada sucursal tiene su inventario) y recetas. Copia categorías, productos con precio y foto; **lo que ya
  existe (mismo nombre, sin importar mayúsculas ni tildes) no se toca ni se duplica**, y no pasa de los límites del plan
  de la sucursal (avisa cuántos no entraron y por qué). Una receta se copia solo si la sucursal tiene todos sus insumos.
- **Clientes frecuentes compartidos:** se guardan con la principal, así que un cliente registrado en una sucursal se
  encuentra por su DNI en todas, gana puntos en una y los canjea en otra, y el **programa de puntos es uno solo**. En su
  ficha, cada visita y cada movimiento de puntos dice en qué sucursal fue; "Lo que más pide" junta los platos por nombre.
- **Una vez, al actualizar:** como cambió la cookie de la sesión, **todos tienen que volver a iniciar sesión una vez**
  (la sesión anterior deja de servir sola).
- **Lo que no se hizo (a propósito):** convertir en sucursales dos restaurantes que **ya existían por separado** (habría
  que juntar sus clientes con el mismo DNI; avísame si lo necesitas), separar una sucursal de su grupo, y pasar stock de
  una sucursal a otra.
- Backend: `V29__sucursales.sql` (`restaurantes.sucursal_de`, `usuarios.todas_las_sucursales`; las claves foráneas de
  `pedidos.cliente_id` y `reservas.cliente_id` ya no exigen el mismo restaurante; `cliente_puntos_movimientos.sucursal_id`).
  Nuevos: `restaurante/ReglasSucursales` (lógica pura: principal del grupo, nombre de la cookie, quién puede entrar) y
  `restaurante/Sucursales` (grupo, accesibles, `cuentaClientes`); `auth/EmisorSesion` (el token lleva `subdominio` y,
  cuando el dueño está en otra sucursal, `usuarioRestauranteId`), `auth/SesionService` y `auth/SesionController`:
  `GET /api/auth/sesion` (recuperar la sesión en otra pestaña), `GET /api/auth/sucursales` y
  `POST /api/auth/sucursales/{id}/entrar` (solo ADMIN; bajo `/api/auth` para que funcione aunque la sucursal actual esté
  suspendida); `config/AccesoSucursalInterceptor` (revisa en cada petición que el dueño siga pudiendo entrar);
  `SesionActual.usuarioRestauranteId()` (las 9 búsquedas del usuario de la sesión ahora lo usan);
  `catalogo/CopiaCartaService` + `ReglasCopiaCarta` y `POST /api/productos/copiar-carta`; `informes/CalculosSucursales`
  y `?sucursales=todas` en `/api/informes/ventas` e `/insumos`. La consola: `POST /api/plataforma/restaurantes` acepta
  `sucursalDe` y `copiarCarta` y ahora devuelve `{restaurante, copia, duenos}`; `RestauranteResumenDto` trae
  `sucursalDe`, `sucursalDeNombre` y `sucursales`. `PUT /api/usuarios/{id}` acepta `todasLasSucursales`.

**Verificado de verdad:** `mvn clean test` (**296 pruebas en verde**, 13 nuevas: `ReglasSucursalesTest` (3),
`ReglasCopiaCartaTest` (3), `CalculosSucursalesTest` (4) y **`SucursalesTest`** (3) contra un MySQL 8 real con
Testcontainers **y con cookies de verdad**: la consola crea una sucursal copiando carta, insumos (con stock 0) y receta;
una sucursal de una sucursal queda de la principal; el dueño entra a la sucursal con su cuenta y su cookie es la de esa
sucursal (sin decir la sucursal, no sirve); el mozo de la principal no entra; el gerente de una sucursal no pasa a otra
ni ve "todas" (404/403); el dueño pasa de la principal a otra sin clave y **con las dos cookies a la vez cada pestaña ve
su sucursal**; un restaurante de otro dueño no existe para él; un cliente registrado en la principal se encuentra en la
sucursal, se le cobra ahí (la clave foránea nueva funciona) y gana 3 puntos que se ven desde la principal con "Sucursal
Sur"; otro restaurante no lo ve (404); el informe de todas suma S/ 30 con la parte de cada sucursal; al quitarle el
permiso al gerente su sesión en la sucursal da 401 "Ya no tienes acceso a esta sucursal"; nadie cambia su propio
permiso; copiar la carta otra vez no duplica nada; la migración V29 corrió ahí). `ng build` de los 2 frontends sin
errores. **Probado en un navegador** (Playwright) con backend y base temporales (ya borrados): la consola creó "Demo
Miraflores" desde "Agregar sucursal" (avisó el administrador a medias) y la lista la mostró debajo de su principal; en
demo.localhost el administrador vio "Cambiar de sucursal", eligió Miraflores y quedó en miraflores.localhost **sin
escribir la clave** con la carta ya copiada; con las dos pestañas abiertas, la de demo vio sus mesas y la de Miraflores
las suyas (ninguna); un cliente creado en demo se encontró en Miraflores, se le cobraron S/ 60 ahí y su ficha en demo
dijo "Demo Miraflores"; Informes "Todas las sucursales" mostró S/ 60 con 100 % en Miraflores y "Esta sucursal" S/ 0; el
mozo de demo no entró a Miraflores y no ve el botón; cerrar sesión en Miraflores dejó abierta la de demo; en celular
(390 px) el menú, "Tus sucursales", Informes y la consola se ven sin scroll de lado. **En tu PC:** entraste a tu
sucursal "Frankie Ruíz" (`frankie.localhost`) y usaste "Cambiar de sucursal" (17 dic 2026). **No probado:** en internet
con HTTPS y los subdominios reales (en tu PC funciona igual con `*.localhost`).

Archivos nuevos o modificados — `backend/`: nueva migración `V29__sucursales.sql`; nuevos
`restaurante/ReglasSucursales.java`, `restaurante/Sucursales.java`, `auth/EmisorSesion.java`, `auth/SesionService.java`,
`auth/SesionController.java`, `auth/SucursalDto.java`, `config/AccesoSucursalInterceptor.java`,
`catalogo/CopiaCartaService.java`, `catalogo/ReglasCopiaCarta.java`, `catalogo/CopiaCartaDto.java`,
`catalogo/CopiarCartaRequest.java`, `informes/CalculosSucursales.java`, `informes/VentasSucursalDto.java`,
`plataforma/RestauranteCreadoDto.java` y las pruebas `ReglasSucursalesTest`, `ReglasCopiaCartaTest`,
`CalculosSucursalesTest` y `sucursal/SucursalesTest`; modificados `restaurante/Restaurante.java`,
`restaurante/RestauranteRepository.java`, `usuario/Usuario.java`, `usuario/UsuarioRepository.java`, `usuario/UsuarioDto.java`,
`usuario/UsuarioActualizarRequest.java`, `usuario/UsuarioService.java`, `usuario/DosFactoresService.java`,
`auth/AuthService.java`, `auth/AuthController.java`, `auth/LoginResponse.java`, `auth/SesionDto.java`,
`config/SesionActual.java`, `config/CookieAuth.java`, `config/CookieBearerTokenResolver.java`, `config/WebConfig.java`,
`config/SecurityConfig.java`, `cliente/ClientesService.java`, `cliente/PuntosService.java`, `cliente/ClientesConsultas.java`,
`cliente/MovimientoPuntos.java`, `cliente/VisitaClienteFila.java`, `cliente/ClienteDetalleDto.java`,
`caja/CobroService.java`, `caja/TicketService.java`, `caja/Operador.java`, `pedido/PedidosService.java`,
`reserva/ReservasService.java`, `compra/ComprasService.java`, `carta/LlamadasService.java`, `carta/FotosService.java`,
`inventario/InventarioService.java`, `pago/CulqiSuscripcionService.java`, `catalogo/ProductoController.java`,
`informes/InformesService.java`, `informes/InformesController.java`, `informes/InformeVentasDto.java`,
`informes/InformeInsumosDto.java`, `plataforma/PlataformaService.java`, `plataforma/PlataformaController.java`,
`plataforma/RestauranteCrearRequest.java` y `plataforma/RestauranteResumenDto.java`. `app-cliente/`: nuevos
`pages/shell/elegir-sucursal.ts/.html/.css`, `pages/shell/shell-sucursal.css`,
`pages/configuracion/productos/copiar-carta.ts/.html/.css`, `productos-sucursales.css`,
`pages/informes/informes-sucursales.css`, `pages/configuracion/usuarios/usuarios-sucursales.css`; modificados
`core/auth.service.ts`, `core/auth.interceptor.ts`, `core/auth.guard.ts`, `core/en-vivo.service.ts`, `core/catalogo.api.ts`,
`core/clientes.api.ts`, `core/informes.api.ts`, `pages/shell/shell.ts` y `shell.html`, `pages/informes/informes.ts` y
`informes.html`, `pages/configuracion/productos/productos.ts` y `productos.html`,
`pages/configuracion/usuarios/usuarios.ts`, `usuarios.html` y `usuarios.api.ts`, `pages/clientes/clientes.html`.
`app-plataforma/`: nuevo `pages/restaurantes/restaurantes-sucursales.css`; modificados `core/plataforma.api.ts`,
`pages/restaurantes/restaurantes.ts` y `restaurantes.html`. Ningún `.css` existente se tocó en ninguno de los dos.

**Mejora 11: métricas del negocio YUZU en la consola**

Decisiones del dueño: una **baja cuenta cuando el restaurante se suspende** (por no pagar o desde la consola) y, si
después paga o lo reactivan, cuenta como **recuperado**; los **ingresos se cuentan por fecha de pago** (un pago de 3 meses
suma entero en el mes en que entró), y aparte se muestra el **ingreso mensual recurrente**.

- **Consola: pestaña nueva "Métricas"** (al lado de Restaurantes y Planes). Arriba, el periodo: **últimos 6, 12 o 24
  meses** (al cambiarlo, lo anterior se queda a medio tono mientras carga) y **"Exportar CSV"** (todo en un archivo).
- **5 tarjetas**: **Ingresos de diciembre** (hasta hoy, con "▼ −42.9 % vs noviembre" y cuánto fue noviembre),
  **Ingreso mensual recurrente** (lo que suman al mes los planes de los restaurantes con servicio que ya pagaron alguna
  vez, y cuántos tienen cobro automático), **Restaurantes con servicio** (activos + en gracia; debajo: en gracia, en
  prueba = sin pagos todavía, y suspendidos), **Altas** y **Bajas** del mes (con la tasa de bajas y los recuperados).
- **3 gráficos** (dibujados a mano en SVG, sin librerías): **Ingresos por mes** (columnas; dice el monto del mes más
  alto y el del mes actual), **Altas y bajas por mes** (altas hacia arriba en azul, bajas hacia abajo en rojo) y
  **Restaurantes con servicio al cierre de cada mes** (línea). Al pasar el mouse (o tocar en el celular, o con las
  flechas del teclado) se ve el detalle del mes: "setiembre de 2026 · S/ 1,012.00 ingresos · 6 pagos". Los colores se
  revisaron con un validador de paleta (contraste y daltonismo).
- **"Ver los números de cada mes"**: la tabla con ingresos, pagos, altas, bajas, recuperados, con servicio al cierre y
  tasa de bajas.
- **Por plan** (con servicio, cuántos pagan, recurrente al mes e ingresos del periodo), **Cómo pagan** (barras de mayor a
  menor: cobro automático, transferencia, Yape, Plin, efectivo, tarjeta desde Mi plan; con cuántos pagos y qué parte),
  **Vencen en los próximos 7 días** (y los que ya están en gracia; "Por cobrar a mano: S/ 306.00", sin contar los de
  cobro automático) y **Bajas recientes** (las últimas 10: cuándo, por qué —"No pagó a tiempo", "Lo suspendió
  superadmin"— y cómo están hoy: "✓ Recuperado" o "Suspendido"). Abajo, "¿Cómo se cuenta cada número?".
- **Ojo, el historial empieza ahora:** antes YUZU no guardaba cuándo se suspendía un restaurante. Al instalar esta
  versión, a los que ya estaban suspendidos se les pone como fecha el día en que se habrían suspendido solos (el día
  después de sus 3 días de gracia) y salen como **"Fecha aproximada"**; las suspensiones que ya se habían arreglado antes
  no aparecen. Las altas sí salen bien desde siempre (la fecha en que se creó cada restaurante).
- Backend: `V28__historial_restaurantes.sql` (tabla `restaurante_eventos`: SUSPENDIDO o REACTIVADO, con el detalle, la
  fecha y si es aproximada; completa las bajas de los que ya estaban suspendidos). Se anota una baja al suspender desde
  la consola y en "Revisar vencimientos" (`HistorialRestaurantes`), y un recuperado al reactivar desde la consola o al
  registrar un pago de un restaurante suspendido (a mano, con tarjeta o por cobro automático). Endpoint (regla de
  `/api/plataforma/**`, SUPERADMIN): `GET /api/plataforma/metricas?meses=12` (`MetricasService`, `MetricasController`,
  `MetricasDto`). Lógica pura: `plataforma/CalculosMetricas.java` (los meses en hora de Lima, ingresos, altas, bajas,
  recuperados, con servicio al cierre, tasa de bajas, variación y forma de pago: el cobro automático se reconoce porque
  lo registra `webhook:culqi`).

**Verificado de verdad:** `mvn clean test` (**283 pruebas en verde**, 7 nuevas: `CalculosMetricasTest` (6: el mes en hora de
Lima (el 1 de diciembre a las 3:00 UTC todavía es noviembre), ingresos por fecha de pago, altas/bajas/recuperados y con
servicio al cierre, tasa sin activos, variación y forma de pago) y **`MetricasConsolaTest`** contra un MySQL 8 real con
Testcontainers: suspender desde la consola anota la baja (dos veces seguidas no cuenta doble), pagar la recupera, "Revisar
vencimientos" anota "No pagó a tiempo", las métricas suben lo que deben y un ADMIN de restaurante recibe 403; la
migración V28 corrió ahí), `ng build` de los 2 frontends sin errores. **Probado en un navegador** (Playwright) con
backend y base temporales (ya borrados): la base se creó **hasta V27**, se cargaron 11 restaurantes ficticios con pagos
desde 2025 (3 ya suspendidos) y luego el backend aplicó **V28**, que les puso la baja aproximada correcta (vencía el 1/9
→ baja el 5/9 a las 00:00 de Lima); un restaurante suspendido pagó con Yape (salió "✓ Recuperado") y la consola
suspendió otro. Los números de la pantalla coincidieron con los calculados a mano (diciembre S/ 317 vs noviembre S/ 555 =
−42.9 %, recurrente S/ 754, tasa de bajas 14.3 %); el detalle al pasar el mouse, las flechas del teclado, la tabla, el
CSV y los 24 meses funcionaron; en celular (390 px) se ve sin scroll de lado (las tablas de vencimientos y bajas pasan
a tarjetitas). **No probado:** en tu PC, ni con datos reales de cobros automáticos de Culqi (se simularon en la base).

Archivos nuevos o modificados — `backend/`: nueva migración `V28__historial_restaurantes.sql`; nuevos
`restaurante/EventoRestaurante.java`, `restaurante/EventoRestauranteRepository.java`,
`restaurante/HistorialRestaurantes.java`, `plataforma/CalculosMetricas.java`, `plataforma/MetricasDto.java`,
`plataforma/MetricasService.java`, `plataforma/MetricasController.java` y las pruebas `CalculosMetricasTest` y
`MetricasConsolaTest`; modificados `plataforma/PlataformaService.java` (suspender y reactivar) y
`suscripcion/SuscripcionService.java` (vencimientos y pagos). `app-plataforma/`: nuevos `core/metricas.ts`,
`pages/metricas/metricas.ts/.html/.css`, `metricas-celular.css`, `grafico-columnas.ts/.html`, `grafico-linea.ts/.html`,
`graficos.ts` y `graficos.css`; modificados `core/plataforma.api.ts`, `app.routes.ts` y `pages/shell/shell.html`
(pestaña Métricas). Ningún `.css` existente se tocó. `app-cliente/`: sin cambios (no usa las métricas; se confirmó que
sigue compilando).

**Mejora 10: editar planes desde la consola**

Decisiones del dueño: si cambia el precio de un plan, **los restaurantes con cobro automático pasan todos al precio
nuevo** (se les cancela el cobro automático en Culqi y en Mi plan se les pide activarlo de nuevo); si baja un límite y
un restaurante ya tiene más, **se avisa y se deja guardar** (se queda con lo que tiene, pero no puede agregar más).

- **Consola: pestañas nuevas "Restaurantes / Planes"** debajo de la barra. La pantalla **Planes** muestra cada plan en
  una tarjeta: precio, los 4 límites (usuarios, productos, mesas, insumos), "A la venta" / "Ya no se vende", cuántos
  restaurantes lo usan y cuántos pagan con cobro automático, y el último cambio ("11/12/2026, 12:39 por superadmin").
- **"Nuevo plan"** y **"Cambiar"**: nombre (no se repite, sin importar tildes ni mayúsculas), precio mensual (S/ 5 a
  S/ 10,000, con céntimos), los 4 límites (1 a 10,000) y "A la venta". El código interno sale del nombre ("Premium
  Plus" → `PREMIUM_PLUS`) y no cambia después. No se puede dejar de vender el último plan a la venta. Los planes no se
  borran: se dejan de vender (los restaurantes que lo usan se quedan con él; ya no se ofrece al crear un restaurante ni
  al cambiar de plan).
- **Antes de guardar un cambio que afecta a restaurantes**, la ventana muestra qué va a pasar y pide "Guardar igual":
  "El precio pasa de S/ 129.00 a S/ 149.00", a qué restaurantes se les cancelará el cobro automático, qué restaurantes
  ya tienen más de lo que permiten los límites nuevos ("Restaurante Demo: 4 mesas activas (el límite nuevo es 2)") y,
  si deja de venderse, que los que lo usan se quedan con él. Al escribir otro precio ya avisa debajo del campo.
- **Al cambiar el precio**: los pagos a mano (Mi plan y "Renovar" en la consola) usan el precio nuevo desde ya. A cada
  restaurante con cobro automático se le **cancela en Culqi** (Culqi seguiría cobrando el monto anterior) y se le
  avisa: en la franja del plan ("Cambió el precio de tu plan: activa de nuevo tu cobro automático", solo al
  administrador), en **Mi plan** ("Ahora tu plan Estándar cuesta S/ 149.00 al mes (antes pagabas S/ 129.00). Por eso tu
  cobro automático se desactivó…") y **por correo** a sus administradores (si hay correo configurado). Al activarlo de
  nuevo, Culqi cobra el precio nuevo ese día y se suma un mes (como siempre). Si Culqi no responde al cancelar, el plan
  queda guardado igual y la tarjeta dice "1 cobro automático sigue con un precio que ya no es el del plan" con
  **"Reintentar"**.
- **"Cambiar de plan" de un restaurante** (en Restaurantes): si paga con cobro automático y el plan nuevo cuesta
  distinto, también se le cancela y se le avisa ("Tu plan cambió. Ahora tienes el plan Premium, que cuesta S/ 249.00…").
  La ventana lo dice.
- **Cada cobro automático ahora anota lo que Culqi cobró de verdad** (el monto con que se activó), no el precio de hoy
  del plan: así un cobro que llega tarde con el precio anterior queda bien en los pagos (importa para las métricas de
  la Mejora 11).
- **Culqi**: cada precio necesita su propio "plan recurrente" en Culqi. Ahora su nombre corto lleva el precio
  (`yuzu-estandar-14900`); al cambiar el precio, el próximo cobro automático crea (o reutiliza) el de ese precio. Los
  planes de Culqi que ya existían (`yuzu-estandar`) siguen sirviendo hasta que cambie el precio.
- **Arreglos de paso en la consola, en celular** (existían de antes): la barra de arriba (nombre, "Mi cuenta" y
  "Cerrar sesión") no entraba y la página quedaba más ancha que la pantalla (ahora va en dos líneas y sin el nombre), y
  en Restaurantes un texto escondido de la tabla se salía de su caja. Los dos con CSS en archivos nuevos.
- Backend: `V27__editar_planes.sql` (`planes.actualizado_en/por`; en `culqi_suscripciones`: `monto`,
  `cancelada_motivo` (CAMBIO_PRECIO, CAMBIO_PLAN, RESTAURANTE o CULQI) y `cancelada_en`; el monto de los cobros que ya
  existían se completa con el precio de su plan de Culqi). Endpoints (regla de `/api/plataforma/**`, SUPERADMIN):
  `GET /api/plataforma/planes` (ahora en `PlanesController`, con `restaurantes`, `cobrosAutomaticos`,
  `cobrosPorCancelar`, `actualizadoEn/Por`), `POST /api/plataforma/planes`, `PUT /api/plataforma/planes/{id}` (devuelve
  `{plan, cobrosCancelados, cobrosNoCancelados}`), `POST /api/plataforma/planes/{id}/impacto` (no cambia nada: dice qué
  pasaría) y `POST /api/plataforma/planes/{id}/cancelar-cobros` (reintentar). `GET /api/mi-plan` trae
  `cobroAutomaticoCanceladoPor` y `GET /api/pagos/culqi/suscripcion` trae `canceladoPor`, `montoAnterior` y
  `canceladoEn`. Cambiar el plan y cancelar en Culqi **no es una sola transacción** (lo de Culqi no se deshace): primero
  se guarda el plan y luego se cancela cada cobro. Lógica pura: `plan/ReglasPlanes.java` (datos, código, límites que se
  pasan) y `ReglasCulqiSuscripcion.nombreCortoPlan`.

**Verificado de verdad:** `mvn clean test` (**274 pruebas en verde**, 9 nuevas: `ReglasPlanesTest` (6), una en
`ReglasCulqiSuscripcionTest`, una en `ReglasAvisoVencimientoTest` (el correo) y **`PlanesConsolaTest`**, contra un MySQL
8 real con Testcontainers y Culqi simulado: crear un plan, nombre repetido, el aviso de antes de guardar, que al cambiar
el precio se cancela el cobro de los restaurantes de ese plan y no el de otro plan, el que Culqi no cancela queda
pendiente y se reintenta, Mi plan avisa, un restaurante con más mesas que el límite nuevo no puede agregar otra,
pasar a otro plan cancela el cobro, dejar de venderlo y que un ADMIN de restaurante recibe 403; la migración V27 corrió
ahí), `ng build` de los 2 frontends sin errores. **Probado en un navegador** (Playwright) con backend y base temporales
(ya borrados) y un **Culqi de prueba** hecho para esto (responde como Culqi y se le puede pedir que falle): Estándar
(S/ 129, 2 restaurantes con cobro automático) pasó a S/ 149 y 2 mesas → la ventana avisó los 2 cobros y "4 mesas
activas (el límite nuevo es 2)"; se canceló el de uno y el otro quedó "por cancelar" hasta "Reintentar"; el restaurante
vio el aviso en la franja y en Mi plan; un cobro tardío se anotó con S/ 129 (lo cobrado de verdad); pasar La Mar a
Premium le canceló el cobro y vio "Tu plan cambió…"; "Básico" (nuevo, S/ 39) se dejó de vender y ya no se ofrece al
crear restaurantes; en celular (390 px) Planes, la confirmación y Mi plan se ven sin scroll de lado. **No probado:**
contra el **Culqi de prueba real** (sin las claves aquí, y su documentación no se pudo leer: no se pudo confirmar los
límites del nombre corto del plan en Culqi), ni en tu PC. Ver los pasos para probarlo en tu PC en el resumen.

Archivos nuevos o modificados — `backend/`: nueva migración `V27__editar_planes.sql`; nuevos `plan/ReglasPlanes.java`,
`plataforma/PlanesService.java`, `plataforma/PlanesController.java`, `plataforma/PlanRequest.java`,
`plataforma/ImpactoPlanDto.java`, `plataforma/ResultadoPlanDto.java` y las pruebas `ReglasPlanesTest` y
`PlanesConsolaTest`; modificados `plan/Plan.java`, `plan/PlanRepository.java`, `plataforma/PlanDto.java`,
`plataforma/PlataformaController.java`, `plataforma/PlataformaService.java`, `restaurante/RestauranteRepository.java`,
`pago/CulqiSuscripcion.java`, `pago/CulqiSuscripcionRepository.java`, `pago/CulqiSuscripcionService.java`,
`pago/SuscripcionCulqiDto.java`, `pago/ReglasCulqiSuscripcion.java`, `suscripcion/SuscripcionService.java`,
`suscripcion/MiPlanDto.java`, `suscripcion/AvisoVencimientoService.java`, `suscripcion/ReglasAvisoVencimiento.java` y las
pruebas `ReglasCulqiSuscripcionTest` y `ReglasAvisoVencimientoTest`. `app-cliente/`: nuevos
`pages/configuracion/plan/plan-precio.css` y `pages/shell/shell-plan-cobro.css`; modificados `core/plan.service.ts`,
`core/pagos.api.ts`, `pages/configuracion/plan/plan.ts` (aviso en Cobro automático) y `pages/shell/shell.html` y
`shell.ts` (aviso en la franja del plan). `app-plataforma/`: nuevos `pages/planes/planes.ts/.html/.css`,
`pages/shell/shell-secciones.css`, `pages/restaurantes/restaurantes-celular.css`; modificados `core/plataforma.api.ts`,
`app.routes.ts`, `pages/shell/shell.html` y `shell.ts` (pestañas), `pages/restaurantes/restaurantes.html` (aviso en
"Cambiar de plan") y `restaurantes.ts`. Ningún `.css` existente se tocó.

**Arreglos después de que el dueño lo probó en su PC (11 dic 2026):**

- **"Tirante" en vez de "Suspender"** en la consola: las dos apps decían estar en inglés (`<html lang="en">`) y Chrome
  las "traducía" (suspender → tirante). Ahora `lang="es"`, `translate="no"` y `<meta name="google"
  content="notranslate">` en los dos `index.html`; la pestaña del navegador dice "YUZU" y "YUZU · Consola" (antes
  "AppCliente" / "AppPlataforma").
- **El menú lateral de app-cliente se salía de su fondo verde** en pantallas bajas o con zoom (con 11 opciones más
  "En vivo", sonido y "Cerrar sesión" ya no entraba en 100vh): ahora se desplaza por dentro y en pantallas bajas las
  opciones son más bajas (`pages/shell/shell-menu-alto.css`, nuevo). A 1536 × 698 (la pantalla del dueño) entra entero.
- **"No se pudo cancelar el cobro automático en Culqi"** con un cobro que Culqi ya había cancelado (en el CulqiPanel
  salía con ✗, por cobros rechazados, y el aviso no llegó a la PC del dueño porque sin ngrok los webhooks no llegan):
  ahora, si Culqi no deja cancelar, YUZU consulta la suscripción y, si Culqi dice **Cancelada (4) o Vencida (6)**, la
  marca cancelada también aquí (motivo CULQI) y Mi plan lo explica; si sigue activa, el error trae el mensaje de Culqi.
  Vale igual al cambiar el precio o el plan (ya no queda "por cancelar" para siempre). Los estados se sacaron de la
  **especificación oficial de la API de Culqi** (`apidocs.culqi.com/apiculqi.yaml`, que esta vez sí se pudo leer):
  1 Creada, 2 Periodo de prueba, 3 Activa, 4 Cancelada, 5 En cola, 6 Vencida. Esa misma especificación confirma que el
  nombre corto del plan (5 a 50 caracteres) y el monto (S/ 3 a S/ 50,000) que usa YUZU son válidos.
- Mi plan: si no se sabe la tarjeta, dice "con la tarjeta que guardaste" (antes "terminada en ····").
- `mvn clean test`: **276 pruebas en verde** (una más en `ReglasCulqiSuscripcionTest` y una en `PlanesConsolaTest` con
  Culqi simulado: ya cancelada en Culqi → se marca; sigue activa → error con el mensaje de Culqi). Archivos:
  `backend/` `pago/CulqiSuscripcionService.java`, `pago/ReglasCulqiSuscripcion.java`, `plataforma/PlanesService.java` y
  sus 2 pruebas; `app-cliente/` `src/index.html`, `pages/shell/shell.ts`, nuevo `pages/shell/shell-menu-alto.css`,
  `pages/configuracion/plan/plan.ts`; `app-plataforma/` `src/index.html`.

**Mejora 9: QR para activar el 2FA, códigos de respaldo y quitar el 2FA desde la consola**

Decisión del dueño (al avisarle que, si alguien con el 2FA perdía el celular, nadie podía devolverle la entrada):
**códigos de respaldo y, además, que la consola de YUZU pueda quitarle el 2FA a un administrador de restaurante**.

- **Activar con QR** (Configuración > Seguridad en app-cliente y Mi cuenta en la consola): la ventana dice cómo
  hacerlo (abrir Google Authenticator, Microsoft Authenticator o Authy, tocar + y "Escanear un código QR") y muestra el
  QR. En la app la cuenta se ve como **"YUZU (admin · Nombre del restaurante)"** (o "superadmin · Consola"), para
  distinguirla si alguien tiene varias. Debajo, "¿No puedes escanearlo? (por ejemplo, si estás en este mismo
  celular)": un botón **"Abrir en la app autenticadora de este celular"** (enlace `otpauth://`) y la clave para
  escribirla a mano, como antes. Luego se escribe el código de 6 números y queda activada.
- **Códigos de respaldo**: al activarla aparecen **10 códigos de un solo uso** (como `K7MP-X9QR`, sin letras que se
  confunden: ni 0/O ni 1/I) con **Imprimir** (una hoja con casillas para tachar), **Descargar** (.txt) y **Copiar**.
  Se ven **una sola vez**: "Listo" no se activa hasta marcar "Ya los guardé en un lugar seguro" (y Esc no cierra la
  ventana). En la base solo se guarda su huella (SHA-256), nunca el código.
- **Al entrar**: en el paso del 2FA, "**¿No tienes tu celular? Usar un código de respaldo**" (se acepta en
  minúsculas, con o sin guion). Cada código sirve una vez; uno usado avisa "no es válido o ya se usó". Cuenta como
  intento fallido si está mal (el bloqueo de 5 intentos sigue igual). Al entrar con uno, lleva a Seguridad / Mi cuenta
  con el aviso "**Entraste con un código de respaldo. Te quedan 9**" y qué hacer si perdió el celular.
- **Con el 2FA activado** la pantalla muestra "Códigos de respaldo: te quedan N de 10" (con 3 o menos avisa que genere
  nuevos) y tres botones: **"Pasar a otro celular"** (un QR nuevo: el celular anterior y los códigos anteriores dejan
  de servir), **"Generar códigos nuevos"** (los anteriores dejan de servir; pide confirmar) y **"Desactivar"** (ahora
  pide confirmar; también borra los códigos).
- **Consola > Restaurantes > "Administradores"** (botón nuevo en cada restaurante): los administradores del restaurante
  con su correo, si tienen el 2FA y cuántos códigos les quedan, si están **bloqueados por intentos fallidos** (hasta qué
  hora) y si ya se les quitó antes (cuándo y quién). **"Quitar la verificación"** pide primero comprobar que de verdad
  es esa persona (por ejemplo, llamándola al número que ya se tiene) y marcar "Ya confirmé que es…". Al quitarla: entra
  solo con usuario y clave, se borran sus códigos, **se desbloquea** si estaba bloqueado, y en su pantalla de Seguridad
  ve "**El soporte de YUZU quitó tu verificación en dos pasos el 11/12, 11:51… Si no lo pediste tú, cambia tu
  contraseña y avísale a YUZU**". Queda en el log del backend quién lo hizo.
- **Ojo:** un SUPERADMIN que pierde el celular solo puede entrar con sus códigos de respaldo (no hay otra consola que
  se lo quite). Guárdalos bien.
- Backend: `V26__codigos_respaldo_2fa.sql` (tabla `codigos_respaldo_2fa`, de un usuario o de un administrador de la
  consola; y en `usuarios`: `dos_factores_quitado_en` y `dos_factores_quitado_por`). Nuevos en `auth`:
  `ReglasCodigosRespaldo` (lógica pura: generar, normalizar lo escrito y la huella), `CodigoRespaldo` y su repositorio
  (gastar un código es un `update … where usado_en is null`, así dos personas no gastan el mismo a la vez),
  `CodigosRespaldoService`, `CodigosRespaldoDto`. Endpoints: `POST /api/usuarios/2fa/activar` y
  `POST /api/plataforma/2fa/activar` ahora devuelven `{"codigos": [...]}`; nuevos `POST /api/usuarios/2fa/codigos-respaldo`
  y `POST /api/plataforma/2fa/codigos-respaldo` (códigos nuevos); `GET …/2fa` trae `codigosRestantes`, `quitadoEn` y
  `quitadoPor`; el login (los dos) devuelve `codigosRespaldoRestantes` si se entró con un código de respaldo. Consola
  (regla de `/api/plataforma/**`, SUPERADMIN): `GET /api/plataforma/restaurantes/{id}/administradores` y
  `POST /api/plataforma/restaurantes/{id}/administradores/{usuarioId}/quitar-2fa` (`AdministradoresRestauranteService`).
  `Totp.otpauthUrl` usa el emisor "YUZU" y cambia ":" por espacio dentro del nombre de la cuenta.
- **Librería nueva en `app-plataforma`**: `qrcode-generator` 2.0.4 (la misma que ya usa app-cliente). **Después del
  `git pull` hay que correr `npm install` dentro de `app-plataforma`.**

**Verificado de verdad:** `mvn clean test` (**265 pruebas en verde**, 8 nuevas: `ReglasCodigosRespaldoTest` (6), una en
`TotpTest` (el nombre de la cuenta en el QR) y una en `AislamientoEntreRestaurantesTest` que confirma que **un código de
respaldo de un restaurante no le sirve al administrador de otro**, que sirve una sola vez, que la consola solo le quita
el 2FA al administrador de ese restaurante (404 con el de otro), que un ADMIN de restaurante recibe 403 en la consola y
que al administrador del otro restaurante no le cambia nada; la migración V26 corrió en un MySQL 8 real con
Testcontainers), `ng build` de los 2 frontends sin errores. **Probado en un navegador** (Playwright) con backend y base
temporales (ya borrados), con una "app autenticadora" de prueba que calcula los códigos igual que Google Authenticator:
**el QR de la pantalla se leyó con un lector de QR de verdad (jsQR)** y traía la cuenta "YUZU:admin · Restaurante Demo"
y la misma clave que la escrita; un código equivocado avisó y el bueno la activó; salieron 10 códigos, Esc no cerró la
ventana, "Listo" esperó la casilla, la descarga, el copiado y la hoja impresa traían los 10; con un código de respaldo
en minúsculas y sin guion entró y lo llevó a Seguridad con "te quedan 9"; el mismo código no sirvió otra vez; "Pasar a
otro celular" dejó sin servir el celular viejo y los códigos viejos; "Generar códigos nuevos" dejó sin servir la tanda
anterior; tras 5 códigos malos quedó bloqueado, la consola lo vio "Bloqueado… hasta las 12:06", le quitó el 2FA (pidió
confirmar) y quedó desbloqueado, y el administrador entró solo con usuario y clave y vio el aviso del soporte; en la
consola el superadmin activó su 2FA con el QR ("YUZU:superadmin · Consola") y entró con un código de respaldo. En
celular (390 px) el login, el QR (220 px de ancho), los códigos y la ventana Administradores se ven sin scroll de lado.
**Un hallazgo de la prueba, que no era un error del sistema:** la prueba escribía el código antes de que la pantalla
cambiara al campo de código de respaldo; se corrigió la prueba (una persona no alcanza a escribir tan rápido).
**No probado:** escanear el QR con un celular de verdad ni el botón "Abrir en la app autenticadora" en un celular real
(se comprobó con el lector jsQR y que el enlace sea el mismo del QR), ni en tu PC.

Archivos nuevos o modificados — `backend/`: nueva migración `V26__codigos_respaldo_2fa.sql`; nuevos
`auth/ReglasCodigosRespaldo.java`, `auth/CodigoRespaldo.java`, `auth/CodigoRespaldoRepository.java`,
`auth/CodigosRespaldoService.java`, `auth/CodigosRespaldoDto.java`, `plataforma/AdministradorRestauranteDto.java`,
`plataforma/AdministradoresRestauranteService.java`, `plataforma/AdministradoresRestauranteController.java` y la prueba
`ReglasCodigosRespaldoTest`; modificados `auth/Totp.java`, `auth/TotpEstadoDto.java`, `auth/AuthService.java`,
`auth/AuthController.java`, `auth/LoginResultado.java`, `auth/LoginRespuestaDto.java`, `usuario/Usuario.java`,
`usuario/DosFactoresService.java`, `usuario/DosFactoresController.java`, `plataforma/PlataformaAuthService.java`,
`plataforma/PlataformaAuthController.java`, `plataforma/PlataformaLoginResultado.java`,
`plataforma/PlataformaLoginRespuestaDto.java`, `plataforma/PlataformaDosFactoresService.java`,
`plataforma/PlataformaDosFactoresController.java` y las pruebas `TotpTest` y `AislamientoEntreRestaurantesTest`.
`app-cliente/`: nuevos `core/codigos-respaldo.ts`, `pages/configuracion/seguridad/seguridad-respaldo.css`,
`pages/login/login-respaldo.css`; modificados `core/dos-factores.api.ts`, `core/auth.service.ts`,
`pages/configuracion/seguridad/seguridad.ts` y `seguridad.html`, `pages/login/login.ts` y `login.html`.
`app-plataforma/`: `package.json` y `package-lock.json` (`qrcode-generator`); nuevos `core/qr.ts`, `core/qr-codigo.ts`,
`core/codigos-respaldo.ts`, `pages/cuenta/cuenta-respaldo.css`, `pages/login/login-respaldo.css`,
`pages/restaurantes/administradores.ts/.html/.css`; modificados `core/dos-factores.api.ts`, `core/auth.service.ts`,
`core/plataforma.api.ts`, `core/formato.ts`, `pages/cuenta/cuenta.ts` y `cuenta.html`, `pages/login/login.ts` y
`login.html`, `pages/restaurantes/restaurantes.ts` y `restaurantes.html` (botón "Administradores"). Ningún `.css`
existente se tocó en ninguno de los dos.

**Mejora 8: proveedores y compras**

Decisiones del dueño: **solo compra directa** (sin órdenes de compra: se anota lo que llegó, con su comprobante, y el
stock sube); se paga **al contado o a crédito con abonos**; un pago en efectivo **puede salir de la caja abierta si se
elige**; y todo esto lo maneja **solo el administrador**.

- **Menú nuevo "Compras"** (solo administrador), con dos pestañas:
  - **Compras y deudas**: 4 tarjetas — **Por pagar** (todo lo que se debe a proveedores), **Vencido** (ya pasó su
    fecha de pago), **Vence en 7 días** y **Comprado** en el periodo — y la lista de compras con filtros (desde,
    hasta, proveedor y "Mostrar": todas las del periodo, por pagar, vencidas, pagadas o anuladas; "por pagar" y
    "vencidas" muestran todas, sin importar el periodo). Cada compra dice proveedor, comprobante, total, lo que falta
    pagar y su estado ("Pagada", "Vence en 7 días", "Vence hoy", "Vencida hace 5 días", "Anulada").
  - **Proveedores**: nombre, RUC, contacto, teléfono, correo, dirección, días de crédito y notas; cuánto se le debe
    (y si hay algo vencido), cuántas compras y la última. Botones "Ver compras", "Registrar compra" y "Cambiar" (ahí
    también se desactiva). El nombre no se repite en el restaurante y el RUC se revisa con su dígito verificador.
- **Registrar compra**: proveedor (o "+ Nuevo proveedor" ahí mismo), día de la compra (hasta un año atrás, no en el
  futuro), comprobante (Factura, Boleta, Guía de remisión o Sin comprobante) y su número, y **lo que llegó**: insumo,
  cantidad y cuánto costó en total cada uno (hasta 50 líneas, sin repetir insumo). Debajo de cada línea se ve el
  precio por unidad y **"la última vez: S/ 8.55 por kg"** (para notar si subió). Un insumo por unidades no acepta
  decimales (2.5 huevos). Luego: **"Se pagó al recibir"** (con qué se pagó y, si fue en efectivo, la casilla **"Sale
  de la caja"**) o **"Se paga después"** (propone la fecha de pago según los días de crédito del proveedor, 15 si no
  tiene). La misma factura del mismo proveedor no se registra dos veces (avisa "La Factura F001-500 de X ya está
  registrada…").
- **Al guardar, el stock sube solo**: cada insumo recibe una **entrada** en Inventario con su costo y la nota
  "Compra a X · Factura F001-123" (se ve en sus movimientos).
- **Pagos y abonos** (al abrir una compra): el detalle de lo que llegó, total, pagado y lo que falta, y los pagos
  hechos. "Registrar pago": monto (puede ser una parte), con qué se pagó, "Sale de la caja" (solo efectivo) y una nota.
  No se puede pagar más de lo que falta. Un pago mal hecho se puede **anular** (si salió de la caja, el dinero vuelve
  a la caja abierta; si no hay caja abierta, pide abrirla).
- **Caja**: un pago que sale de la caja queda como **egreso** "Pago a X (Factura F001-123)" y baja el efectivo
  esperado; si no hay tanto efectivo en el cajón, avisa ("No hay tanto efectivo en la caja: ahora hay S/ X. Si se
  pagó con otro dinero, desmarca «Sale de la caja».") y no deja guardar. Si no hay caja abierta, pide abrirla o
  desmarcar la casilla. Al anular ese pago entra un **ingreso** "Se anuló el pago a X (…)".
- **Anular una compra** (con motivo): solo si no tiene pagos ("Esta compra tiene pagos por S/ 50.00. Anula primero
  sus pagos."). Lo que había entrado al stock vuelve a salir; si ya se usó parte, no deja anularla y pide corregir
  primero el stock con un ajuste en Inventario. Queda en la lista como "Anulada" y **no cuenta en Informes** (ni la
  entrada ni su reversa).
- **Informes > Insumos**: "Compras" y "Entradas" ya salían de las entradas de inventario con costo, así que las
  compras registradas aquí suman ahí solas.
- Backend: `V25__proveedores_compras.sql` (tablas `proveedores`, `compras` (con el comprobante único por proveedor),
  `compra_lineas` y `pagos_proveedor`; `inventario_movimientos.compra_id`). Paquete nuevo `compra`. Endpoints (regla
  nueva en `SecurityConfig`: solo ADMIN): `GET`/`POST /api/proveedores`, `PUT /api/proveedores/{id}`,
  `GET /api/compras?desde=&hasta=&proveedorId=&estado=` (por defecto, el mes), `GET /api/compras/ultimos-precios`,
  `GET /api/compras/{id}`, `POST /api/compras`, `POST /api/compras/{id}/pagos`,
  `POST /api/compras/{id}/pagos/{pagoId}/anular` y `POST /api/compras/{id}/anular` (`{"motivo"}`). La caja recibe
  los movimientos con `CajaService.movimientoDeOtroModulo` (bloquea el turno abierto) y el inventario con
  `InventarioService.entradaDeCompra` / `salidaPorCompraAnulada` (los insumos siempre en el mismo orden). Los pagos
  avisan en vivo a la Caja (`/api/compras` → tema `CAJA`). Lógica pura: `compra/ReglasCompras.java` (datos del
  proveedor, comprobante, fechas, líneas, pagos, estado de la deuda y textos para la caja).

**Verificado de verdad:** `mvn clean test` (**257 pruebas en verde**, 11 nuevas: `ReglasComprasTest` (9), una en
`ReglasEnVivoTest` y una en `AislamientoEntreRestaurantesTest` que confirma que **un restaurante no ve, no le compra
al proveedor de otro ni paga sus compras**, que la factura repetida se rechaza, que el stock sube y vuelve al anular y
que una compra anulada no cuenta en el informe; la migración V25 corrió en un MySQL 8 real con Testcontainers),
`ng build` de los 2 frontends sin errores. **Probado en un navegador** (Playwright) con backend y base temporales (ya
borrados), con la caja abierta con S/ 100: una compra al contado de S/ 173 "saliendo de la caja" avisó que no había
tanto efectivo; con transferencia se guardó y el stock subió (pollo 10 kg, arroz 25 kg); la siguiente compra mostró
"la última vez: S/ 8.55 por kg"; la factura repetida, un RUC malo y 2.5 huevos se rechazaron con su aviso; una compra a
crédito propuso la fecha según los días de crédito y se vio "Vence en 7 días" y las tarjetas en S/ 90; un abono de
S/ 25 desde la caja dejó el efectivo esperado en S/ 75 y al anular el pago volvió a S/ 100 (la Caja mostró el egreso y
la devolución); el resto por transferencia la dejó "Pagada" y ya no se pudo anular; una compra de hace 20 días que
vencía hace 5 se vio "Vencida hace 5 días" y al anularla el pollo volvió a 10 kg y el informe de insumos dejó de
contar sus S/ 36; en celular (390 px) la lista, el formulario y el detalle se ven sin scroll de lado; el mozo no ve el
menú y recibe 403. **No probado:** en tu PC.

Archivos nuevos o modificados — `backend/`: nueva migración `V25__proveedores_compras.sql`; paquete nuevo `compra/`
(`Proveedor`, `Compra`, `CompraLinea`, `PagoProveedor` y sus repositorios, `ReglasCompras`, `ProveedoresService`,
`ComprasService`, `ComprasController`, `ProveedorRequest`, `ProveedorDto`, `CompraRequest`, `PagoProveedorRequest`,
`AnularCompraRequest`, `CompraResumenDto`, `CompraDto`, `ComprasDto`, `UltimoPrecioDto`) y la prueba
`ReglasComprasTest`; modificados `caja/CajaService.java`, `inventario/InventarioService.java`,
`inventario/MovimientoInsumo.java`, `informes/InformesRepositorio.java`, `negocio/ReglasNegocio.java` (la revisión del
RUC ahora es pública), `config/SecurityConfig.java`, `envivo/ReglasEnVivo.java` y las pruebas `ReglasEnVivoTest` y
`AislamientoEntreRestaurantesTest`. `app-cliente/`: nuevos `core/compras.api.ts`, `core/compras.ts`,
`pages/compras/compras.ts/.html/.css`, `pages/compras/compra-form.ts/.html/.css`,
`pages/compras/compra-detalle.ts/.html/.css`, `pages/compras/proveedor-form.ts/.html` y `compras-formularios.css`;
modificados `pages/shell/shell.html` (menú Compras) y `app.routes.ts`. Ningún `.css` existente se tocó.
`app-plataforma/`: sin cambios (no usa compras; se confirmó que sigue compilando).

**Mejora 7: carta digital con QR para los comensales**

Decisiones del dueño: el comensal **solo ve la carta** (pide al mozo como siempre); **un QR por mesa**; con botones
**"Llamar al mozo" y "Pedir la cuenta"**; y cada plato puede tener una **foto opcional**.

- **Lo que ve el comensal** (`https://<restaurante>.yuzusato.com/carta/<código>`, en su celular, sin iniciar sesión):
  el nombre del local y su mesa, un buscador ("Buscar un plato…", sin importar tildes), botones para saltar a cada
  categoría, los platos activos con descripción, precio y foto (tocarla la muestra en grande) y, abajo, siempre a
  mano, **"Llamar al mozo"** y **"Pedir la cuenta"**. Al tocarlos ve "Listo, ya avisamos al personal…" y el botón queda
  "Mozo avisado ✓" un rato. Un QR viejo o de una mesa desactivada dice "Este código QR ya no es válido. Pide la carta
  al personal."; un local suspendido, que la carta no está disponible.
- **Lo que ve el personal** (administrador, cajero y mozo; cocina no): arriba a la derecha, en cualquier pantalla,
  "**Mesa 3 llama al mozo**" o "**Mesa 3 pide la cuenta**" con cuánto hace y quién atiende esa mesa; suena (tres
  pitidos) y vibra en el celular. **"Voy"** lo quita de todas las pantallas; tocar el texto abre la mesa (y también lo
  quita). En el mapa, la mesa lleva la etiqueta "Llama al mozo" / "Pide la cuenta". El botón del menú ahora dice
  **"Sonido de avisos"** (vale para platos listos y para las mesas que llaman).
- **Para que no se abuse de los botones**: el código de cada QR es al azar (20 letras y números, imposible de
  adivinar); si el comensal toca otra vez enseguida no se avisa de nuevo ("Ya avisamos hace un momento"); si nadie
  atendió en 2 minutos, tocarlo de nuevo vuelve a avisar; como mucho 12 avisos nuevos por mesa en una hora; un aviso
  sin atender desaparece solo a los 30 minutos.
- **Configuración > Mesas > Códigos QR** (solo administrador): el QR de cada mesa, "Abrir la carta" (para probarla),
  "Imprimir" (una) e **"Imprimir todos"** (una hoja A4 con 6 tarjetas para recortar: nombre del local, mesa, el QR y
  "Escanea con la cámara de tu celular"). **"Cambiar el QR"** le da un código nuevo a la mesa y el impreso deja de
  servir (por si alguien se llevó el QR o lo usa desde fuera del local). **Ojo en tu PC:** ahí los QR apuntan a
  `localhost`, que un celular no puede abrir (la pantalla lo avisa); sirven de verdad cuando YUZU esté en internet.
- **Configuración > Productos**: botón **"Foto"** en cada plato (solo administrador): elegir una foto (en el celular
  se puede tomar con la cámara), se ve antes de guardar, "Guardar la foto", "Elegir otra" o "Quitar la foto". La
  lista muestra la miniatura. La foto se **achica en el propio equipo antes de subirla** (una de 7 MB subió como
  150 KB) y el servidor la vuelve a revisar, la deja en 900 px como máximo y en JPG (quitándole los datos ocultos de
  la cámara, como dónde se tomó). Hasta 8 MB por foto; lo que no es foto se rechaza.
- Backend: `V24__carta_digital.sql` (`mesas.codigo_qr` único; tablas `producto_fotos` (la foto guardada en la base,
  así entra en los backups) y `llamadas_mesa`). Las mesas que ya existían reciben su código al arrancar el backend
  (`mesa/CodigosQrIniciales`); las nuevas, al crearse. Paquete nuevo `carta`. Endpoints **públicos** (en
  `SecurityConfig`): `GET /api/carta/{codigo}`, `POST /api/carta/{codigo}/llamar` (`{"tipo": "MOZO" | "CUENTA"}`) y
  `GET /api/fotos/{clave}` (la clave cambia con cada foto, así el navegador la guarda un año sin mostrar una vieja).
  En la carta el restaurante **no sale de un token** (no hay sesión): sale de la mesa del código QR, y todo se busca
  con ese restaurante. Para el personal: `GET /api/llamadas` y `POST /api/llamadas/{id}/atender` (ADMIN, CAJERO,
  MOZO); `POST /api/mesas/{id}/codigo-qr` (cambiar el QR) y `POST`/`DELETE /api/productos/{id}/foto` (caen en las
  reglas de administrador que ya existían). `MesaDto` trae `codigoQr` y `ProductoDto` trae `foto`. El aviso en vivo
  "llamada" va solo a las pantallas de administrador, cajero y mozo (`CanalEnVivo.avisarRoles`; ahora cada conexión
  en vivo sabe su rol) y el tema nuevo `LLAMADAS` actualiza los avisos y el mapa. Lógica pura: `carta/ReglasCarta.java`
  (avisos y límites), `carta/ReglasFotos.java` (tamaños) y `carta/ProcesadorFotos.java` (achicar con lo que trae Java,
  sin librerías; revisa el tamaño de la imagen antes de abrirla, para que una imagen trampa de 20 000 × 20 000 no deje
  sin memoria al servidor). `application.properties`: subidas de hasta 8 MB.
- **Librería nueva en `app-cliente`**: `qrcode-generator` 2.0.4 (MIT, sin otras dependencias) para dibujar los QR
  en el navegador; también servirá para el QR del 2FA (Mejora 9). **Después del `git pull` hay que correr
  `npm install` dentro de `app-cliente`** (si no, `ng serve` avisa que no encuentra `qrcode-generator`).

**Verificado de verdad:** `mvn clean test` (**246 pruebas en verde**, 19 nuevas: `ReglasCartaTest`,
`ReglasFotosTest`, `ProcesadorFotosTest` (con imágenes de verdad, incluida la imagen trampa), `CodigosQrTest`, una
en `ReglasEnVivoTest` y una en `AislamientoEntreRestaurantesTest` que confirma que **la carta de una mesa solo
muestra los platos de su restaurante y sus avisos solo le llegan a ese restaurante**; la migración V24 corrió en un
MySQL 8 real con Testcontainers), `ng build` de los 2 frontends sin errores. **Los QR se leen de verdad**: se
pasaron por un lector de QR (jsQR) el de la pantalla y el de la hoja impresa, y los dos llevaron a la carta de la
Mesa 1. **Probado en un navegador** (Playwright) con backend y base temporales (ya borrados): foto de 4000 × 3000 (7 MB)
→ subió como 150 KB y quedó en 900 × 675; 4 QR en pantalla y en la hoja A4; "Cambiar el QR" de la Mesa 4 → el QR
viejo dijo "ya no es válido"; el comensal (celular, sin sesión) vio la carta con categorías en orden, foto, búsqueda
y foto en grande; "Llamar al mozo" → al mozo le llegó "Mesa 1 llama al mozo" en 0.1 s con sonido, el mapa mostró
"Llama al mozo", el administrador en Caja también lo vio y cocina no; "Pedir la cuenta" llegó igual; "Voy" lo quitó
también de la Caja; tocar el aviso abrió la Mesa 1; en el celular del mozo el aviso se ve sin scroll de lado. Por la
API: el mozo recibe 403 al subir fotos o cambiar un QR, cocina 403 al pedir los avisos, un archivo que no es foto da
400 y uno de 9.5 MB da 413, los dos con su aviso en español. **No probado:** escanear un QR impreso con un celular de
verdad (en esta PC de pruebas apunta a localhost; se comprobó con el lector jsQR) ni en tu PC.

Archivos nuevos o modificados — `backend/`: nueva migración `V24__carta_digital.sql`; paquete nuevo `carta/`
(`ReglasCarta`, `ReglasFotos`, `ProcesadorFotos`, `ProductoFoto`, `LlamadaMesa` y sus repositorios, `FotosService`,
`LlamadasService`, `CartaService`, `CartaController`, `FotosController`, `LlamadasController`, `AvisosDeLlamadas`,
`CartaDto`, `LlamadaDto`, `LlamadaNueva`, `LlamadaRequest`, `LlamadaRespuestaDto`, `FotoDto`), nuevos
`mesa/CodigosQr.java` y `mesa/CodigosQrIniciales.java` y las pruebas `ReglasCartaTest`, `ReglasFotosTest`,
`ProcesadorFotosTest`, `CodigosQrTest`; modificados `application.properties`, `config/SecurityConfig.java`,
`config/ManejadorErrores.java`, `config/SesionActual.java` (`rol()`), `mesa/Mesa.java`, `mesa/MesaDto.java`,
`mesa/MesaRepository.java`, `mesa/MesasService.java`, `mesa/MesaController.java`, `catalogo/ProductoDto.java`,
`catalogo/CatalogoService.java`, `envivo/CanalEnVivo.java`, `envivo/EventosController.java`, `envivo/ReglasEnVivo.java`
y las pruebas `ReglasEnVivoTest` y `AislamientoEntreRestaurantesTest`. `app-cliente/`: `package.json` y
`package-lock.json` (`qrcode-generator`); nuevos `core/qr.ts`, `core/fotos.ts`, `core/carta.api.ts`,
`core/llamadas.api.ts`, `pages/carta/carta.ts/.html/.css` y `carta-foto.css`,
`pages/configuracion/mesas/codigos-qr.ts/.html/.css`, `qr-codigo.ts` y `mesas-qr.css`,
`pages/configuracion/productos/foto-producto.ts/.html/.css` y `productos-fotos.css`,
`pages/shell/avisos-llamadas.ts/.html/.css`, `pages/salon/salon-llamadas.css`; modificados `core/catalogo.api.ts`,
`core/mesas.api.ts`, `core/en-vivo.service.ts`, `core/sonido.ts`, `pages/configuracion/mesas/mesas.ts` y
`mesas.html` (botón "Códigos QR"), `pages/configuracion/productos/productos.ts` y `productos.html`,
`pages/shell/shell.ts` y `shell.html`, `pages/salon/salon.ts` y `salon.html`, `app.routes.ts`. Ningún `.css` existente
se tocó. `app-plataforma/`: sin cambios (no usa la carta; se confirmó que sigue compilando).

**Mejora 6: reservas de mesas**

Decisiones del dueño: la mesa es **opcional** al reservar (una o varias, o se elige al llegar); en el mapa la mesa
se ve **"Reservada" desde 1 hora antes**, y un mozo **igual puede sentar a otro cliente, pero le pide confirmar**; si
el cliente no llega, se espera **15 minutos** y la mesa se libera sola (la reserva queda "No llegó"); las toman,
cambian y cancelan **mozo, cajero y administrador** (cocina no las ve).

- **Menú nuevo "Reservas"**: las reservas de un día (flechas ‹ ›, un calendario y "Hoy"), con un resumen ("4
  reservas · 13 personas · 1 por llegar · 2 llegaron"). Cada una muestra hora, estado (Pendiente / Llegó / No
  llegó / Cancelada), a nombre de quién, personas, mesas ("Mesa 2 + Mesa 3" o "Sin mesa (se elige al llegar)"),
  teléfono (se toca para llamar), la nota, si es cliente frecuente y quién la anotó o cambió. Botones: **Llegó**,
  **Cambiar**, **WhatsApp** (abre WhatsApp con un mensaje listo para confirmar la reserva; no usa ningún servicio
  pagado), **No llegó** y **Cancelar** (pide confirmar). Una cancelada se puede "Volver a dejarla pendiente"
  mientras no pase su hora; una que no llegó tiene "Llegó tarde"; una que llegó, "Ver la mesa". Se actualiza sola
  (en vivo) y cada minuto (así las que pasan su hora cambian a "No llegó" sin tocar nada).
- **Nueva reserva / Cambiar**: día, hora, personas (− / +), cliente frecuente (opcional, llena nombre y celular), a
  nombre de, teléfono (opcional), mesas (se tocan una o varias; la primera, marcada con 1, es donde se abre la
  cuenta) y una nota. Si las mesas elegidas son para menos personas, avisa ("Ojo: las mesas elegidas son para 8
  personas y la reserva es de 9"). **Dos reservas de la misma mesa deben estar separadas por 2 horas**: si no, avisa
  "La Mesa 2 ya está reservada a las 8:00 pm del 12/12 (Juan Pérez, 6 personas)…". No acepta una hora que ya pasó ni
  de aquí a más de un año.
- **Llegó**: se abre la cuenta en la primera mesa y se le **juntan las demás** (como "Juntar mesas"), con el cliente
  frecuente ya puesto. Desde la pantalla Reservas se abre una ventana para elegir las mesas (las ocupadas no se
  pueden elegir) y luego se pasa a la mesa. Se puede marcar desde 3 horas antes hasta 6 horas después de la hora.
- **Mapa de mesas**: la mesa libre reservada se ve con borde de línea azul, "Reservada" y "8:00 pm · Juan (6)"; una
  ocupada con reserva cercana lleva la etiqueta "Reserva 8:00 pm" (para apurar o buscar otra mesa). El resumen
  suma "N reservadas".
- **Pantalla de la mesa**: si está reservada y libre, arriba de la cuenta dice "Reservada a las 8:00 pm · Juan Pérez
  · 6 personas · Mesa 2 + Mesa 3" con el botón **"Llegó Juan Pérez: sentar aquí"**. Si el mozo toca un producto para
  sentar a otra persona, pregunta "Esta mesa está reservada… ¿Sentar aquí a otro cliente igual?" ("Sí, ocupar
  igual" / "No, volver"). Ya ocupada, queda el aviso "Ojo: esta mesa tiene una reserva a las 8:00 pm".
- **Configuración > Mesas**: una mesa con reservas pendientes no se puede desactivar (avisa cuál es la próxima).
- Backend: `V23__reservas.sql` (tablas `reservas` y `reserva_mesas`, con el orden de las mesas). Paquete nuevo
  `reserva`. Endpoints (regla nueva en `SecurityConfig`: ADMIN, CAJERO, MOZO): `GET /api/reservas?fecha=2026-12-12`
  (las de un día de Lima), `GET /api/reservas/mapa` (las que ahora se ven en el mapa), `POST /api/reservas`,
  `PUT /api/reservas/{id}`, `POST /api/reservas/{id}/estado` (`{"estado": "CANCELADA" | "NO_LLEGO" |
  "PENDIENTE"}`) y `POST /api/reservas/{id}/llego` (`{"mesaIds": [...]}`, vacío = las de la reserva). "No llegó" por
  tiempo no cambia la fila: se calcula al mostrarla (no hace falta ninguna tarea programada). Al reservar o sentar,
  las mesas se bloquean siempre en el mismo orden (para que dos personas no reserven la misma mesa a la vez). Las
  reservas avisan en vivo a la pantalla Reservas y al mapa (tema nuevo `RESERVAS` en `ReglasEnVivo`). Lógica pura:
  `reserva/ReglasReservas.java` (datos, choques, ventana del mapa, tolerancia, estados y horas de Lima).
- **Ojo:** los tiempos (1 hora antes en el mapa, 15 minutos de tolerancia, 2 horas entre reservas de una mesa) son
  fijos para todos los restaurantes. Si algún restaurante necesita otros, se pueden volver configurables.

**Verificado de verdad:** `mvn clean test` (**227 pruebas en verde**, 15 nuevas: `ReglasReservasTest`, una en
`ReglasEnVivoTest` y una en `AislamientoEntreRestaurantesTest` que confirma que **un restaurante no ve ni cambia
las reservas de otro**; la migración V23 corrió en un MySQL 8 real con Testcontainers), `ng build` de los 2
frontends sin errores. **Por la API**: el choque de mesas, la hora pasada, el teléfono malo, que cocina recibe 403,
que la Mesa 1 reservada no se puede desactivar, "Llegó" dos veces, "Llegó" en una mesa unida a otra cuenta y
cancelar una que ya llegó responden con su aviso en español. **Probado en un navegador** (Playwright) con backend y
base temporales (ya borrados): el administrador reservó a Juan (6 personas, Mesa 2 + Mesa 3) → el mapa del mozo
mostró las 2 mesas "Reservada" en menos de 1 s (en vivo); María chocó con Juan en la Mesa 2 y se guardó en la Mesa
4; en la Mesa 3 el mozo vio la reserva, tocar un producto pidió confirmar ("No, volver" no abrió nada) y "Llegó"
abrió la cuenta en la Mesa 3 con la Mesa 2 unida (en Reservas pasó a "Llegó" sola); Ana (sin mesa) se sentó en la
Mesa 1 desde la ventana "Llegó" (las mesas ocupadas no se podían elegir); Luis (mañana) se canceló y se recuperó; una
reserva de hace 30 minutos se vio "No llegó" y su mesa ya no salía reservada; "Sí, ocupar igual" abrió la cuenta y
dejó el aviso "Ojo". En celular (390 px) la lista y la ventana se ven sin scroll de lado. **No probado:** en tu PC,
ni abrir de verdad el enlace de WhatsApp (se revisó que el enlace y el mensaje estén bien armados).

Archivos nuevos o modificados — `backend/`: nueva migración `V23__reservas.sql`; paquete nuevo `reserva/`
(`Reserva`, `ReservaMesa` y sus repositorios, `ReglasReservas`, `ReservasService`, `ReservasController`,
`ReservaRequest`, `EstadoReservaRequest`, `LlegoRequest`, `ReservaDto`, `MesaDeReservaDto`, `ClienteDeReservaDto`,
`LlegoDto`) y la prueba `ReglasReservasTest`; modificados `config/SecurityConfig.java`, `envivo/ReglasEnVivo.java`,
`mesa/MesasService.java` y las pruebas `ReglasEnVivoTest` y `AislamientoEntreRestaurantesTest`. `app-cliente/`:
nuevos `core/reservas.api.ts`, `core/reservas.ts`, `pages/reservas/reservas.ts/.html/.css`,
`pages/reservas/reserva-form.ts/.html/.css`, `pages/salon/salon-reservas.css`, `pages/salon/pedido-reservas.css`;
modificados `core/en-vivo.service.ts`, `pages/salon/salon.ts`, `pages/salon/salon.html`, `pages/salon/pedido.ts`,
`pages/salon/pedido.html`, `pages/shell/shell.html` (menú Reservas), `app.routes.ts`. Ningún `.css` existente se tocó.
`app-plataforma/`: sin cambios (no usa mesas ni reservas; se confirmó que sigue compilando).

**Mejora 5: pantallas en tiempo real (cocina, mozos y caja se actualizan solas)**

Decisiones del dueño: **suena en cocina y para los mozos** (cocina, cuando llega un pedido; el mozo, cuando sus
platos están listos; cada uno lo puede apagar); el aviso de platos listos le llega **solo al mozo de esa mesa**
(el que abrió la cuenta), en la pantalla en la que esté, y tocarlo abre esa mesa.

- **Cómo funciona:** al entrar al sistema, cada pestaña o celular deja abierta una conexión "en vivo" con el
  servidor (Server-Sent Events, `GET /api/eventos`). Cada vez que alguien del restaurante cambia algo (un pedido,
  cocina, un cobro, mesas o salones), el servidor avisa a las pantallas abiertas **de ese mismo restaurante** y
  cada una vuelve a pedir sus datos al instante (menos de 1 segundo en la prueba). Se actualizan solas: **mapa de
  mesas, pantalla de una mesa** (si otro agrega algo a la misma cuenta, cocina deja algo listo o la cobran en
  caja; nunca mientras se está guardando, cobrando o con una ventana abierta: espera a que termine), **cocina,
  caja y el tablero de para llevar**. Si la conexión se corta, cada pantalla se sigue actualizando cada pocos
  segundos como antes (8 s cocina, 15 s mapa y para llevar, 20 s caja) y se reconecta sola; al volver, se pone al
  día.
- **Indicador "En vivo"** en el menú (puntito verde; "Conectando…" o "Sin conexión en vivo" si se cortó). En el
  celular, un puntito en la barra de arriba.
- **Cocina:** suena (un pitido) cuando llega un pedido, como antes, pero ahora el sonido **viene activado** y se
  recuerda en cada equipo (botón "Sonido activado"). El navegador no deja sonar nada hasta que alguien toque la
  pantalla una vez: mientras tanto se ve "Toca cualquier parte de esta pantalla una vez para que suene…".
- **Aviso al mozo:** cuando cocina marca listos sus platos, al mozo que abrió esa cuenta le aparece abajo
  "**Mesa 3: 2 platos listos para servir**" (o "Delivery N.° 4: 1 plato listo"), suena con dos tonos que suben
  (distinto al de cocina) y vibra en el celular. Le llega a **todos sus equipos** abiertos y a nadie más. Tocarlo
  abre la mesa; la × lo cierra. En el menú: "Sonido de platos listos: activado / apagado" (se recuerda en cada
  equipo). Si el mismo que abrió la cuenta marca los platos listos (un administrador que también cocina), no se
  avisa a sí mismo.
- Si la cuenta que el mozo tiene abierta en pantalla se cobra o se cierra desde otro equipo, la pantalla avisa
  "Esta cuenta se cobró, se movió o se cerró desde otro equipo: la mesa quedó libre."
- Backend: `V22__mozo_de_la_cuenta.sql` (`pedidos.mozo_id`: quién abrió la cuenta, para avisarle solo a él; las
  cuentas de antes quedan sin él y no reciben el aviso). Paquete nuevo `envivo`: `CanalEnVivo` (las conexiones
  abiertas por restaurante, un aviso cada 20 s para que no se corten, máximo 200 por restaurante, cada una dura
  15 min y el navegador se reconecta solo), `EventosController` (`GET /api/eventos`, cualquier usuario del
  restaurante; el restaurante sale del token), `AvisoDeCambiosInterceptor` (después de cada POST/PUT/DELETE que
  salió bien avisa qué cambió), `AvisosEnVivo` (manda "platos listos" recién cuando quedó guardado en la base) y la
  lógica pura `ReglasEnVivo` (qué pantallas cambian según la ruta: PEDIDOS, COCINA, CAJA). `SecurityConfig` deja
  pasar el "despacho asíncrono" con que Spring cierra esas conexiones.
- **Dos límites a saber:** (1) los avisos viven en la memoria del backend: sirve mientras YUZU corra en **un solo
  servidor** (como el Droplet planeado); con varios servidores habría que pasarlos por algo compartido (Redis).
  (2) **Solo en tu PC** (sin HTTPS), Chrome permite 6 conexiones a la vez con `localhost:8080`, y cada pestaña
  abierta de YUZU usa una para lo "en vivo": con más de 5 pestañas abiertas de app-cliente, las demás pueden
  quedarse cargando. En producción (HTTPS con Caddy) no pasa.

**Verificado de verdad:** `mvn clean test` (**212 pruebas en verde**, 10 nuevas: `ReglasEnVivoTest` y una en
`AislamientoEntreRestaurantesTest` que confirma que **un cambio del restaurante A no le llega al B**; la migración
V22 corrió en un MySQL 8 real con Testcontainers), `ng build` de los 2 frontends sin errores. **Probado en un
navegador** (Playwright) con 4 sesiones a la vez (mozo Pepe, cocina Rita, caja y un administrador) y un celular,
con backend y base temporales (ya borrados): Pepe envió la Mesa 1 → cocina la vio en 0.3 s y sonó; Pepe se fue a
Clientes, cocina marcó "Todo listo" → a Pepe le apareció "Mesa 1: 3 platos listos para servir" en 0.1 s con su
sonido (a la caja y a cocina no les llegó); tocarlo abrió la Mesa 1; el administrador cobró desde otro equipo →
la caja mostró S/ 72.00 en menos de 1 s y la Mesa 1 de Pepe avisó que se cobró; en el celular de Pepe el mapa
mostró la Mesa 2 ocupada en 0.3 s y le llegó el aviso a sus dos equipos (sin scroll de lado a 390 px); con el
sonido apagado el aviso aparece pero no suena (y sigue apagado al recargar); lo que el administrador agregó a la
Mesa 2 apareció en la pantalla de Pepe en menos de 1 s; **se reinició el backend** y las pantallas volvieron solas
a "En vivo" y siguieron actualizándose. **No probado:** en tu PC ni en celulares reales (el sonido y la vibración
dependen de cada equipo).

Archivos nuevos o modificados — `backend/`: nueva migración `V22__mozo_de_la_cuenta.sql`; paquete nuevo
`envivo/` (`ReglasEnVivo`, `CanalEnVivo`, `EventosController`, `AvisoDeCambiosInterceptor`, `AvisosEnVivo`,
`PlatosListos`) y la prueba `ReglasEnVivoTest`; modificados `pedido/Pedido.java` (`mozoId`),
`pedido/PedidosService.java`, `caja/CobroService.java`, `cocina/CocinaService.java`, `config/WebConfig.java`,
`config/SecurityConfig.java`, `config/SuscripcionInterceptor.java` y la prueba `AislamientoEntreRestaurantesTest`.
`app-cliente/`: nuevos `core/en-vivo.service.ts`, `core/sonido.ts`, `pages/shell/avisos-listos.ts/.html/.css`,
`pages/shell/shell-en-vivo.css`, `pages/cocina/cocina-en-vivo.css`; modificados `pages/shell/shell.ts`,
`pages/shell/shell.html`, `pages/cocina/cocina.ts`, `pages/cocina/cocina.html`, `pages/salon/salon.ts`,
`pages/salon/pedido.ts`, `pages/caja/caja.ts`, `pages/llevar/llevar.ts`. Ningún `.css` existente se tocó.
`app-plataforma/`: sin cambios (no usa estas pantallas; se confirmó que sigue compilando).

**Mejora 4: pedidos para llevar y delivery (sin mesa)**

Decisiones del dueño: el **costo de envío se escribe en cada pedido**; se cobra **cuando se quiera** (antes o
al entregar), con "paga con S/ X" para que el repartidor lleve el vuelto; una **pantalla con estados**; y los
pedidos los toman **mozo, cajero y administrador** (cobrar sigue siendo del cajero y del administrador).

- **Menú nuevo "Para llevar"** (administrador, cajero y mozo): un tablero con 4 columnas — **En preparación →
  Listos → En camino (solo delivery) → Entregados hoy** — que se actualiza solo cada 15 segundos. Cada pedido
  tiene su **número del día** para llamarlo ("Para llevar N.° 3", "Delivery N.° 4"); el número vuelve a 1 cada
  día (hora de Lima). La tarjeta muestra a nombre de quién, teléfono (se puede tocar para llamar), dirección y
  referencia, la nota, el total, "Pagado" o "Por cobrar", "Paga con S/ 100 · llevar vuelto S/ 59.50", cuánto
  lleva en cocina y quién lo lleva.
- **"Nuevo para llevar" / "Nuevo delivery"**: una ventana pide el nombre (para llamarlo); en delivery también
  el teléfono y la dirección (obligatorios), referencia, costo de envío y "paga con"; una nota opcional ("recoge
  a las 8 pm"); y se puede elegir un **cliente frecuente** (llena el nombre y el celular). Luego se abre la
  pantalla del pedido para agregar los productos: es **la misma pantalla de las mesas** (carta, notas, enviar a
  cocina, descuentos, cliente, cobro con propina, puntos y partes iguales), sin "Mover", "Juntar" ni "Cobrar por
  separado" (estos pedidos se cobran completos). Arriba tiene "Datos de entrega" (para corregirlos) e
  **"Imprimir nota"**: una nota de entrega para que viaje con el pedido (a quién, dirección, platos, total, "POR
  COBRAR" o "PAGADO" y el vuelto a llevar), que se puede imprimir aunque todavía no se haya cobrado.
- **Etapas**: "Listo" → (delivery) "Mandar con repartidor" (pide el nombre; recuerda los últimos 5 en ese
  equipo) → "Entregado". Se puede volver un paso atrás ("Volver a preparación", "Volvió sin entregar"). Para
  marcarlo **entregado tiene que estar cobrado**; si no, el botón dice "Cobrar y entregar" y lleva al cobro: al
  cobrar un pedido que ya estaba listo o en camino, **queda entregado solo**. Si se cobra antes (al pedir), sigue
  su camino normal y al final se marca "Entregado".
- **El envío** suma al total de la cuenta y no tiene descuentos; sale como "Envío" en la cuenta, en el cobro, en
  el ticket y en la nota. No da puntos al cliente frecuente. Cuenta como venta en Caja e Informes (es dinero del
  local). Ya cobrado, el envío no se puede cambiar.
- **En cobro**: si el cliente avisó con cuánto paga, el "efectivo recibido" ya viene escrito y se ve el vuelto.
- **Cocina** muestra estos pedidos como "Para llevar N.° 3" / "Delivery N.° 4" con el nombre del cliente debajo
  (en vez de mesa y salón). **Caja** e historial de clientes también los nombran así. El **mapa de mesas no los
  muestra** (no ocupan mesa). El **ticket** de un delivery lleva cliente, teléfono, dirección, referencia y la
  línea de envío.
- Backend: `V21__para_llevar.sql` (`pedidos.mesa_id` pasa a aceptar vacío; columnas `tipo` (MESA, PARA_LLEVAR,
  DELIVERY), `numero_orden`, `etapa`, datos de contacto y dirección, `costo_envio`, `paga_con`, `repartidor`,
  `nota_entrega` y las horas de listo/en camino/entregado; tabla `contador_ordenes` para el número del día, que
  nunca se repite aunque dos personas creen pedidos a la vez). Endpoints nuevos (regla de `/api/pedidos/**`:
  ADMIN, CAJERO, MOZO): `GET /api/pedidos/llevar` (tablero), `POST /api/pedidos/llevar` (crear),
  `PUT /api/pedidos/{id}/entrega` (datos de entrega), `POST /api/pedidos/{id}/etapa` (`{"etapa", "repartidor"}`).
  `PedidoDto` trae `tipo`, `etiqueta` y `entrega`. `CalculosPedido.Totales` ganó `envio`. Lógica pura:
  `pedido/ReglasEntrega.java` (datos, etapas y etiquetas).

**Verificado de verdad:** `mvn clean test` (**202 pruebas en verde**, 16 nuevas: `ReglasEntregaTest` y 2 de
envío en `CalculosPedidoTest`; la migración V21 corrió en un MySQL 8 real con Testcontainers, incluido el
cambio de `mesa_id` con su clave foránea), `ng build` de los 2 frontends sin errores. **Probado en un
navegador** (Playwright) con backend y base temporales (ya borrados): "Para llevar N.° 1" de Rosa (lomo +
chicha, S/ 42) cobrado al pedir → Listo → Entregado; "Delivery N.° 2" de Carlos (avisó que faltaban teléfono y
dirección; ceviche S/ 35.50 + envío S/ 5 = S/ 40.50, paga con S/ 100) → la nota de entrega dijo "POR COBRAR ·
llevar vuelto S/ 59.50" → Listo → salió con Pepe → "Cobrar y entregar": el efectivo recibido ya decía 100 y el
vuelto 59.50 → quedó entregado solo; la caja los nombró "Para llevar N.° 1" y "Delivery N.° 2"; el ticket
reimpreso trajo los datos de entrega y el envío; el mapa siguió con las 4 mesas libres; en celular (390 px) el
tablero se ve en una columna sin scroll de lado. Por la API: el MOZO crea pedidos y los marca listos; marcar
entregado sin cobrar, mandar "en camino" un para llevar, mover un para llevar a una mesa, cobrarlo por separado
o ponerle envío responden con su aviso en español; la cocina mostró "Para llevar N.° 1 | Rosa" y "Delivery N.°
2 | Carlos"; el número siguiente fue el 4. **No probado:** en tu PC.

Archivos nuevos o modificados — `backend/`: nueva migración `V21__para_llevar.sql`; nuevos
`pedido/ReglasEntrega.java`, `pedido/ContadorOrdenes.java`, `pedido/EntregaRequest.java`,
`pedido/EtapaRequest.java`, `pedido/EntregaDto.java`, `pedido/PedidoLlevarDto.java` y la prueba
`ReglasEntregaTest`; modificados `pedido/Pedido.java`, `pedido/PedidoDto.java`, `pedido/PedidoRepository.java`,
`pedido/PedidosService.java`, `pedido/PedidoController.java`, `pedido/CalculosPedido.java`,
`caja/CobroService.java`, `caja/CajaService.java`, `caja/TicketService.java`, `caja/TicketVentaDto.java`,
`cocina/CocinaService.java`, `cliente/ClientesConsultas.java`, `cliente/ClientesService.java`,
`cliente/VisitaClienteFila.java` y la prueba `CalculosPedidoTest`. `app-cliente/`: nuevos
`pages/llevar/llevar.ts/.html/.css` (tablero) y `pages/llevar/datos-entrega.ts/.html/.css`; modificados
`core/pedidos.api.ts`, `core/caja.api.ts`, `core/ticket.ts` (envío, datos de entrega y la nota de entrega),
`pages/salon/pedido.ts`, `pages/salon/pedido.html`, `pages/salon/pedido-division.css` (estilos nuevos al
final, de este mismo módulo), `pages/shell/shell.html` (menú Para llevar), `app.routes.ts`. Ningún `.css`
existente de antes se tocó. `app-plataforma/`: sin cambios (se confirmó que sigue compilando).

**Mejora 3: clientes frecuentes (datos, historial de consumo y puntos)**

Decisiones del dueño: los puntos se ganan **por lo que gasta**; se canjean como **descuento al cobrar**; el
cliente se identifica **solo por DNI**; registrar clientes y ponerlos en una cuenta lo hacen **mozo, cajero y
administrador**, canjear puntos (va con el cobro) solo **cajero y administrador**, y corregir puntos a mano y
cambiar el programa de puntos solo el **administrador**.

- **Pantalla Clientes** (menú nuevo, para administrador, cajero y mozo): buscar por DNI o nombre, "Nuevo
  cliente" y la lista con DNI, celular, visitas, gastado, última visita y puntos; los que cumplen años este mes
  llevan la etiqueta "Cumple el 21/12". Al tocar un nombre se abre su **ficha**: datos y notas (alergias,
  preferencias), tarjetas de puntos (y cuánto valen), visitas y gastado (con el promedio por visita), "Lo que
  más pide" (sus 5 platos más pedidos), sus últimas 20 visitas y sus últimos 20 movimientos de puntos. Botón
  "Editar datos" y, solo para el administrador, "Ajustar puntos a mano" (+ suma, − quita, con motivo
  obligatorio; no deja el saldo en negativo).
- **Datos del cliente**: DNI (8 números, obligatorio y sin repetirse en el restaurante: si ya existe, avisa con
  el nombre de quién lo tiene) y nombre; celular (9 números que empiezan con 9), correo, cumpleaños y notas son
  opcionales. **Ojo:** como se eligió "solo DNI", un cliente extranjero con carné de extranjería no se puede
  registrar todavía (avísame si lo necesitas).
- **En la mesa**: "+ Cliente frecuente (DNI)" arriba de la cuenta abre una ventana para buscar por DNI o
  nombre, o "Registrar cliente nuevo" ahí mismo (el DNI que se buscó ya va escrito). La cuenta muestra al
  cliente con sus puntos y botones Cambiar / Quitar. Al juntar dos cuentas, si esta no tenía cliente se queda
  con el de la otra.
- **Al cobrar**: la ventana de cobro muestra al cliente (o "+ Cliente frecuente (para sus puntos)") y "Con este
  pago gana N puntos". Si tiene puntos, "Usar puntos (puede canjear hasta N, que valen S/ X)": se elige
  cuántos, el total baja y los pagos se rearman solos; en el desglose sale "Canje de N puntos −S/ X". Al cobrar
  **por separado**, la parte no hereda el cliente de la cuenta (puede pagar otra persona): se elige ahí. Al
  terminar se ve "Juan Pérez ganó 7 puntos · ahora tiene 19".
- **Reglas de los puntos**: por defecto **1 punto por cada S/ 10** pagados y **cada punto vale S/ 0.10** al
  canjearlo (o sea, 1 % de vuelta). Solo cuentan los tramos completos (S/ 59.90 → 5 puntos) y lo que se paga:
  ni la propina ni lo pagado con puntos dan puntos. El canje no puede pasar del total (si los puntos cubren
  todo, se cierra sin pagos como una cortesía). Los descuentos por puntos también suman en "Descuentos dados"
  de Informes.
- **Configuración > Puntos de clientes** (solo administrador): activar o apagar el programa (apagado, nadie
  gana ni canjea; los saldos se guardan), cuántos soles dan 1 punto y cuánto vale cada punto, con un ejemplo
  ("Un cliente que paga S/ 100.00 gana 10 puntos, que valen S/ 1.00 en su próxima visita").
- **Al anular una venta** con cliente: se le quitan los puntos que ganó con ella y se le devuelven los que
  canjeó (queda en sus movimientos como "Venta anulada"). Si ya los había usado, su saldo puede quedar negativo
  (en rojo), para que se note que los debe.
- **Ticket impreso**: "Cliente: Juan Pérez", la línea "Canje de 100 puntos -S/ 10.00" (aparte de los demás
  descuentos) y "Puntos ganados 7".
- Backend: `V20__clientes.sql` (tablas `clientes`, `cliente_puntos_movimientos` con el saldo que queda en cada
  movimiento, `programa_puntos`, y en `pedidos`: `cliente_id`, `puntos_ganados`, `puntos_canjeados`,
  `descuento_puntos`). Paquete nuevo `cliente`. Endpoints: `GET/POST /api/clientes` (`?buscar=`),
  `GET/PUT /api/clientes/{id}`, `POST /api/clientes/{id}/ajustes` (ADMIN), `GET/PUT /api/clientes/programa`
  (el PUT solo ADMIN), `PUT/DELETE /api/pedidos/{id}/cliente`. Los cobros (`cobrar` y `cobrar-parte`)
  aceptan `clienteId` y `puntosCanjear`, y su respuesta trae el cliente, los puntos ganados y el saldo. Al
  cobrar o anular, el cliente se bloquea después de la caja y de la cuenta (mismo orden siempre). Lógica pura:
  `cliente/ReglasCliente.java` y `cliente/CalculosPuntos.java`.

**Arreglo de paso: el mapa de mesas se quedaba en "Cargando las mesas…"** (lo que viste en tu PC). Se
reprodujo aquí: pasa cuando el frontend es nuevo pero el **backend sigue corriendo con el código anterior**
(no manda el dato `mesasUnidas` de la Mejora 2) y hay alguna mesa con cuenta abierta; el mapa daba el error
`p.mesasUnidas is not iterable` y no terminaba de dibujarse. Ahora el frontend completa lo que falte
(`normalizarPedido` en `core/pedidos.api.ts`), así que el mapa carga igual aunque el backend esté atrasado
(confirmado simulando el backend viejo). **Igual hay que reiniciar el backend** para que tome el código y las
migraciones nuevas (V18, V19, V20): para el backend (Ctrl + C), `git pull`, `mvn clean compile` y vuelve a
arrancarlo; en el log debe decir `now at version v20`.

**Verificado de verdad:** `mvn clean test` (**186 pruebas en verde**, 19 nuevas: `ReglasClienteTest` y
`CalculosPuntosTest`; la migración V20 corrió en un MySQL 8 real con Testcontainers), `ng build` de los 2
frontends sin errores. **Probado en un navegador** (Playwright) con backend y base temporales (ya borrados):
se cambió el programa a 1 punto cada S/ 5; se registró a Juan (avisó el DNI incompleto y luego el DNI
repetido); Mesa 1 con 2 lomos (S/ 60) y Juan → ganó 12; el administrador le sumó 100 → 112; Mesa 2 (S/ 47.50)
con Juan elegido desde el cobro, canjeó 100 puntos (S/ 10) → pagó S/ 37.50 y ganó 7 → saldo 19; su ficha
mostró 2 visitas, S/ 97.50, promedio S/ 48.75, favoritos y movimientos; el ticket reimpreso trajo cliente,
canje y puntos ganados; al anular esa venta volvió a 112 y a 1 visita; cobro por separado con María
registrada desde el cobro → ganó 6 y la cuenta siguió sin cliente. En celular (390 px) la lista y la ficha se
ven bien y sin scroll de lado. Por la API: el MOZO registra clientes y los pone en la cuenta, pero recibe 403
al ajustar puntos o cambiar el programa. **No probado:** en tu PC.

Archivos nuevos o modificados — `backend/`: nueva migración `V20__clientes.sql`; paquete nuevo `cliente/`
(`Cliente`, `MovimientoPuntos`, `ProgramaPuntos` y sus repositorios, `ClientesConsultas` con
`EstadisticaClienteFila`, `VisitaClienteFila`, `FavoritoClienteFila`, `ClientesService`, `PuntosService`,
`ClientesController`, `ReglasCliente`, `CalculosPuntos`, `ClienteRequest`, `ClienteDto`, `ClienteDetalleDto`,
`ClienteEnCuentaDto`, `AjustePuntosRequest`, `ProgramaPuntosDto`, `ProgramaPuntosRequest`), nuevo
`pedido/ClienteDeCuentaRequest.java` y las pruebas `ReglasClienteTest`, `CalculosPuntosTest`; modificados
`pedido/Pedido.java`, `pedido/PedidoDto.java`, `pedido/PedidosService.java`, `pedido/PedidoController.java`,
`caja/CobroService.java`, `caja/CobrarRequest.java`, `caja/CobrarParteRequest.java`, `caja/CobroDto.java`,
`caja/AnulacionVentaService.java`, `caja/TicketService.java`, `caja/TicketVentaDto.java`,
`config/SecurityConfig.java`. `app-cliente/`: nuevos `core/clientes.api.ts`, `core/clientes.ts`,
`pages/clientes/clientes.ts/.html/.css`, `pages/clientes/cliente-form.ts/.html/.css`,
`pages/salon/elegir-cliente.ts/.html/.css`, `pages/salon/pedido-clientes.css`,
`pages/configuracion/puntos/puntos.ts/.html/.css`; modificados `core/pedidos.api.ts` (también el arreglo del
mapa), `core/caja.api.ts`, `core/ticket.ts`, `pages/salon/pedido.ts`, `pages/salon/pedido.html`,
`pages/shell/shell.html` (menú Clientes), `pages/configuracion/configuracion.ts`, `app.routes.ts`. Ningún
`.css` existente se tocó (Clientes usa `caja.css` y Puntos usa `negocio.css` tal como están, más su propio
archivo). `app-plataforma/`: sin cambios (se confirmó que sigue compilando).

**Mejora 2: dividir la cuenta, mover la cuenta a otra mesa y juntar mesas**

Decisiones del dueño: dividir **por platos y en partes iguales**; juntar mesas = **una cuenta que ocupa varias
mesas** (las otras se ven ocupadas en el mapa); mover y juntar lo pueden hacer **mozo, cajero y administrador**
(dividir va con el cobro, así que solo cajero y administrador).

- **Juntar mesas** (botón "Juntar mesas" arriba en la pantalla de la mesa): se abre una ventana con las mesas
  del local y su estado (Libre / Ocupada · S/ X / Unida a otra / Es de esta cuenta).
  - Con una mesa **libre**: queda unida a la cuenta. En el mapa se ve "Unida · A la cuenta de la Mesa 1" (con
    borde de línea) y tocarla abre la cuenta de la Mesa 1; la Mesa 1 dice "Con Mesa 2".
  - Con una mesa **que ya tenía su cuenta**: avisa ("La cuenta de la Mesa 3 (S/ 35.50, 1 producto) se juntará
    con esta") y al confirmar los platos pasan a esta cuenta (con su estado de cocina y sus descuentos), igual
    que las mesas que esa cuenta tuviera unidas. La otra cuenta queda cerrada con un estado nuevo, `UNIDA` (no
    es venta ni anulación: no sale en caja ni en informes).
  - Si alguna de las dos cuentas tiene un **descuento a toda la cuenta**, pide quitarlo antes (después se puede
    volver a dar a la cuenta ya junta), para no aplicarlo a platos para los que no se dio.
  - "Separar" al lado de cada mesa unida: la mesa vuelve a quedar libre; los platos se quedan en la cuenta.
  - Máximo 10 mesas unidas por cuenta. Una mesa unida no se puede desactivar en Configuración (pide separarla).
- **Mover a otra mesa**: solo a una mesa libre (si está ocupada, sugiere "Juntar mesas"). La cuenta pasa entera,
  las mesas unidas siguen unidas y la pantalla cambia sola a la mesa nueva.
- **Cobrar por separado** (botón debajo de "Cobrar"): se elige cuántas unidades de cada plato paga esta
  persona (solo lo ya enviado a cocina) y se ve "Paga esta persona S/ X". Luego se abre la misma ventana de
  cobro de siempre (pagos, propina, vuelto) con ese total. Lo elegido se vuelve **una venta aparte con su
  propio ticket**; el resto sigue en la mesa. Un plato del que se cobran solo algunas unidades se parte en dos
  líneas. Descuentos: el de cada plato va con él (uno en soles se reparte por unidades, sin perder céntimos);
  uno en porcentaje a toda la cuenta también se aplica a la parte; uno en soles a toda la cuenta no se puede
  repartir y pide cambiarlo a porcentaje o quitarlo. Si se elige toda la cuenta, pide usar "Cobrar".
- **Partes iguales** (dentro de la ventana de cobro, también al cobrar por separado): "Dividir en partes
  iguales", con − / + para el número de personas (2 a 20). Arma un pago por persona ("Persona 1", "Persona 2"…)
  y cada una elige con qué paga. Si no sale exacto, los céntimos que sobran van a las primeras (S/ 74.50 entre
  3 = 24.84 + 24.83 + 24.83). Queda **un solo ticket** con varios pagos (los del mismo método se suman).
- Cocina no cambia: trabaja por plato, así que los platos cobrados por separado o pasados de una cuenta a otra
  siguen en su pantalla igual (con el nombre de la mesa de la cuenta).
- Backend: `V19__mesas_unidas.sql` (tabla `pedido_mesas_unidas`, con clave única por mesa; una fila solo
  existe mientras la cuenta está abierta). Endpoints nuevos: `POST /api/pedidos/{id}/mover` y
  `POST /api/pedidos/{id}/juntar` (`{"mesaId"}`), `DELETE /api/pedidos/{id}/mesas/{mesaId}` (separar) —
  entran en la regla de `/api/pedidos/**` (ADMIN, CAJERO, MOZO) — y `POST /api/caja/pedidos/{id}/cobrar-parte`
  (`{"items": [{"itemId", "cantidad"}], "pagos", "propina", "metodoPropina"}`, regla de `/api/caja/**`: ADMIN
  y CAJERO). `PedidoDto` y `PedidoResumenDto` traen `mesasUnidas`. Una cuenta se puede cobrar con hasta 20
  pagos (antes 6). Al abrir la cuenta de una mesa unida se trabaja sobre la cuenta a la que está unida. Para
  que dos personas no ocupen la misma mesa a la vez, abrir, mover y juntar bloquean la fila de la mesa
  (`MesaRepository.bloquearPorId`). Lógica pura: `pedido/ReglasMesas.java` y `caja/ReglasDivision.java`.

**Verificado de verdad:** `mvn clean test` (**167 pruebas en verde**, 26 nuevas: `ReglasMesasTest` y
`ReglasDivisionTest`; la migración V19 corrió en un MySQL 8 real con Testcontainers), `ng build` de los 2
frontends sin errores. **Probado en un navegador** (Playwright) con backend y base temporales (ya borrados):
la Mesa 1 (S/ 72) se unió a la Mesa 2 libre → el mapa mostró la Mesa 2 "Unida" y tocarla abrió la Mesa 1;
luego se juntó con la cuenta de la Mesa 3 (S/ 35.50) → una cuenta de S/ 107.50; se movió a la Mesa 4 (la
pantalla cambió sola); se separó la Mesa 3; con 10 % de descuento al lomo se cobró por separado 1 lomo
(S/ 27.00, ticket aparte) y quedaron S/ 74.50 en la mesa; el resto se cobró en partes iguales entre 3
(24.84 + 24.83 Yape + 24.83) → el mapa quedó con las 4 mesas libres y la caja con 2 ventas por S/ 101.50
(efectivo 76.67, Yape 24.83). En celular (390 px) las ventanas se ven bien y sin scroll de lado. Por la API:
un MOZO puede mover y juntar pero recibe 403 al cobrar por separado; desactivar una mesa unida, juntar una
mesa con la de la propia cuenta o cobrar "por separado" toda la cuenta responden con el aviso en español; la
cocina siguió mostrando los platos ya cobrados por separado. **No probado:** en tu PC — falta que lo pruebes
con `ng serve`.

Archivos nuevos o modificados — `backend/`: nueva migración `V19__mesas_unidas.sql`; nuevos
`pedido/MesaUnida.java`, `pedido/MesaUnidaRepository.java`, `pedido/MesaUnidaDto.java`,
`pedido/MesaDestinoRequest.java`, `pedido/ReglasMesas.java`, `caja/ReglasDivision.java`,
`caja/CobrarParteRequest.java` y las pruebas `ReglasMesasTest`, `ReglasDivisionTest`; modificados
`pedido/Pedido.java` (estado `UNIDA`), `pedido/PedidoDto.java`, `pedido/PedidoResumenDto.java`,
`pedido/PedidosService.java`, `pedido/PedidoController.java`, `mesa/MesaRepository.java`,
`mesa/MesasService.java`, `caja/CobroService.java`, `caja/CobrarRequest.java`, `caja/CajaController.java`.
`app-cliente/`: nuevos `core/division.ts`, `pages/salon/mesas-cuenta.ts/.html/.css`,
`pages/salon/cobro-separado.ts/.html/.css`, `pages/salon/pedido-division.css`, `pages/salon/salon-unidas.css`;
modificados `core/pedidos.api.ts`, `core/caja.api.ts`, `pages/salon/pedido.ts`, `pages/salon/pedido.html`,
`pages/salon/salon.ts`, `pages/salon/salon.html`. Ningún `.css` existente se tocó (las ventanas nuevas usan
`pedido.css` tal como está, más su propio archivo). `app-plataforma/`: sin cambios (no usa mesas ni pedidos;
se confirmó que sigue compilando).

**Mejora 1: descuentos y propinas al cobrar**

Decisiones del dueño: los descuentos los da **solo el ADMIN**; se pueden dar a **un plato o a toda la
cuenta**; la propina se elige con **botones 5 / 10 / 15 % o un monto libre**, va **aparte de la venta** (no
suma en ventas ni en informes de ventas) pero **sí aparece en la caja**.

- **Descuento** (pantalla de la mesa, solo lo ve el administrador): botón "Descuento" en cada plato y
  "Descuento a toda la cuenta" debajo del total. Se elige **porcentaje** (botones 5, 10, 15, 20, 50 % y
  "Cortesía (100 %)") o **monto en soles**, con un motivo opcional (hay botones con motivos frecuentes) que
  queda guardado junto con quién lo dio. Antes de aplicar se ve "Se descuenta S/ X · queda S/ Y".
  - Se guarda la **regla** (tipo y valor), no el monto: si cambia la cantidad o se anula un plato, el
    descuento se recalcula solo. Primero se aplica el descuento de cada plato y después el de la cuenta,
    sobre lo que queda. Nunca deja nada en negativo (un monto mayor se recorta).
  - Si a un plato pendiente con descuento se le agrega otra unidad del mismo producto, va en una línea
    nueva (el descuento se dio para esa cantidad).
  - **Cortesía**: con el 100 % la cuenta queda en S/ 0.00; el botón dice "Cerrar como cortesía" y se cierra
    sin ningún pago (en Caja sale como forma de pago "Cortesía"). Sigue llevando número de ticket.
  - La cuenta muestra Subtotal, Descuentos en platos, Descuento a la cuenta y Total. El mapa de mesas
    también muestra el total ya con descuentos.
- **Propina** (ventana de cobro): "Sin propina", "5 %", "10 %", "15 %" (sobre el total ya con descuentos) u
  "Otro monto", y con qué se paga (por defecto, lo mismo que la cuenta). Muestra "El cliente paga en total
  S/ X" y el **vuelto incluye la propina si es en efectivo**. No puede pasar del consumo de la mesa (casi
  seguro sería un error al escribir, ej. 500 en vez de 5.00).
- **Caja**: tarjeta nueva "Propinas" y bloque "Propinas por método de pago"; el **efectivo que debe haber
  incluye las propinas en efectivo**; cada venta muestra su descuento y su propina; la tarjeta de ventas
  dice cuánto se descontó en el turno; al cerrar la caja se guarda el total de propinas (`total_propinas`,
  se ve en "Cajas anteriores"). **Al anular una venta, su propina también se devuelve** (si fue en efectivo,
  sale del cajón junto con lo demás; la ventana de anulación lo avisa).
- **Ticket impreso**: cada plato con descuento dice "Desc. -X"; al final Subtotal, Descuentos, TOTAL, los
  pagos y una línea "Propina (método)" aparte del total.
- **Informes**: dos tarjetas nuevas, "Descuentos dados" (ya restados del total vendido) y "Propinas" (aparte
  de las ventas); también salen en el CSV. Los "productos vendidos" siguen mostrando el importe **antes de
  descuentos** (así total vendido + descuentos = lo que suman los productos).
- Backend: `V18__descuentos_propinas.sql` (columnas de descuento en `pedido_items` y `pedidos`;
  `descuento_total`, `propina` y `propina_metodo` en `pedidos`; `total_propinas` en `caja_turnos`).
  Endpoints nuevos, solo ADMIN (regla en `SecurityConfig` antes de la de `/api/pedidos/**`):
  `PUT`/`DELETE /api/pedidos/{id}/descuento` y `PUT`/`DELETE /api/pedidos/{id}/items/{itemId}/descuento`.
  `POST /api/caja/pedidos/{id}/cobrar` ahora acepta `propina` y `metodoPropina` (opcionales).
  Lógica pura: `pedido/CalculosPedido.java` (subtotal, descuentos y total), `pedido/ReglasDescuento.java`
  y `caja/ReglasPropina.java`; `ReglasAnulacion` ganó una versión de `efectivoDeLaVenta` que suma la
  propina en efectivo.

**Verificado de verdad:** `mvn clean test` (**141 pruebas en verde**, 27 nuevas: `CalculosPedidoTest`,
`ReglasDescuentoTest`, `ReglasPropinaTest`; la migración V18 corrió en un MySQL 8 real con
Testcontainers), `ng build` de los 2 frontends sin errores. **Y probado en un navegador** (Playwright) con
un backend y una base de prueba temporales (ya borrados, no tocan tu base): pedido de 2 lomos + 1 ceviche,
10 % al lomo y S/ 5 a la cuenta (total S/ 84.50), cobro con 10 % de propina en efectivo (S/ 8.45) y
recibido S/ 100 → vuelto S/ 7.05; una cortesía al 100 %; la caja mostró S/ 192.95 de efectivo esperado
(100 + 84.50 + 8.45) y S/ 46.50 de descuentos; informes y el ticket impreso con los valores correctos; en
celular (390 px) la ventana de descuento y la de cobro se ven bien y sin scroll de lado; un MOZO que
intenta dar un descuento recibe 403. **No probado:** el ticket en una impresora térmica real (sigue
pendiente desde antes) ni en tu PC — falta que lo pruebes tú con `ng serve`.

Archivos nuevos o modificados — `backend/`: nueva migración `V18__descuentos_propinas.sql`; nuevos
`pedido/CalculosPedido.java`, `pedido/ReglasDescuento.java`, `pedido/DescuentoRequest.java`,
`caja/ReglasPropina.java`, `informes/ExtrasFila.java` y las pruebas `CalculosPedidoTest`,
`ReglasDescuentoTest`, `ReglasPropinaTest`; modificados `pedido/Pedido.java`, `pedido/PedidoItem.java`,
`pedido/ItemDto.java`, `pedido/PedidoDto.java`, `pedido/PedidosService.java`, `pedido/PedidoController.java`,
`caja/CobrarRequest.java`, `caja/CobroDto.java`, `caja/CobroService.java`, `caja/CajaService.java`,
`caja/ResumenTurnoDto.java`, `caja/VentaDto.java`, `caja/Turno.java`, `caja/TurnoDto.java`,
`caja/AnulacionVentaService.java`, `caja/ReglasAnulacion.java`, `caja/TicketService.java`,
`caja/TicketVentaDto.java`, `caja/LineaTicketDto.java`, `informes/InformesRepositorio.java`,
`informes/InformesService.java`, `informes/InformeVentasDto.java`, `config/SecurityConfig.java`.
`app-cliente/`: nuevos `core/descuentos.ts`, `pages/salon/pedido-descuentos.css`,
`pages/caja/caja-propinas.css`; modificados `core/pedidos.api.ts`, `core/caja.api.ts`, `core/ticket.ts`,
`core/informes.api.ts`, `pages/salon/pedido.ts`, `pages/salon/pedido.html`, `pages/caja/caja.ts`,
`pages/caja/caja.html`, `pages/caja/anular-venta.ts`, `pages/caja/anular-venta.html`,
`pages/informes/informes.html`. Ningún `.css` existente se tocó. `app-plataforma/`: sin cambios (no usa
pedidos ni caja; se confirmó que sigue compilando).
