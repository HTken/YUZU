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

Módulos hechos: planes y vencimientos, Culqi (cobro manual, 3D Secure y cobro automático por suscripción),
avisos de vencimiento por correo, cookie httpOnly para la sesión (en vez de guardar el token en el
navegador), límite de intentos de login y 2FA opcional (ADMIN y SUPERADMIN), exportar informes a CSV,
preparar el código para desplegar (Railway + dominio propio, ver abajo), usuarios, productos, mesas,
pedidos, caja, cocina, inventario, recetas, informes, anulación de ventas cobradas, ticket de venta y datos
del negocio.
Migraciones Flyway: `V2` a `V17` (la última es `V17__seguridad_login.sql`; este módulo no necesitó una
nueva).
Dominio real comprado en Namecheap: **yuzusato.com** (`api.yuzusato.com` = backend, `yuzusato.com` y
`*.yuzusato.com` = app-cliente por restaurante, `plataforma.yuzusato.com` = app-plataforma).

## Estado actual

Última sesión (6 dic 2026): preparar el código para desplegar en Railway (ver justo abajo; **el despliegue
en sí todavía no se hizo** — faltan los pasos manuales tuyos en Railway y Namecheap, ver la guía). Antes de
esto (27 nov 2026): exportar informes a CSV, límite de intentos de login y 2FA, cookie httpOnly para la
sesión, avisos de vencimiento por correo, y antes de eso: cobro
recurrente + webhook + 3D Secure de Culqi, **probado de verdad** con tarjetas de prueba y un túnel ngrok
hacia tu backend local (antes de esto se verificó que todo compilaba y se agregaron las primeras pruebas
automáticas reales, ver más abajo).

**Preparar el despliegue (Railway + yuzusato.com)**

Decidiste (de SUNAT por ahora no se habló más: tu RUC solo está afiliado a recibos por honorarios, ni
boleta ni factura — eso lo resuelves tú directamente en SUNAT cuando corresponda, antes de retomar ese
módulo): alojar en **Railway** (recomendado por confiable y con poco mantenimiento manual: despliega solo
con cada `git push`, MySQL administrado con sus propios backups, HTTPS automático) y ya compraste el
dominio **yuzusato.com** en Namecheap.

Lo que se hizo en el código, para que ya pueda desplegarse (nada de esto cambia cómo corres Yuzu en tu PC):

- **Backend**: `server.port` ahora lee la variable de entorno `PORT` (Railway asigna uno distinto cada
  vez; en tu PC sigue siendo 8080 porque no la tienes puesta). El CORS (qué orígenes puede llamar a la
  API) ahora sale de `yuzu.cors.origenes` (una lista separada por comas) en vez de estar fijo en el
  código; el valor por defecto sigue siendo el de desarrollo (`localhost:4200`, `localhost:4300`), así que
  en tu PC no cambia nada — en Railway se pone `https://yuzusato.com,https://*.yuzusato.com` (el segundo
  cubre cualquier subdominio: el de cada restaurante y el de plataforma).
- **Los 2 frontends**: Angular ya trae un mecanismo para esto (`environment.ts` para desarrollo,
  `environment.prod.ts` para producción) que no se estaba usando — ahora sí. `ng serve` (lo que usas en tu
  PC) sigue leyendo `localhost` sin que hagas nada; `ng build` (lo que va a correr Railway) ahora arma el
  archivo con `https://api.yuzusato.com` como `API_URL` (y `yuzusato.com` como `DOMINIO_BASE` en
  app-cliente) ya metido adentro, confirmado revisando el archivo compilado de verdad, no solo
  asumiéndolo.

**Verificado de verdad:** `mvn clean test` (109 pruebas en verde), `ng build` de los 2 frontends — y en
este caso además se revisó el contenido real de los archivos compilados para confirmar que `yuzusato.com`
queda adentro (no solo que compila).

**Lo que falta — son pasos tuyos, en Railway y en Namecheap, que yo no puedo hacer por ti** (necesitan tu
cuenta y tus decisiones de pago):

