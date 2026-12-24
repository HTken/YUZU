# Despliegue en un VPS propio (DigitalOcean)

> Se movió tal cual desde `CLAUDE.md` el 24 dic 2026 (estaba dentro de "Estado actual"). Cuando el texto dice
> "arriba", "abajo", "más abajo" o "el resumen", se refiere a cómo estaba en `CLAUDE.md`.
> Primero la prueba de las imágenes de Docker (18 dic 2026) y después la preparación del 6 dic 2026, con los
> pasos en DigitalOcean y Namecheap. Los respaldos de la base están en `docs/respaldos.md`.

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
