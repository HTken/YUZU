# Módulos anteriores (hasta el 27 nov 2026)

> Se movió tal cual desde `CLAUDE.md` el 24 dic 2026 (estaba dentro de "Estado actual"). Cuando el texto dice
> "arriba", "abajo", "más abajo" o "el resumen", se refiere a cómo estaba en `CLAUDE.md`.
> "Antes de este módulo" (la última parte) se refiere al módulo de Culqi, que ahora está en `docs/culqi.md`.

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

**Ya hecho después (Mejora 9, 11 dic 2026):** el código QR para escanear (en vez de copiar el secreto a mano), los
códigos de respaldo y quitar el 2FA desde la consola. Ver la Mejora 9 arriba.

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
- Siguiente paso: las 12 mejoras elegidas y el menú "Ventas" están hechos (el menú, probado por el dueño en su PC el
  18 dic 2026). El dueño decide lo que sigue (en pausa: el despliegue en DigitalOcean y la facturación electrónica
  SUNAT), ver "Pendientes propuestos" abajo.