1. **En Railway, crear 4 "servicios" dentro de tu proyecto** (desde el mismo repo de GitHub):
   - Uno para `backend/` — en "Settings" de ese servicio, pon **Root Directory** = `backend`. Railway
     detecta solo que es Maven/Java y lo arma.
   - Uno para `app-cliente/` — Root Directory = `app-cliente`, y en "Settings" pon como comando de
     arranque (Start Command): `npx serve -s dist/app-cliente/browser -l $PORT`.
   - Uno para `app-plataforma/` — igual, Root Directory = `app-plataforma`, Start Command:
     `npx serve -s dist/app-plataforma/browser -l $PORT`.
   - Un servicio de **MySQL** (Railway lo ofrece como plantilla de un clic, "Add MySQL" o parecido).
2. **Variables de entorno del servicio backend** (Settings > Variables). Los nombres exactos, sin que yo
   sepa ni escriba los valores reales:
   - `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`: Railway te deja
     "referenciar" las del servicio MySQL (su propio autocompletado te las sugiere, normalmente
     `MYSQLHOST`, `MYSQLPORT`, `MYSQLDATABASE`, `MYSQLUSER`, `MYSQLPASSWORD`); la URL queda como
     `jdbc:mysql://<host>:<puerto>/<base>?serverTimezone=UTC`.
   - `YUZU_JWT_SECRET`: un secreto largo tuyo, distinto del que usas en tu PC (nunca el mismo).
   - `YUZU_CORS_ORIGENES` = `https://yuzusato.com,https://*.yuzusato.com`
   - `YUZU_CULQI_PUBLIC_KEY`, `YUZU_CULQI_SECRET_KEY`: las de tu cuenta de Culqi (de prueba por ahora;
     cuando tengas producción de Culqi, las cambias aquí).
   - Si quieres que los avisos de vencimiento manden correo de verdad: `SPRING_MAIL_HOST`,
     `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH=true`,
     `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true`, `YUZU_CORREO_REMITENTE`.
   - **No pongas `SPRING_PROFILES_ACTIVE=local`** — ese perfil crea un restaurante y un superadmin de
     prueba con claves débiles (`DatosDemo`), pensado solo para tu PC. Déjalo vacío en Railway.
3. **Dominios personalizados en Railway** (cada servicio tiene su sección "Networking" o "Domains"):
   - Backend → `api.yuzusato.com`
   - app-cliente → `yuzusato.com` **y** `*.yuzusato.com` (los dos: el segundo son los subdominios de cada
     restaurante)
   - app-plataforma → `plataforma.yuzusato.com`
   - Railway te va a mostrar, para cada uno, un registro DNS exacto que agregar (normalmente un CNAME).
4. **En Namecheap, en el DNS de yuzusato.com, agregar esos registros CNAME** que Railway te mostró — uno
   por cada dominio del punto 3 (incluido el de `*` para los subdominios). Namecheap tarda de minutos a un
   par de horas en propagarlos.
5. **Una vez propagado:** entra a `https://yuzusato.com` (o `https://demo.yuzusato.com`) y a
   `https://plataforma.yuzusato.com`, confirma que cargan y que el login funciona (con la cookie httpOnly:
   si no ves la pantalla de login o el login no te deja entrar, lo primero a revisar es que las 3 URLs
   queden todas en HTTPS — la cookie no se guarda si alguna quedó en `http://`).
6. **Pendiente ya anotado desde el módulo de Culqi:** en el CulqiPanel de producción, crear los 3 webhooks
   apuntando a `https://api.yuzusato.com/api/pagos/culqi/webhook` (ya no hace falta ngrok).

Archivos modificados — `backend/`: `application.properties` (puerto), `config/SecurityConfig.java` (CORS).
`app-cliente/`: nuevos `src/environments/environment.ts` y `environment.prod.ts`, modificados
`angular.json` y `core/config.ts`. `app-plataforma/`: igual.

**Exportar informes a CSV**

En **Informes** (app-cliente), ahora hay un botón **"Exportar CSV"** junto al resumen de ventas y otro
junto a Insumos. Todo se arma en el navegador, a partir de los datos que ya están en pantalla — no se tocó
el backend para nada de esto (ni un endpoint, ni un DTO nuevo):

- **"Exportar CSV" de ventas**: un solo archivo con el resumen, las ventas por día, cómo pagaron y los
  productos vendidos (todos los productos del periodo, no solo los primeros 10 que se ven en pantalla).
