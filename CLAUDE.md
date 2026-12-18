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
resumen), preparar el código para desplegar en un VPS propio con Docker (ver abajo), usuarios, productos, mesas,
pedidos, caja, cocina, inventario, recetas, informes, anulación de ventas cobradas, ticket de venta y datos
del negocio.
Migraciones Flyway: `V2` a `V31` (la última es `V31__recuperar_clave.sql`; la próxima será `V32__...`).
Dominio real comprado en Namecheap: **yuzusato.com** (`api.yuzusato.com` = backend, `yuzusato.com` y
`*.yuzusato.com` = app-cliente por restaurante, `plataforma.yuzusato.com` = app-plataforma).

## Estado actual

**Resumen rápido (al 18 dic 2026).** El detalle de cada cosa está más abajo, de lo más nuevo a lo más viejo.

- **Dónde está el código:** todo está subido a GitHub en la rama `claude/elegant-wozniak-5ybgi6`. Migraciones `V2` a
  `V31` (la próxima, `V32`). `mvn clean test`: 325 pruebas en verde. `ng build` de los 2 frontends sin errores.
- **Hecho:**
  - **18 dic 2026: recuperar la contraseña por correo** ("¿Olvidaste tu contraseña?" en el login: llega un código de 6
    números al correo **confirmado** y recién ahí se elige la nueva) y **confirmar el correo** de cada cuenta con un
    código (Configuración > Seguridad). Al cambiar una contraseña se cierran las otras sesiones de esa persona. Ver
    "Recuperar la contraseña por correo" más abajo. **Para que funcione en el servidor hay que configurar el correo
    (SMTP) en el `.env`.**
  - **18 dic 2026: respaldos de la base** (`scripts/`): uno diario, cifrado, en el servidor (7 días) y en DigitalOcean
    Spaces (30 días), con aviso de Healthchecks.io y una prueba de restauración automática cada mes. Probado aquí con un
    Spaces y un Healthchecks simulados. Ver "Respaldos de la base" más abajo y `docs/respaldos.md`.
  - **18 dic 2026: el SUPERADMIN cambia su contraseña** en Consola > Mi cuenta (pide la actual; sus otras sesiones de
    la consola se cierran al instante). Ver "Cambiar la contraseña del SUPERADMIN" más abajo.
  - **18 dic 2026: se construyeron y se probaron de verdad las imágenes de Docker** (los 5 contenedores juntos, desde una
    base vacía). Aparecieron 2 errores del despliegue y se arreglaron (`Caddyfile` y `docker-compose.yml`); ver "Prueba
    de las imágenes de Docker" más abajo. También quedó cómo se crea **el primer SUPERADMIN en producción**: desde el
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
  - El despliegue en DigitalOcean: crear el Droplet y poner los DNS en Namecheap. Los pasos están más abajo, en
    "Preparar el despliegue".
  - La facturación electrónica SUNAT.
- **Falta probar o hacer a mano (no se pudo hacer aquí):**
  - Lo que dice "No probado" en cada mejora. Lo más importante:
    - escanear con un celular de verdad los QR de la carta (necesita YUZU en internet: en la PC apuntan a `localhost`)
      y el QR del 2FA;
    - el sonido y la vibración de los avisos en celulares reales;
    - el ticket en una impresora térmica real;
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

**Prueba de las imágenes de Docker (18 dic 2026)**

El despliegue en DigitalOcean sigue en pausa (el Droplet no se creó). Ese día se acordó, para cuando se retome:
Ubuntu 24.04, Basic 4 GB / 2 vCPU en NYC3 (o ATL1 si el panel la ofrece), MySQL dentro del Droplet (gestionado más
adelante, cuando haya varios restaurantes pagando), backups diarios del Droplet + un `mysqldump` diario subido a
DigitalOcean Spaces (30 días) con una prueba de restauración al montar y una vez al mes, Cloud Firewall solo con 22, 80
y 443, usuario sin root, SSH solo con llave, actualizaciones automáticas de seguridad y alerta de facturación en
US$ 45 (lo esperado: unos US$ 36 al mes). El primer paso pendiente es crear la llave SSH en la PC del dueño.

