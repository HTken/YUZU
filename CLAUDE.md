# YUZU: SaaS para restaurantes

Sistema multi-restaurante (cada restaurante tiene sus datos separados) con planes, suspensión y renovación
automática, y cobro con Culqi (modo prueba). El dueño es de Lima, Perú; todo el texto de pantalla y las
respuestas van **en español**.

## Estructura

| Carpeta | Qué es | Puerto |
|---|---|---|
| `backend/` | Spring Boot 4.1.2, Java 21, Maven, Flyway, MySQL 8 (Docker), Spring Security 7 con JWT | 8080 |
| `app-cliente/` | Angular 22: lo que usa el restaurante (mesas, caja, cocina, inventario, informes, configuración) | 4200 |
| `app-plataforma/` | Angular: consola de YUZU para administrar restaurantes, planes y cobranzas (rol `SUPERADMIN`) | 4300 |

Módulos hechos: recuperar la contraseña por correo ("Olvidé mi contraseña" con un código de 6 números) y confirmar el correo de cada cuenta, respaldos diarios cifrados de la base a DigitalOcean Spaces (scripts listos para el servidor), cambiar la contraseña del SUPERADMIN desde Mi cuenta (cierra sus otras sesiones), varias sucursales por dueño (cada una paga su plan), planes y vencimientos (y editar planes desde la consola), métricas del negocio YUZU en la consola, Culqi (cobro manual, 3D Secure y cobro automático por suscripción),
avisos de vencimiento por correo, cookie httpOnly para la sesión (en vez de guardar el token en el
navegador), límite de intentos de login y 2FA opcional (ADMIN y SUPERADMIN, con QR y códigos de respaldo), exportar informes a CSV,
descuentos y propinas al cobrar, dividir la cuenta (por platos y en partes iguales), mover la cuenta a otra
mesa y juntar mesas, clientes frecuentes con puntos, pedidos para llevar y delivery, pantallas en tiempo real,
reservas de mesas, carta digital con QR, proveedores y compras, menú "Ventas" (los puntos de venta juntos, con un
resumen), preparar el código para desplegar en un VPS propio con Docker (ver `docs/despliegue.md`), usuarios, productos, mesas,
pedidos, caja, cocina, inventario, recetas, informes, anulación de ventas cobradas, ticket de venta, datos
del negocio, toppings u opciones de los platos y boletas, facturas y notas de crédito **internas** (sin envío a SUNAT).
Migraciones Flyway: `V2` a `V45` (la última es `V45__ubicacion_delivery.sql`; la próxima será `V46__...`).
Dominio real comprado en Namecheap: **yuzusato.com** (`api.yuzusato.com` = backend, `yuzusato.com` y
`*.yuzusato.com` = app-cliente por restaurante, `plataforma.yuzusato.com` = app-plataforma).

## Estado actual

**Resumen rápido (al 1 ene 2027).** El detalle de cada cosa está en `docs/` (ver "Detalle en `docs/`" abajo).

- **Dónde está el código:** todo está subido a GitHub en la rama `claude/elegant-wozniak-5ybgi6`. Migraciones `V2` a
  `V45` (la próxima, `V46`). `mvn clean test`: 376 pruebas en verde. `ng build` de los 2 frontends sin errores.