- **"Exportar CSV" de insumos**: consumo, mermas, entradas, compras y faltante de cada insumo del periodo.

Las funciones que arman el CSV (`csvVentas`, `csvInsumos`, `descargarCsv`) quedaron en
`core/informes.api.ts`, junto a los otros helpers puros que ya vivían ahí (`dinero`, `anchoBarra`,
`ordenarProductos`...). El archivo lleva un BOM al inicio para que Excel detecte bien los acentos y la "ñ"
al abrirlo.

**Probado de verdad en un navegador, no solo compilado:** se armó un backend y una base de datos de
prueba aparte (temporales, nada de esto se subió ni toca tu base real), se inició sesión como el
administrador demo, se creó un producto y una mesa, se cobró una venta real, y se descargaron los dos
archivos CSV desde Informes — se confirmó que ambos traen los datos correctos y con el formato esperado.

Archivos nuevos o modificados — `app-cliente/`: nuevo `pages/informes/informes-csv.css`; modificados
`core/informes.api.ts`, `pages/informes/informes.ts`, `pages/informes/informes.html`. `backend/` y
`app-plataforma/`: sin cambios (se confirmó que ambos siguen compilando igual).

**Límite de intentos de login y 2FA**

Dos cosas separadas, pedidas juntas como un solo módulo:

- **Límite de intentos:** aplica a **todos** los roles (restaurantes y la consola de plataforma). Tras
  `yuzu.seguridad.max-intentos` intentos fallidos seguidos (5 por defecto, cuenta también un código de
  2FA incorrecto) la cuenta queda bloqueada `yuzu.seguridad.minutos-bloqueo` minutos (15 por defecto); un
  login correcto pone el contador en cero. El mensaje de error avisa cuántos minutos faltan.
- **2FA (verificación en dos pasos) con app autenticadora (TOTP)**, las decisiones las tomó el dueño:
  - Método: app autenticadora (Google Authenticator, Authy, etc.), no por correo — no depende de tener
    SMTP configurado.
  - Alcance: solo **ADMIN** (por restaurante) y **SUPERADMIN** (plataforma). Mozo, cajero y cocina
    siguen entrando solo con usuario y clave, sin fricción extra en el celular del local.
  - Obligatoriedad: **opcional** — cada quien lo activa para su propia cuenta en Configuración > Seguridad
    (app-cliente) o Mi cuenta (app-plataforma). Nadie queda bloqueado de su cuenta sin querer.

Cómo quedó, por partes:

- **TOTP implementado a mano** (`auth/Totp.java`, sin librerías externas): HMAC-SHA1 + truncamiento
  dinámico tal como dice el estándar (RFC 6238 / RFC 4226), Base32 para mostrar y guardar el secreto, y una
  ventana de ±30 segundos para tolerar que el reloj del celular no esté exacto. Se probó contra los
  **valores oficiales de ejemplo del estándar** (RFC 4226, anexo D) para confirmar que el cálculo es
  exactamente el correcto, no solo "parece funcionar".
- **Activar el 2FA es en dos pasos** para no arriesgarte a quedar bloqueado: `POST /iniciar` genera un
  secreto nuevo (todavía no se guarda), lo muestra como texto para copiarlo a mano en la app (no hay
  lector de código QR todavía, ver "Pendiente" abajo), y recién cuando escribes un código válido de esa
  app (`POST /activar`) se guarda de verdad. `POST /desactivar` lo apaga sin pedir nada más (es tu propia
  cuenta).
- **El login ahora puede devolver dos respuestas** en `POST /api/auth/login` (y el de plataforma):
  `{"requiere2fa": true}` sin cookie todavía, o `{"requiere2fa": false, "sesion": {...}}` con la cookie ya
  puesta — el mismo request se vuelve a mandar con `codigoTotp` relleno para completar el segundo paso.
  Nunca se usó un estado a medias en el servidor: cada intento vuelve a mandar usuario y clave completos.
- `V17__seguridad_login.sql`: agrega `intentos_fallidos`, `bloqueado_hasta` y `totp_secret` (null = 2FA
  desactivado) a `usuarios` y a `administradores_plataforma`.

