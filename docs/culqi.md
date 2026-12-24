# Culqi: 3D Secure, webhook y cobro automático

> Se movió tal cual desde `CLAUDE.md` el 24 dic 2026 (estaba dentro de "Estado actual"). Cuando el texto dice
> "arriba", "abajo", "más abajo" o "el resumen", se refiere a cómo estaba en `CLAUDE.md`.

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