- **Hecho:**
  - **1 ene 2027: el comprobante va en PDF** (número a la vista en "Cuenta cobrada"; WhatsApp no permite adjuntarlo
    solo) y **Nuevo delivery con mapa** (Google Maps y Apple Maps; ubicación que manda el cliente). Ver
    `docs/historial-mejoras.md` y `docs/mapas.md`. **Falta que el dueño lo pruebe**, sobre todo si se ve el mapa.
  - **1 ene 2027: consola rediseñada** (lista, "Nuevo restaurante", ver la contraseña), **correcciones** (Pagos:
    corregir o anular el último pago manual; Renovar con otro plan; Editar datos y vencimiento) y **enviar por
    WhatsApp** (abre el WhatsApp de quien está usando el sistema con el mensaje escrito; no es envío automático). Ver
    `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **1 ene 2027: cobro en dos columnas** (sin deslizar; Nota de venta, Boleta o Factura) y página **Boletas y
    facturas** (enlace junto a "Ver mi plan"). **Son registros internos: no se envían a SUNAT.** Ver
    `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.** Por decidir: conectar con SUNAT y con qué camino.
  - **1 ene 2027: precio según el día** (Productos > Editar: "Todos los días" o "Según el día"; lunes a viernes / sábado
    y domingo, o cada día), **buscador** en Platos y en Toppings y **menú de abajo compacto**. Ver
    `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **1 ene 2027: Mesas por salón:** la lista de salones a la izquierda (con sus avisos) y solo las mesas del salón
    elegido, para no bajar. Solo `app-cliente`. Ver `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **1 ene 2027: Inicio, Inventario, Clientes y Caja rediseñados** según los ejemplos del dueño (resumen del día por
    rol; tarjetas, valorizado y **conteo físico** en Inventario; lista y ficha en Clientes; tarjetas y pestañas en
    Caja). Ver `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.** Por decidir: si los toppings deben
    descontar stock (enlazando cada uno a un insumo).
  - **31 dic 2026: costo de cada insumo en su ficha** (Insumos > Editar: "¿Cómo lo compras?", merma, proveedor, valor
    en stock y en qué recetas se usa; columna "Costo" en la lista). De ahí salen el costo y el margen de cada plato. Ver
    `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **31 dic 2026: la receta está dentro de cada plato** (Productos > Editar: datos a la izquierda, receta a la derecha
    con costo, margen y "Descontar inventario al vender"). Ya no hay pestaña Recetas; Inventario > Recetas sigue. Ver
    `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **31 dic 2026: categorías en Insumos, Recetas y Toppings**, con la misma lista a la izquierda que los platos
    (Insumos tiene categorías propias; Recetas usa las de la carta; en Toppings cada grupo es una categoría). Ver
    `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **31 dic 2026: Productos en pestañas** (Platos y bebidas, Insumos, Recetas, Toppings) dentro de Configuración >
    Productos; combos no existen todavía. Ver `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **31 dic 2026: toppings y opciones** (grupos como Extras o Tamaño, con precio; se eligen al pedir y salen en
    Cocina, los papeles y la carta QR; sin descontar inventario). Ver `docs/historial-mejoras.md`. **Falta que el dueño
    lo pruebe.**
  - **26 dic 2026: formatos de comanda, precuenta y ticket con más detalle** (casillas por grupo, grande/negrita por
    sección, vista previa por tipo de pedido, IGV opcional, total en letras). Ver `docs/historial-mejoras.md`. **Falta
    que el dueño lo pruebe.**
  - **26 dic 2026: soporte desde la consola** ("Entrar como soporte", con historial), dirección y RUC de cada
    restaurante en la consola, y **login sin el campo "Restaurante"**. Ver `docs/historial-mejoras.md`. **Falta que el
    dueño lo pruebe.**
  - **26 dic 2026: modo oscuro** en `app-cliente` (menú lateral) y `app-plataforma` (arriba). Ver
    `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **25 dic 2026: Compras más sencilla:** tabla de compras y deudas con "Registrar pago", y "Registrar compra" en una
    pantalla de dos columnas con descuento, IGV, nota de venta y rubro del proveedor. Ver `docs/historial-mejoras.md`.
    **Falta que el dueño lo pruebe.**
  - **25 dic 2026: Informes por categorías**, con 12 informes (cada uno con su página y su CSV): se agregaron
    propinas, descuentos, anuladas, margen, canales, kardex, cierres de caja y ventas por mozo. Ver
    `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **25 dic 2026: el personaje Yuzito animado** en Mesas, Para llevar y Delivery (con filtros en el mapa, botón
    "Cobrar" y lluvia de billetes al cobrar) y **Configuración en tres grupos** con buscador. Solo `app-cliente`. Ver
    `docs/historial-mejoras.md`. **Falta que el dueño lo pruebe.**
  - **25 dic 2026: precuenta, comandas por área y formatos de impresión.** Mesas en 3 fases (libre, en atención en
    ciruela, por cobrar en jade), precuenta tras enviar la comanda, comandas que salen solas en la PC con impresora
    ("Impresora de este equipo"), reimpresión, áreas (Cocina, Bar…) y Configuración de comanda, precuenta y ticket con
    logo. Después, la cuenta quedó ordenada (un solo botón principal) y se puede apagar la impresión automática de la
    comanda. Ver `docs/historial-mejoras.md`. **El dueño ya la está probando en su PC; falta una impresora térmica.**
  - **18 dic 2026: recuperar la contraseña por correo** ("¿Olvidaste tu contraseña?" en el login: llega un código de 6
    números al correo **confirmado** y recién ahí se elige la nueva) y **confirmar el correo** de cada cuenta con un
    código (Configuración > Seguridad). Al cambiar una contraseña se cierran las otras sesiones de esa persona. Ver
    "Recuperar la contraseña por correo" en `docs/historial-mejoras.md`. **Para que funcione en el servidor hay que configurar el correo
    (SMTP) en el `.env`.**
  - **18 dic 2026: respaldos de la base** (`scripts/`): uno diario, cifrado, en el servidor (7 días) y en DigitalOcean
    Spaces (30 días), con aviso de Healthchecks.io y una prueba de restauración automática cada mes. Probado aquí con un
    Spaces y un Healthchecks simulados. Ver "Respaldos de la base" en `docs/historial-mejoras.md` y `docs/respaldos.md`.
  - **18 dic 2026: el SUPERADMIN cambia su contraseña** en Consola > Mi cuenta (pide la actual; sus otras sesiones de
    la consola se cierran al instante). Ver "Cambiar la contraseña del SUPERADMIN" en `docs/historial-mejoras.md`.
  - **18 dic 2026: se construyeron y se probaron de verdad las imágenes de Docker** (los 5 contenedores juntos, desde una
    base vacía). Aparecieron 2 errores del despliegue y se arreglaron (`Caddyfile` y `docker-compose.yml`); ver "Prueba
    de las imágenes de Docker" en `docs/despliegue.md`. También quedó cómo se crea **el primer SUPERADMIN en producción**: desde el
    `.env` del servidor (decisión del dueño).
  - **17 dic 2026: menú "Ventas"** (Mesas, Para llevar y Reservas en un solo grupo del menú, con la página Resumen
    "Puntos de venta"). **El dueño lo probó en su PC el 18 dic 2026 y funciona.**
  - **11 dic 2026:** Mejora 12 (varias sucursales; en su PC el dueño entró a su sucursal "Frankie Ruíz" y usó "Cambiar
    de sucursal"), Mejora 11 (métricas del negocio YUZU en la consola), Mejora 10 (editar planes; el dueño la probó en
    su PC y de ahí salieron los arreglos del idioma, el menú lateral y los cobros ya cancelados en Culqi), Mejora 9 (QR
    y códigos de respaldo del 2FA), Mejora 8 (proveedores y compras), Mejora 7 (carta digital con QR) y Mejora 6
    (reservas de mesas).
  - **10 dic 2026:** Mejora 5 (pantallas en tiempo real), Mejora 4 (para llevar y delivery), Mejora 3 (clientes
    frecuentes, más el arreglo del mapa de mesas que se quedaba cargando), Mejora 2 (dividir la cuenta, mover y juntar
    mesas) y Mejora 1 (descuentos y propinas). Con esto quedaron hechas **las 12 mejoras elegidas**.
  - **6 dic 2026:** el código listo para desplegar en un VPS propio (Docker Compose + Caddy). El despliegue en sí no se
    hizo.
  - **27 nov 2026 y antes:** exportar informes a CSV, límite de intentos de login y 2FA, cookie httpOnly para la sesión,
    avisos de vencimiento por correo y Culqi (cobro con 3D Secure, webhook y cobro automático, **probado de verdad** con
    tarjetas de prueba y un túnel ngrok), más las primeras pruebas automáticas (JUnit y Testcontainers).
- **En pausa por decisión del dueño:**
  - El despliegue en DigitalOcean: crear el Droplet y poner los DNS en Namecheap. Los pasos están en
    "Preparar el despliegue", en `docs/despliegue.md`.
  - La facturación electrónica SUNAT (el envío). Hay boletas y facturas internas, sin validez tributaria.
- **Falta probar o hacer a mano (no se pudo hacer aquí):**
  - Lo que dice "No probado" en cada mejora (`docs/historial-mejoras.md`). Lo más importante:
    - escanear con un celular de verdad los QR de la carta (necesita YUZU en internet: en la PC apuntan a `localhost`)
      y el QR del 2FA;
    - el sonido y la vibración de los avisos en celulares reales;
    - la comanda, la precuenta y el ticket en una impresora térmica real, y la impresión sin preguntar de Chrome en
      Windows (una PC de cocina aparte solo funcionará cuando YUZU esté en internet);
    - las sucursales en internet, con HTTPS y los subdominios reales.
  - Culqi:
    - confirmar que llega el aviso de **cobro exitoso** (`subscription.update.succeeded`), que en la prueba nunca
      llegó;
    - antes de producción, crear los 3 webhooks en el CulqiPanel de producción apuntando a
      `https://api.yuzusato.com/api/pagos/culqi/webhook`.
  - Recuperar la contraseña: configurar el correo saliente (SMTP) en el `.env` del servidor y probar que los códigos
    llegan a una bandeja de verdad (aquí se usó Mailpit, un servidor de correo de prueba) y no caen en spam.
  - Respaldos: probarlos contra el **Spaces y el Healthchecks.io de verdad** (aquí se simularon) al dejarlos andando
    en el servidor (`docs/respaldos.md`).
  - La primera vez que se corra `docker compose up -d --build` en el servidor, revisarlo juntos. Aquí ya se construyó y
    se probó todo (18 dic 2026); lo que solo se verá en el servidor es el certificado real de Let's Encrypt (aquí se usó
    una autoridad local) y el DNS.