**Verificado de verdad:** `mvn clean test` (109 pruebas, todas en verde — 12 nuevas: 6 de
`ReglasIntentosLoginTest` y 6 de `TotpTest`, estas últimas confirmadas contra los vectores oficiales del
estándar), `ng build` de los 2 frontends sin errores. **Y además, probado en la vida real por el dueño en
su PC:** activó el 2FA con una app autenticadora de verdad (escribiendo el secreto a mano) y confirmó que
el login lo pide y lo acepta; también probó fallar la clave varias veces seguidas y confirmó que la cuenta
queda bloqueada con el aviso de minutos correspondiente. Las dos partes del módulo quedan confirmadas de
punta a punta, no solo por pruebas automáticas.

**Pendiente, si lo quieres más adelante:** mostrar un código QR para escanear en vez de copiar el secreto a
mano (hoy funciona, pero es menos cómodo); se evitó a propósito para no agregar una librería nueva sin
necesidad.

Archivos nuevos o modificados — `backend/`: nueva migración `V17__seguridad_login.sql`; nuevos
`auth/ReglasIntentosLogin.java`, `auth/Totp.java`, `auth/LoginResultado.java`, `auth/LoginRespuestaDto.java`,
`auth/TotpEstadoDto.java`, `auth/TotpSetupDto.java`, `auth/TotpActivarRequest.java`,
`usuario/DosFactoresService.java`, `usuario/DosFactoresController.java`,
`plataforma/PlataformaLoginResultado.java`, `plataforma/PlataformaLoginRespuestaDto.java`,
`plataforma/PlataformaDosFactoresService.java`, `plataforma/PlataformaDosFactoresController.java`;
modificados `usuario/Usuario.java`, `plataforma/AdministradorPlataforma.java`, `auth/LoginRequest.java`,
`auth/AuthService.java`, `auth/AuthController.java`, `plataforma/PlataformaLoginRequest.java`,
`plataforma/PlataformaAuthService.java`, `plataforma/PlataformaAuthController.java`. `app-cliente/`: nuevos
`core/dos-factores.api.ts`, `pages/configuracion/seguridad/*`, `pages/login/login-2fa.css`; modificados
`core/auth.service.ts`, `pages/login/login.ts`, `pages/login/login.html`, `app.routes.ts`,
`pages/configuracion/configuracion.ts`. `app-plataforma/`: nuevos `core/dos-factores.api.ts`,
`pages/cuenta/*`, `pages/login/login-2fa.css`, `pages/shell/shell-cuenta.css`; modificados
`core/auth.service.ts`, `pages/login/login.ts`, `pages/login/login.html`, `app.routes.ts`,
`pages/shell/shell.ts`, `pages/shell/shell.html`.

**Cookie httpOnly para la sesión**

Antes, el token (JWT) quedaba guardado en `localStorage` del navegador — accesible desde JavaScript, así
que un ataque de XSS (inyectar JS en la página) podría robarlo. Ahora el token viaja en una **cookie
httpOnly**: el navegador la manda sola en cada pedido, pero ningún script (ni siquiera el de Yuzu) puede
leerla. `localStorage` solo guarda datos sin importancia para mostrar en pantalla (nombre, rol, restaurante),
nunca el token.

Cómo quedó, por partes:

- **Backend**: `AuthController` y `PlataformaAuthController` ya no devuelven el token en el cuerpo de la
  respuesta del login (ahora devuelven `SesionDto`/`PlataformaSesionDto`, sin token); lo ponen en una
  cookie httpOnly (`CookieAuth`, una por tipo de sesión: `yuzu_token` para restaurantes,
  `yuzu_plataforma_token` para la consola de plataforma, para que no se mezclen si tienes las dos pestañas
  abiertas). Se agregó `POST /api/auth/logout` y `POST /api/plataforma/auth/logout`, que es lo único que
  puede borrar esa cookie (JavaScript no puede). `SecurityConfig` ahora lee el token de la cookie primero
  (`CookieBearerTokenResolver`); si no hay cookie, sigue aceptando el encabezado `Authorization` de siempre
  (lo siguen usando las pruebas automatizadas y cualquier llamada directa a la API).