Lo que se hizo: se construyeron las 3 imágenes con los `Dockerfile` reales (backend en 45 s; los 2 frontends con
`ng build` de producción, con las mismas advertencias de tamaño de CSS de siempre) y se levantaron los 5 contenedores
con el `docker-compose.yml` real y una base vacía. Para este entorno de pruebas hubo que agregarle, **solo en una copia
fuera del repo**, el certificado y el proxy de salida a internet del entorno en la etapa de compilación, y
`local_certs` al `Caddyfile` (certificados de una autoridad local, porque aquí no se puede pedir uno a Let's Encrypt).
Los archivos del repo no llevan nada de eso.

- **Error 1 (grave, arreglado): `api.yuzusato.com` y `plataforma.yuzusato.com` se quedaban sin HTTPS.** Con el sitio
  comodín `*.yuzusato.com`, Caddy (2.11.9, la que baja `caddy:2-alpine`) ya no saca certificados propios para los
  subdominios que el comodín cubre; los mandaba al bloque "on-demand", el backend respondía que `api` no es un
  restaurante y la conexión se cortaba. La validación del 6 dic (`caddy validate`) solo revisaba la sintaxis y no lo
  podía ver. Arreglo: el bloque de los restaurantes ahora es `https://` (cualquier otro nombre) en vez de
  `*.yuzusato.com`. Probado: `api`, `plataforma` y `yuzusato.com` sacan su certificado al arrancar; el de un restaurante
  que existe (`prueba.yuzusato.com`) se saca la primera vez que se entra; uno que no existe no recibe certificado.
- **Error 2 (arreglado): el backend fallaba al arrancar la primera vez** ("Communications link failure"), porque MySQL
  todavía estaba creando la base; Docker lo reiniciaba solo y a la segunda funcionaba. Ahora MySQL tiene un
  `healthcheck` y el backend espera a que esté listo: desde una base vacía arrancó sin ningún reinicio y migró hasta V29.
- **Probado y funciona a través de Caddy:** HTTP pasa a HTTPS solo; las rutas de Angular al refrescar
  (`/restaurantes`, `/mesas`) no dan 404; los frontends apuntan a `https://api.yuzusato.com` (no a `localhost`); CORS
  y login desde `https://prueba.yuzusato.com` con la cookie `yuzu_token_prueba` (`Secure; HttpOnly; SameSite=None`) y
  `/api/me` con esa cookie; login de la consola desde `https://plataforma.yuzusato.com`; la conexión en vivo (`/api/eventos`)
  recibió el aviso de un cambio al instante; MySQL no publica ningún puerto (el 3306 rechaza conexiones desde fuera);
  los datos siguen ahí después de apagar y prender los contenedores. Memoria usada: unos 830 MB los 5 juntos (el
  Droplet de 4 GB alcanza de sobra).
- **Normal, no es un error:** después de reiniciar el servidor, los subdominios de restaurante tardan unos 10 segundos
  en tener HTTPS (lo que tarda el backend en arrancar y responderle a Caddy).
- **Encontrado en la prueba y resuelto: el primer SUPERADMIN en producción.** El `superadmin` y el "Restaurante Demo"
  de `DatosDemo` solo se crean con el perfil `local`; en producción la base quedaba **sin ningún administrador de la
  consola** y nadie podía entrar a `plataforma.yuzusato.com` ni crear restaurantes. Decisión del dueño: **crearlo desde
  el `.env`**.
  - En el `.env` del servidor: `YUZU_SUPERADMIN_USUARIO` (3 a 60 caracteres, sin espacios ni tildes),
    `YUZU_SUPERADMIN_CLAVE` (12 a 64 caracteres, sin espacios pegados al inicio o al final, que no contenga el usuario)
    y, opcional, `YUZU_SUPERADMIN_NOMBRE` (si no, "Administrador YUZU").
  - Al arrancar, el backend lo crea **solo si la consola todavía no tiene ningún administrador**. En los arranques
    siguientes esas líneas se ignoran: no crean otro ni cambian la clave (el log dice que se puede borrar la línea de
    la clave). Si faltan o están mal, el backend arranca igual y el log dice qué corregir. La clave nunca se escribe en
    el log.
  - Después de entrar por primera vez: activar el 2FA en "Mi cuenta" y **borrar `YUZU_SUPERADMIN_CLAVE` del `.env`**.
    Desde el mismo 18 dic el SUPERADMIN **ya puede cambiar su contraseña** en Mi cuenta (ver "Cambiar la contraseña del
    SUPERADMIN"): conviene hacerlo después del primer ingreso, así la que quedó escrita en el `.env` deja de servir.
  - **Comillas simples en el `.env`:** sin ellas, Docker Compose cambia lo que va después de un `$` y corta lo que va
    después de ` #` (probado: `Pr$ueba-Con-Dolar #2026` llegó como `Pr-Con-Dolar`, con solo un aviso "variable is not
    set" fácil de pasar por alto). Vale para todas las claves del `.env`. Se anotó en `.env.example`.
  - Backend: `plataforma/ReglasSuperadminInicial.java` (lógica pura: crear, ya hay administradores, faltan datos o
    datos que no sirven, con el mensaje de qué corregir) y `plataforma/SuperadminInicial.java` (al arrancar; propiedades
    `yuzu.superadmin.usuario`, `.clave` y `.nombre`, que en el servidor llegan como `YUZU_SUPERADMIN_*`).

**Verificado de verdad:** `mvn clean test` (**304 pruebas en verde**, 8 nuevas: `ReglasSuperadminInicialTest` (7) y
`SuperadminInicialTest` contra un MySQL 8 real con Testcontainers: lo crea con la clave cifrada, entra a la consola con
su cookie, y un segundo arranque con otros datos no crea otro ni le cambia la clave). **Con Docker de verdad** (imagen
del backend reconstruida, base vacía, `.env` con comillas simples y una clave con `$` y `#`): el log dijo "Se creó el
primer administrador de la consola de YUZU: dueno.yuzu"; entró a la consola por `https://api.yuzusato.com` con esa
clave (200) y con una equivocada no (401); la clave no aparece en ningún log; al reiniciar el backend dijo "La consola
ya tiene administradores…" y siguió habiendo uno solo. `ng build` de los 2 frontends: sin cambios, se compilaron dentro
de sus imágenes de Docker ese mismo día sin errores.

Archivos modificados o creados — raíz del repo: `Caddyfile`, `docker-compose.yml` (healthcheck y las 3 variables
`YUZU_SUPERADMIN_*`) y `.env.example` (las comillas simples y las 3 variables). `backend/`: nuevos
`plataforma/ReglasSuperadminInicial.java`, `plataforma/SuperadminInicial.java` y las pruebas
`ReglasSuperadminInicialTest` y `SuperadminInicialTest`; ningún archivo existente modificado. `app-cliente/` y
`app-plataforma/`: sin cambios.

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

**Preparar el despliegue en un VPS propio (Docker Compose + Caddy)**

Primero se probó con Railway (llegamos a tener el backend corriendo de verdad ahí, conectado a su MySQL,
con Flyway migrando las 17 tablas) pero cambiaste de opinión: tu empresa va a crecer y a tener muchos
clientes, y quieres control total de tus propios sistemas en vez de depender de los límites de un plan
(topamos con el límite de dominios personalizados del plan de prueba). **Se te avisó la contraparte real**:
control total también significa que ahora backups, parches de seguridad, certificados HTTPS y reinicios los
manejas tú (o yo contigo), ya no los hace una plataforma sola. Decidiste **DigitalOcean**, con esta
arquitectura en un solo servidor (Droplet):

- **Docker Compose** levanta 5 contenedores: `mysql`, `backend`, `app-cliente`, `app-plataforma` y
  **Caddy** (que hace de "portero": consigue el HTTPS solo, sin configurar nada a mano, y manda cada
  dominio al contenedor que le toca).
- **`backend/Dockerfile`**: compila el jar con Maven (en una imagen) y lo corre con solo el Java Runtime
  (en otra, más chica) — el `.jar` final no lleva Maven adentro.
- **`app-cliente/Dockerfile` y `app-plataforma/Dockerfile`**: compilan el Angular (`ng build`) y lo sirven
  con nginx; se agregó `nginx.conf` a cada uno para que las rutas de Angular (`/mesas`, `/informes`, etc.)
  no den 404 al refrescar la página.
- **Un hallazgo importante, investigado antes de escribir nada** (no asumido): el certificado HTTPS para
  `*.yuzusato.com` (el comodín, para que cada restaurante tenga su subdominio) normalmente necesita un
  plugin de Caddy que hable con la API de Namecheap — pero reportes reales de otros usuarios muestran que
  ese plugin específico falla o queda desactualizado seguido. En vez de depender de eso, se usa
  **"on-demand TLS"**: Caddy le pregunta al backend (`GET /api/dominios/verificar`, nuevo, público) si el
  subdominio es de un restaurante que existe de verdad, y recién ahí pide su certificado — uno por uno, la
  primera vez que alguien entra a cada restaurante, sin ningún plugin externo ni credenciales de
  Namecheap. `api.yuzusato.com` y `plataforma.yuzusato.com` son dominios fijos (no comodín) y consiguen su
  certificado normal, sin nada especial.

**Verificado de verdad, no solo escrito:**
- `mvn clean test` (114 pruebas en verde — 5 nuevas de `ReglasDominioTest`), `ng build` de los 2 frontends.
- El `Caddyfile` se probó con el binario real de Caddy (`docker run caddy:2-alpine caddy validate`) — esto
  mismo encontró un error real (`on_demand_tls` ya no acepta `interval`/`burst` en la versión actual), que
  se corrigió antes de seguir, no se dejó pasar.
- El `docker-compose.yml` se validó con `docker compose config` (sintaxis y variables de entorno
  correctas).
- **Actualización 18 dic 2026:** ya se construyeron y se probaron las imágenes (ver "Prueba de las imágenes de Docker"
  arriba), y de ahí salieron 2 arreglos al `Caddyfile` y al `docker-compose.yml`. Lo que sigue es lo que decía el 6 dic.
- **Lo que NO se pudo probar aquí:** construir de verdad las imágenes de Docker del backend y los 2
  frontends (`docker build`) — el entorno donde corro no tiene salida libre a internet para bajar
  dependencias de Maven ni de npm dentro de un contenedor (sí para otras cosas, pero no para esto). No es
  un problema de tu VPS real, que sí va a tener internet normal — pero sí significa que la primera vez que
  corras `docker compose up -d --build` en tu servidor hay que revisarlo juntos por si aparece algo que no
  vimos aquí.

**Qué hacer con Railway, para que no te cobre nada:** entra al proyecto "percepción celebrada" →
Configuración del proyecto → **Delete Project** (borra los 3 servicios y el MySQL de una vez). Revisa
Cuenta → Billing: si no pusiste tarjeta, no hay nada que cancelar. No hace falta borrar la cuenta de
Railway completa.

**Pasos tuyos en DigitalOcean y Namecheap** (no los puedo hacer yo: son tu cuenta y tus decisiones de pago):

1. **Crear el Droplet**: Ubuntu 24.04 LTS, al menos 2 GB de RAM (con menos puede quedar muy justo para
   correr 5 contenedores a la vez), la región más cercana a Sudamérica que ofrezcan. Activa el
   **Cloud Firewall** de DigitalOcean (Networking → Firewalls) dejando entrar solo los puertos 22 (SSH),
   80 y 443.
2. **Conéctate por SSH** y entra como root (o con el usuario que hayas creado).
3. **Instala Docker**: `curl -fsSL https://get.docker.com | sh` (instalador oficial, incluye Docker
   Compose).
4. **Trae el código**: necesitas un token de GitHub para clonar (el repo no es público). En GitHub:
   Settings → Developer settings → Personal access tokens → Fine-grained tokens → crea uno de **solo
   lectura**, limitado solo al repo `HTken/YUZU`. Luego:
   ```
   git clone https://TU_TOKEN@github.com/HTken/YUZU.git
   cd YUZU
   ```
5. **Crea tu archivo de variables reales**: `cp .env.example .env` y después `nano .env` — rellena cada
   línea (contraseña de MySQL, tu `YUZU_JWT_SECRET` largo y random, tus claves de Culqi, el usuario y la clave del
   primer SUPERADMIN, `YUZU_SUPERADMIN_*`, y el correo saliente, `SPRING_MAIL_*`, para "Olvidé mi contraseña"), **cada valor entre comillas simples** (ver `.env.example`). Nunca me digas
   a mí estos valores ni los subas a GitHub (`.env` ya está en `.gitignore`).
6. **Levanta todo**: `docker compose up -d --build` (la primera vez tarda varios minutos, compila los 3
   proyectos). Revisa que los 5 contenedores queden "Up": `docker compose ps`. Si el backend no arranca,
   `docker compose logs backend --tail=80` para ver el error. En ese log debe salir "Se creó el primer administrador
   de la consola de YUZU".
7. **DNS en Namecheap** (Domain List → Manage → Advanced DNS de yuzusato.com): agrega **4 registros tipo
   A**, los 4 apuntando a la **misma IP** de tu Droplet (la ves en el panel de DigitalOcean):
   - `@` (el dominio solo, yuzusato.com)
   - `*` (todos los subdominios de restaurantes; en el `Caddyfile` los atiende el bloque `https://`)
   - `api`
   - `plataforma`
8. **Espera que propague** (minutos a un par de horas) y entra a `https://yuzusato.com` y
   `https://plataforma.yuzusato.com` — Caddy debería conseguir el candado solo, sin que hagas nada más. Entra a la
   consola con el SUPERADMIN del `.env`; en "Mi cuenta" **cambia la contraseña** y activa el 2FA; **borra
   `YUZU_SUPERADMIN_CLAVE` del `.env`** y
   crea tu primer restaurante; su subdominio (por ejemplo `https://frankie.yuzusato.com`) recibe el candado la primera
   vez que entras. (En producción no existe el "Restaurante Demo": ese solo está en tu PC.)
9. **Respaldos**: seguir `docs/respaldos.md` (crear el Space y su llave, el chequeo de Healthchecks.io, las variables
   del `.env`, probar a mano y `scripts/programar-respaldos.sh`). Activar también los **backups diarios del Droplet**
   en el panel de DigitalOcean.
10. **Pendiente ya anotado desde el módulo de Culqi:** en el CulqiPanel de producción, crear los 3 webhooks
   apuntando a `https://api.yuzusato.com/api/pagos/culqi/webhook`.

Archivos modificados o creados — `backend/`: `application.properties` (puerto), `config/SecurityConfig.java`
(CORS + nueva ruta pública), nuevos `Dockerfile`, `.dockerignore`, `restaurante/ReglasDominio.java`,
`restaurante/DominioController.java`, `ReglasDominioTest.java`. `app-cliente/` y `app-plataforma/`: nuevos
`src/environments/environment.ts` y `environment.prod.ts`, `Dockerfile`, `nginx.conf`, `.dockerignore`,
modificados `angular.json` y `core/config.ts`. Raíz del repo: nuevos `docker-compose.yml`, `Caddyfile`,
`.env.example`, y `.gitignore` actualizado.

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
- Siguiente paso: las 12 mejoras elegidas y el menú "Ventas" están hechos (el menú, probado por el dueño en su PC el
  18 dic 2026). El dueño decide lo que sigue (en pausa: el despliegue en DigitalOcean y la facturación electrónica
  SUNAT), ver "Pendientes propuestos" abajo.

## Cómo correrlo

- Backend: `cd backend`, `mvn clean compile`, y arrancar con el perfil `local`. **Ojo:** `mvn` se corre
  **dentro de la carpeta `backend`** (si se corre en la carpeta principal del repo dice "there is no POM in this
  directory"). Después de cada `git pull` que traiga cambios del backend hay que volver a compilar y reiniciarlo. En el log debe aparecer
  `now at version vN` con la última migración. Necesita MySQL 8 corriendo en Docker.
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
  (`V32__...`). Nunca se edita una migración ya aplicada.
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
- Cada pantalla se revisa en computadora y en celular (los mozos usan el celular).

## Cómo trabajar con el dueño

- Avanza módulo por módulo, y al final di qué archivos existentes se modificaron.
- Sé honesto con lo que no se pudo compilar o probar. Si no ejecutaste algo, dilo.
- Antes de dar un módulo por terminado: `mvn clean compile` (y pruebas), `ng build` o `ng serve` sin errores.
- El ticket de venta es **interno**: no es un comprobante electrónico de SUNAT.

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