- **Dejado fuera a propósito** (se puede hacer si el dueño lo pide):
  - volver sucursales dos restaurantes que ya existían por separado, separar una sucursal de su grupo y pasar stock de
    una sucursal a otra;
  - clientes frecuentes con carné de extranjería (hoy solo DNI);
  - que los tiempos de las reservas (1 hora antes en el mapa, 15 minutos de tolerancia, 2 horas entre reservas de una
    mesa) se puedan configurar por restaurante;
  - los avisos en vivo con varios servidores (hoy sirven con uno solo, como el Droplet planeado).
- **Siguiente paso:** lo decide el dueño (ver "Pendientes propuestos" al final).

## Detalle en `docs/`

El detalle de todo lo que se hizo se movió tal cual a estos archivos (24 dic 2026). Se leen solo cuando la tarea lo
necesita.

| Archivo | Qué hay |
|---|---|
| `docs/historial-mejoras.md` | Lo hecho desde el 10 dic, de lo más nuevo a lo más viejo: recuperar la contraseña, respaldos, contraseña del SUPERADMIN, menú "Ventas" y las Mejoras 12 a 1 (decisiones del dueño, qué se probó, qué no y los archivos tocados). |
| `docs/despliegue.md` | El despliegue en un VPS propio: la prueba de las imágenes de Docker (18 dic) y la preparación (6 dic), con los pasos en DigitalOcean y Namecheap. |
| `docs/culqi.md` | Culqi: 3D Secure, webhook y cobro automático (lo que su documentación no dice bien y lo que se confirmó con tarjetas de prueba). |
| `docs/modulos-anteriores.md` | Lo hecho hasta el 27 nov: exportar a CSV, límite de intentos y 2FA, cookie httpOnly, avisos de vencimiento por correo y las primeras pruebas automáticas. |
| `docs/respaldos.md` | Guía para el servidor: dejar andando los respaldos de la base, revisarlos y volver a un respaldo en una emergencia. |
| `docs/mapas.md` | Mapas del delivery: qué funciona sin clave y cómo poner la clave de Google. |