- **Un hallazgo importante, probado con un navegador de verdad (no supuesto)**: app-cliente usa subdominios
  por restaurante (`demo.localhost:4200`), y Chrome trata eso como un **sitio distinto** de donde corre el
  backend (`localhost:8080`). Con `SameSite=Lax` (lo normal) la cookie **no viajaba** entre ellos — se
  probó armando un servidor mínimo y confirmando con Playwright que la cookie no llegaba. La solución fue
  `SameSite=None; Secure`, que si funciona entre sitios distintos (confirmado con la misma prueba) y
  también funciona sobre `http://` en localhost porque Chrome lo trata como seguro. **Importante para
  cuando despliegues** (módulo pendiente "Preparar el despliegue"): `Secure` exige HTTPS de verdad fuera de
  localhost — si backend y frontends no quedan ambos por HTTPS, el navegador no va a guardar la cookie y
  nadie va a poder iniciar sesión.
- **Frontend (los 2 apps)**: `AuthService` ya no guarda el token, solo datos para mostrar (nombre, rol,
  restaurante, cuándo vence según el propio navegador). Todas las peticiones al backend ahora van con
  `withCredentials: true` (así el navegador manda la cookie). `logout()` ahora llama al backend para que
  borre la cookie, y recién después limpia lo local y vuelve al login.
- Se aprovechó para borrar el campo `tipo` ("Bearer") de `LoginResponse`/`PlataformaLoginResponse`: ya no
  lo usaba nadie (el "Bearer" que importa ahora es interno, del lado del servidor).

**Verificado de verdad:** `mvn clean test` (97 pruebas, todas en verde — incluida
`AislamientoEntreRestaurantesTest`, que confirma que el encabezado `Authorization` sigue funcionando para
pruebas), `ng build` de los 2 frontends sin errores. **No se alcanzó a probar en el navegador real del
dueño** (solo en el sandbox con Playwright, para el hallazgo de `SameSite`): falta que confirmes en tu PC
que el login, el logout y el cambio de pestaña entre `localhost:4200` o `demo.localhost:4200` y
`localhost:4300` siguen funcionando igual que antes.

Archivos nuevos o modificados — `backend/`: nuevos `config/CookieAuth.java` y
`config/CookieBearerTokenResolver.java`, `auth/SesionDto.java` y
`plataforma/PlataformaSesionDto.java`; modificados `config/SecurityConfig.java`, `auth/AuthController.java`,
`auth/AuthService.java`, `auth/LoginResponse.java`, `plataforma/PlataformaAuthController.java`,
`plataforma/PlataformaAuthService.java`, `plataforma/PlataformaLoginResponse.java`. `app-cliente/` y
`app-plataforma/`: `core/auth.service.ts` y `core/auth.interceptor.ts` en ambos.

**Avisos de vencimiento por correo**

Cuando se "revisa vencimientos" (botón en app-plataforma, o se puede llamar por cron/tarea programada),
además de pasar restaurantes a "en gracia" o "suspendido" como ya hacía, ahora también manda un correo al
o a los administradores del restaurante (rol `ADMIN`, activos, con correo registrado) en tres casos:

- El plan **todavía está activo** pero vence en `yuzu.suscripcion.dias-aviso` días (3 por defecto) — no
  cambia de estado, solo avisa.
- El restaurante **acaba de pasar a "en gracia"** (venció, pero todavía puede pagar).
- El restaurante **acaba de ser suspendido** (se acabó la gracia).

Lógica nueva: `ReglasAvisoVencimiento` (clase de reglas, probada con JUnit: construye el asunto y el cuerpo
del correo en español para cada uno de los 3 casos, con singular/plural de "día"/"días") y
`AvisoVencimientoService` (busca los administradores con correo del restaurante y los manda por
`JavaMailSender`). `SuscripcionService.procesarVencimientos()` ahora también devuelve cuántos restaurantes
fueron avisados (`ResultadoVencimientosDto.avisados`), y `app-plataforma` lo muestra en el mensaje de
"Revisar vencimientos".

**No se necesitó envío de correo real para probar esto**: si no configuras un servidor de correo, el
backend simplemente no manda nada y deja un aviso en el log (`WARN`), sin fallar — así que "Revisar
vencimientos" sigue funcionando igual aunque no tengas correo configurado. Para mandar correos de verdad en
tu PC, agrega en tu `application-local.properties` (que nunca se sube) algo como:

```properties
spring.mail.host=smtp.tu-proveedor.com
spring.mail.port=587
spring.mail.username=tu-correo@tudominio.com
spring.mail.password=tu-clave-o-token-de-aplicacion
spring.mail.properties.mail.smtp.auth=true
spring.mail.properties.mail.smtp.starttls.enable=true
yuzu.correo.remitente=no-responder@tudominio.com
```

(Cualquier proveedor SMTP sirve — Gmail con una "contraseña de aplicación", un dominio propio, etc. Nunca
pongas esas claves en el chat ni en el código, solo en ese archivo.)

Se agregaron 4 pruebas JUnit nuevas (`ReglasAvisoVencimientoTest`, las 4 en verde) y se confirmó
`mvn clean test` (97 pruebas en total, todas en verde), `ng build` de `app-plataforma` y `ng build` de
`app-cliente` (este último no se tocó, solo se confirmó que sigue compilando).

Archivos nuevos o modificados — `backend/`: `pom.xml` (dependencia `spring-boot-starter-mail`),
`RestauranteRepository.java`, `UsuarioRepository.java`, `SuscripcionService.java`,
`ResultadoVencimientosDto.java`, y nuevos `ReglasAvisoVencimiento.java` y `AvisoVencimientoService.java`
(paquete `suscripcion`), más `ReglasAvisoVencimientoTest.java`. `app-plataforma/`: `plataforma.api.ts`
(campo `avisados`) y `restaurantes.ts` (mensaje de la revisión). `app-cliente/`: sin cambios.

**Culqi: 3D Secure, webhook y cobro automático**

Se escribió siguiendo la documentación oficial de Culqi (se creó un entorno nuevo, "yuzu-culqi-docs", con
acceso a `docs.culqi.com` y `apidocs.culqi.com`, porque antes el entorno no tenía internet) y después se
probó en vivo contra la cuenta de prueba real del dueño. En el camino aparecieron varias cosas que la
documentación de Culqi no dice bien, y se fueron arreglando una por una:

- El HTTP 200 vs 201 de un cargo está al revés en dos páginas de su documentación (se usó lo que dice el
  spec formal: **201 = éxito, 200 = necesita 3DS**, confirmado con pruebas reales).
- El objeto de la tarjeta viene en el campo `source`, no `token` como dice su guía de integración.
- Crear un Cliente en Culqi exige dirección, ciudad, país y teléfono (no solo nombre y correo); se usan
  los de Configuración > Datos del negocio, con un aviso si el restaurante no los completó.