**Regla:** al terminar un módulo, su detalle (decisiones del dueño, qué se verificó, qué no y los archivos tocados) va
arriba de todo en el archivo de `docs/` que le toque (o en uno nuevo, agregado a esta tabla). En `CLAUDE.md` solo se
actualiza el "Resumen rápido" de "Estado actual".

## Cómo correrlo

- Backend: `cd backend`, `mvn clean compile`, y arrancar con el perfil `local`. **Ojo:** `mvn` se corre
  **dentro de la carpeta `backend`** (si se corre en la carpeta principal del repo dice "there is no POM in this
  directory"). Después de cada `git pull` que traiga cambios del backend hay que volver a compilar y reiniciarlo. En el log debe aparecer
  `now at version vN` con la última migración. Necesita MySQL 8 corriendo en Docker.
- **El restaurante se abre por su dirección con subdominio** (`http://demo.localhost:4200`,
  `http://frankie.localhost:4200`); en `localhost:4200` a secas no se puede iniciar sesión.
- Frontends: `ng serve` dentro de `app-cliente` (4200) y de `app-plataforma` (4300). Si un `git pull` cambió el
  `package.json` (por ejemplo, la librería de QR de la Mejora 7 en `app-cliente` y de la Mejora 9 en `app-plataforma`),
  antes corre `npm install` en esa carpeta.
- Las claves (Culqi, contraseña de MySQL, secreto del JWT) están en `backend/src/main/resources/application-local.properties`.
  **Ese archivo no se sube nunca.** Nunca pidas ni escribas claves o contraseñas en el chat ni en el código.

## Reglas del backend (no romperlas)

- El restaurante **siempre sale del token** (`SesionActual.restauranteId()`), jamás de lo que mande el cliente.
  Toda consulta filtra por restaurante; un dato de otro restaurante responde 404.
- Sucursales (Mejora 12): los clientes frecuentes y el programa de puntos se buscan con
  `Sucursales.cuentaClientes(restauranteId)` (la principal del grupo), y el usuario de la sesión con
  `usuarios.findByIdAndRestauranteId(SesionActual.usuarioId(), SesionActual.usuarioRestauranteId())` (el dueño puede
  estar en otra sucursal). Todo lo demás (caja, mesas, carta, inventario…) sigue siendo de cada sucursal.
- `spring.jpa.hibernate.ddl-auto=none`: cualquier cambio de base de datos va en una **migración Flyway nueva**
  (`V46__...`). Nunca se edita una migración ya aplicada.
- Costos de insumos: solo los ve el administrador (`/api/inventario/costos`); `InsumoDto` no los lleva. El costo que
  vale sale de `CostosInsumoService` (lo más nuevo entre la ficha y la última entrada con precio); recetas y margen usan
  el costo real, con merma.
- Precio según el día: para cobrar o mostrar el precio de un producto se usa `ReglasPrecio.hoy(producto)` (hora de
  Lima), nunca `producto.getPrecio()` a secas. `ProductoDto.precio` ya es el de hoy; los 7 van en `preciosDia`.
- Comprobantes: boleta, factura y nota de crédito se guardan en `comprobantes` y **no se envían a SUNAT**. Nunca
  mostrarlos como aceptados ni quitar el aviso "sin validez tributaria" mientras no haya conexión real.
- Pagos de suscripción: **nunca se borran**. Los anulados (`pagos.anulado_en`) no cuentan como ingreso ni como haber
  pagado. Solo se corrige o anula el último pago registrado a mano; los de Culqi no. Todo cambio a mano desde la consola
  se anota en `cambios_consola`.
- Toppings: `pedido_items.precio_unitario` **ya incluye** las opciones elegidas y `pedido_items.opciones` es la copia de
  lo elegido; no se recalcula desde la carta (solo al cambiar opciones de algo sin enviar).
- Soporte: cada restaurante puede tener una cuenta escondida (`usuarios.soporte`). Toda consulta que **liste o cuente
  usuarios** debe excluirla (`...AndSoporteFalse`).
- Sesiones: el token (de la consola y de los restaurantes) lleva la versión de la contraseña (`cv`), y
  `SesionConsolaInterceptor` / `SesionUsuarioInterceptor` la revisan en cada petición contra la base. Para cambiar una
  contraseña de un restaurante, usar `CodigosCorreoService.cambiarClave` (sube la versión y avisa por correo). En las
  pruebas, un token tiene que ser de un usuario o administrador que exista de verdad (si no, 401).
- Errores como `{"mensaje": "..."}` con `ManejadorErrores`. Los mensajes van en español y dicen qué hacer.
- Fechas: `LocalDateTime` en UTC con `Tiempo.ahora()` / `Tiempo.iso()`. Lima es UTC-5: el frontend convierte al mostrar.
- Permisos en `config/SecurityConfig.java`: gana la **primera** regla que coincide, así que las reglas específicas
  van antes que las generales. Roles: `SUPERADMIN`, `ADMIN`, `CAJERO`, `MOZO`, `COCINA`.
- La lógica con reglas va en clases pequeñas y probables (`Reglas*`, `Calculos*`), separadas de los servicios.
- Las ventas anuladas nunca reutilizan el número de ticket y no suman en totales, cierre de caja ni informes.

## Reglas del frontend

- Angular standalone con signals, `@if` / `@for`, `<dialog>` para ventanas, `output()` para eventos.
- app-cliente: cada pedido al backend lleva `X-Yuzu-Sucursal` (lo pone `auth.interceptor`; cada sucursal tiene su propia
  cookie de sesión). Un `fetch`/`EventSource` hecho a mano tiene que mandarlo también (la conexión en vivo usa
  `?sucursal=`).
- Helpers de formato en `core/formato.ts` (`soles`, `hora`, `fechaHora`, `ticketNumero`, ...). Variables CSS:
  `--yuzu`, `--hoja`, `--hoja-suave`, `--texto`, `--texto-suave`, `--borde`, `--error`.
- **Los colores y detalles de CSS los ajusta el dueño a mano en VS Code.** Para cambios de lógica no reescribas los
  `.css` que ya existen; los estilos nuevos van en un archivo aparte (ejemplo: `caja-anulaciones.css`, `caja-ticket.css`).
- **Modo oscuro:** cada color en un `.css` (o en `styles:` de un `.ts`) se escribe `var(--noche-ROL, colorClaro)`; la
  paleta oscura está en `src/tema-oscuro.css` de cada app. Sobre amarillo, la letra usa `var(--texto-fijo)`.
- Cada pantalla se revisa en computadora y en celular (los mozos usan el celular).

## Cómo trabajar con el dueño

- Avanza módulo por módulo, y al final di qué archivos existentes se modificaron.
- Sé honesto con lo que no se pudo compilar o probar. Si no ejecutaste algo, dilo.
- Antes de dar un módulo por terminado: `mvn clean compile` (y pruebas), `ng build` o `ng serve` sin errores.
- El ticket de venta es **interno**: no es un comprobante electrónico de SUNAT (la boleta y la factura de YUZU, todavía
  tampoco).
- Al terminar un cambio, responde siempre en este orden y en lenguaje simple (el dueño no es experto en servidores):
  1. Qué pasaba o qué se hizo, por cada captura o pedido: la causa y el arreglo en pocas líneas.
  2. Cómo probarlo, paso a paso. "Paso 0: actualizar", con los comandos exactos: `git pull`; si cambió el backend,
     detenerlo, `cd backend`, `mvn clean compile` y arrancarlo de nuevo; Ctrl + F5 en las páginas abiertas;
     `npm install` solo si cambió un `package.json`. Luego los pasos de prueba numerados, cada uno con lo que debe verse
     en pantalla.
  3. Qué hacer si sale distinto: pedir una captura y la línea del log, aclarando que no contiene claves.
  4. Archivos nuevos o modificados, agrupados por `backend/`, `app-cliente/` y `app-plataforma/`.
  5. Qué no se pudo probar, y confirmar que `CLAUDE.md` quedó actualizado (el detalle va a `docs/` y aquí solo el
     resumen rápido).

## Pendientes propuestos (el dueño decide el orden)

**En pausa (decisión del dueño, 10 dic 2026):** facturación electrónica SUNAT (tu RUC hoy solo está
afiliado a recibos por honorarios) y el despliegue en DigitalOcean (el código ya quedó listo; el Droplet
no se llegó a crear, ver "Estado actual" arriba). El dominio yuzusato.com ya está comprado.

**Mejoras elegidas por el dueño para el aplicativo** (orden propuesto, el dueño puede cambiarlo):

1. ~~Descuentos y propinas al cobrar.~~ **Hecho (10 dic 2026).**
2. ~~Dividir cuenta, mover un pedido a otra mesa y juntar mesas.~~ **Hecho (10 dic 2026).**
3. ~~Clientes frecuentes (datos, historial de consumo, puntos).~~ **Hecho (10 dic 2026).**
4. ~~Pedidos para llevar y delivery (sin mesa).~~ **Hecho (10 dic 2026).**
5. ~~Pantallas en tiempo real (cocina, mozos y caja se actualizan solas).~~ **Hecho (10 dic 2026).**
6. ~~Reservas de mesas.~~ **Hecho (11 dic 2026).**
7. ~~Carta digital con QR para los comensales.~~ **Hecho (11 dic 2026).**
8. ~~Proveedores y compras (deudas, el stock sube al recibir).~~ **Hecho (11 dic 2026).**
9. ~~QR para activar el 2FA.~~ **Hecho (11 dic 2026)**, con códigos de respaldo y quitar el 2FA desde la consola.
10. ~~Editar planes desde la consola de plataforma.~~ **Hecho (11 dic 2026).**
11. ~~Métricas del negocio YUZU en la consola (ingresos, activos, altas y bajas).~~ **Hecho (11 dic 2026).**
12. ~~Varias sucursales (cada sucursal paga su plan; mismo dueño, informes juntos).~~ **Hecho (11 dic 2026).**

Pedido aparte del dueño: ~~menú "Ventas" con los puntos de venta juntos y un resumen~~ **Hecho (17 dic 2026) y probado
por el dueño en su PC (18 dic 2026).**

**Ideas chicas que salieron de la prueba de Docker (18 dic 2026), por si el dueño las quiere:** ~~que el SUPERADMIN
pueda cambiar su propia contraseña desde "Mi cuenta"~~ **Hecho (18 dic 2026)**, y ~~el script del `mysqldump` diario a
DigitalOcean Spaces con su prueba de restauración~~ **Hecho (18 dic 2026)**.

## Sincronización entre módulos (backend + frontends)

- **Impacto cruzado obligatorio:** Siempre que agregues o modifiques un endpoint, DTO, campo, estado o regla de negocio en `backend/`, revisa de inmediato cómo afecta a `app-cliente/` y `app-plataforma/` y actualiza ambos frontends en el mismo turno si consumen esa funcionalidad.
- **Un módulo funcional = los 3 proyectos:** "Avanzar módulo por módulo" significa completar toda la funcionalidad de punta a punta (`backend/` + `app-cliente/` + `app-plataforma/`), nunca dejar el backend listo y los frontends pendientes para después salvo que el dueño lo pida.
- **Contratos sincronizados:** Mantén alineados los tipos/interfaces TypeScript en `app-cliente` y `app-plataforma` con los DTOs y respuestas de error (`{"mensaje": "..."}`) del `backend`.
- **Verificación conjunta antes de cerrar:** Antes de dar por terminada cualquier tarea que toque más de una carpeta, ejecuta y reporta el estado de compilación de los 3 proyectos:
  - `backend/`: `mvn clean compile` (y pruebas si aplica)
  - `app-cliente/`: `ng build`
  - `app-plataforma/`: `ng build`
- **Resumen ordenado por carpeta:** Al finalizar, lista los archivos modificados o creados agrupados por `backend/`, `app-cliente/` y `app-plataforma/`.