- **`GET /v2/events/{id}` (consultar un evento) no funciona en el entorno de prueba** ("No existe el
  evento que intentas consultar"), así que no sirve como verificación. El webhook se rediseñó para no
  depender de eso: el tipo de evento se toma del propio webhook, pero antes de registrar cualquier cobro
  siempre se vuelve a consultar la **suscripción real** en la API (eso sí funciona) — sigue sin confiarse
  en el cuerpo del webhook para nada que implique dinero.
- El panel de Culqi, al crear un webhook de suscripciones, solo deja elegir las acciones "creation",
  "update" o "cancel" (no existe "charge" como dice la documentación): un cobro mensual dispara
  `subscription.update.succeeded`, no `subscription.charge.succeeded`. Se aceptan ambos nombres por si acaso.
- El campo `data` del webhook no llega como objeto: llega como texto JSON anidado en
  `data.message.object.subsId`, un formato que Culqi tampoco documenta.

**Qué quedó confirmado de verdad, probando con tarjetas de prueba + ngrok:**

- ✅ Pago manual con tarjeta + 3D Secure (código de verificación del banco) de principio a fin: pago
  recibido, plan renovado.
- ✅ Activar el cobro automático guardando una tarjeta (usa las tarjetas de "Compras exitosas" de Culqi,
  por ejemplo `4111 1111 1111 1111`; **no** las de "Casos de autenticación 3DS": esas fuerzan un 3DS que
  un cobro automático, al no tener a nadie delante de la pantalla, nunca puede completar, así que el cobro
  queda rechazado).
- ✅ El webhook llega al backend y, para `subscription.cancel.succeeded`, se procesa de punta a punta
  (confirmado con logs reales: el aviso llega, se verifica la suscripción, se marca inactiva).
- ⚠️ **No confirmado todavía:** el aviso de **cobro exitoso** (`subscription.update.succeeded`). Se
  esperó más de 20 minutos después de un cobro real y exitoso, y el "Historial" de webhooks de Culqi
  nunca mostró ese evento (solo mostraba las cancelaciones, que sí llegan casi al instante). El código
  que lo procesaría es el mismo que ya se probó con la cancelación, así que debería funcionar igual, pero
  falta la confirmación real — puede ser que el entorno de prueba de Culqi no mande ese aviso en
  particular, o que tarde mucho más de lo esperado. Para retomarlo: repetir la prueba con ngrok (ver
  "Cómo correrlo" abajo) y, si vuelve a no llegar nada, confirmarlo recién cuando haya producción.
- **Cómo funciona el cobro automático (para que quede claro):** al activarlo, Culqi cobra **de
  inmediato** (no espera a que venza tu plan actual) y repite ese cobro cada mes, en esa misma fecha —
  es un ciclo propio de Culqi, aparte del vencimiento que maneja Yuzu. Cuando el webhook de un cobro
  exitoso le llega al backend, Yuzu **suma un mes al vencimiento que ya tenías** (nunca se pierden los
  días ya pagados).
- **Pendiente de hacer a mano, tuyo, antes de producción:** en el CulqiPanel de producción (no solo el de
  prueba), sección Eventos → Webhooks, crear los mismos 3 webhooks (`subscription.update.succeeded`,
  `subscription.update.failed`, `subscription.cancel.succeeded`) apuntando a la URL pública real de tu
  backend (no a ngrok, eso es solo para probar en tu PC).

**Antes de este módulo (compilación y pruebas automáticas):**

- `mvn clean compile` en `backend/`, y `ng build` en `app-cliente/` y `app-plataforma/`, sin errores
  (`app-cliente` tiene advertencias de presupuesto de CSS en algunas pantallas, no son errores y no se
  tocó ningún `.css` existente).
- **Pruebas JUnit en `backend/`** (89 pruebas, `mvn test` en verde):
  - Sin base de datos, para la lógica de las clases `Reglas*`/`Calculos*`: `ReglasAnulacionTest` y
    `ReglasTicketTest` (caja), `ReglasStockTest` (inventario), `ReglasNegocioTest` (negocio, incluye el
    cálculo del dígito verificador del RUC), `CalculosInformeTest` (informes), `ReglasCulqiSuscripcionTest`
    y `RespuestaCulqiTest` (pago).
  - `AislamientoEntreRestaurantesTest` (paquete `multiempresa`): levanta un MySQL 8 real con
    **Testcontainers**, corre las migraciones de Flyway de verdad, crea dos restaurantes con una
    categoría y un producto del mismo nombre, y comprueba por HTTP (con tokens JWT reales, uno por
    restaurante) que el restaurante B no ve el producto del restaurante A en su lista y que si intenta
    modificarlo (`PUT`) recibe 404 "Producto no encontrado". Se confirmó que la prueba detecta el problema
    de verdad: se rompió a propósito el filtro por restaurante en `CatalogoService`, la prueba falló, y
    se restauró el código original.
  - Se agregó Testcontainers al `pom.xml` (`spring-boot-testcontainers`, `testcontainers-junit-jupiter`,
    `testcontainers-mysql`), y la prueba de humo `YuzuBackendApplicationTests` (que ya existía) ahora
    también usa un MySQL de Testcontainers en vez de depender de tu MySQL local y de
    `application-local.properties`.
  - **Para correr `mvn test` hace falta Docker corriendo** (el mismo Docker Desktop que ya usas para
    MySQL): las pruebas bajan una imagen `mysql:8.0` aparte y la usan solo para probar, sin tocar tu
    base de datos real.
- Sigue pendiente: probar el ticket de venta en una impresora térmica real.
- Siguiente paso: falta elegir el próximo módulo (ver "Pendientes propuestos" abajo).

## Cómo correrlo

- Backend: `cd backend`, `mvn clean compile`, y arrancar con el perfil `local`. En el log debe aparecer
  `now at version vN` con la última migración. Necesita MySQL 8 corriendo en Docker.
- Frontends: `ng serve` dentro de `app-cliente` (4200) y de `app-plataforma` (4300).
- Las claves (Culqi, contraseña de MySQL, secreto del JWT) están en `backend/src/main/resources/application-local.properties`.
  **Ese archivo no se sube nunca.** Nunca pidas ni escribas claves o contraseñas en el chat ni en el código.

## Reglas del backend (no romperlas)

- El restaurante **siempre sale del token** (`SesionActual.restauranteId()`), jamás de lo que mande el cliente.
  Toda consulta filtra por restaurante; un dato de otro restaurante responde 404.
- `spring.jpa.hibernate.ddl-auto=none`: cualquier cambio de base de datos va en una **migración Flyway nueva**
  (`V18__...`). Nunca se edita una migración ya aplicada.
- Errores como `{"mensaje": "..."}` con `ManejadorErrores`. Los mensajes van en español y dicen qué hacer.
- Fechas: `LocalDateTime` en UTC con `Tiempo.ahora()` / `Tiempo.iso()`. Lima es UTC-5: el frontend convierte al mostrar.
- Permisos en `config/SecurityConfig.java`: gana la **primera** regla que coincide, así que las reglas específicas
  van antes que las generales. Roles: `SUPERADMIN`, `ADMIN`, `CAJERO`, `MOZO`, `COCINA`.
- La lógica con reglas va en clases pequeñas y probables (`Reglas*`, `Calculos*`), separadas de los servicios.
- Las ventas anuladas nunca reutilizan el número de ticket y no suman en totales, cierre de caja ni informes.

## Reglas del frontend

- Angular standalone con signals, `@if` / `@for`, `<dialog>` para ventanas, `output()` para eventos.
- Helpers de formato en `core/formato.ts` (`soles`, `hora`, `fechaHora`, `ticketNumero`, ...). Variables CSS:
  `--yuzu`, `--hoja`, `--hoja-suave`, `--texto`, `--texto-suave`, `--borde`, `--error`.
- **Los colores y detalles de CSS los ajusta el dueño a mano en VS Code.** Para cambios de lógica no reescribas los
  `.css` que ya existen; los estilos nuevos van en un archivo aparte (ejemplo: `caja-anulaciones.css`, `caja-ticket.css`).
- Cada pantalla se revisa en computadora y en celular (los mozos usan el celular).

## Cómo trabajar con el dueño

- Avanza módulo por módulo, y al final di qué archivos existentes se modificaron.
- Sé honesto con lo que no se pudo compilar o probar. Si no ejecutaste algo, dilo.
- Antes de dar un módulo por terminado: `mvn clean compile` (y pruebas), `ng build` o `ng serve` sin errores.
- El ticket de venta es **interno**: no es un comprobante electrónico de SUNAT.

## Pendientes propuestos (el dueño decide el orden)

Facturación electrónica SUNAT (pendiente de que resuelvas tu situación en SUNAT: tu RUC hoy solo está
afiliado a recibos por honorarios), terminar el despliegue en Railway (el código ya quedó listo; faltan
los pasos tuyos en Railway y Namecheap, ver "Estado actual" arriba).

## Sincronización entre módulos (backend + frontends)

- **Impacto cruzado obligatorio:** Siempre que agregues o modifiques un endpoint, DTO, campo, estado o regla de negocio en `backend/`, revisa de inmediato cómo afecta a `app-cliente/` y `app-plataforma/` y actualiza ambos frontends en el mismo turno si consumen esa funcionalidad.
- **Un módulo funcional = los 3 proyectos:** "Avanzar módulo por módulo" significa completar toda la funcionalidad de punta a punta (`backend/` + `app-cliente/` + `app-plataforma/`), nunca dejar el backend listo y los frontends pendientes para después salvo que el dueño lo pida.
- **Contratos sincronizados:** Mantén alineados los tipos/interfaces TypeScript en `app-cliente` y `app-plataforma` con los DTOs y respuestas de error (`{"mensaje": "..."}`) del `backend`.
- **Verificación conjunta antes de cerrar:** Antes de dar por terminada cualquier tarea que toque más de una carpeta, ejecuta y reporta el estado de compilación de los 3 proyectos:
  - `backend/`: `mvn clean compile` (y pruebas si aplica)
  - `app-cliente/`: `ng build`
  - `app-plataforma/`: `ng build`
- **Resumen ordenado por carpeta:** Al finalizar, lista los archivos modificados o creados agrupados por `backend/`, `app-cliente/` y `app-plataforma/`.
