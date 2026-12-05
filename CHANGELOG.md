# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/). Cada entrada enlaza su ADR cuando hubo una decisión de arquitectura.

## [Sin publicar]

### Corregido
- **CORS permite `DELETE`:** el navegador no podía cancelar un cambio de plan programado (`DELETE /api/pagos/cambio-plan`, R54) porque el preflight solo aceptaba `GET`, `POST`, `PUT` y `PATCH`. Lo encontró la prueba de punta a punta de la F5.
- **B11 · `Retry-After` visible para el front:** CORS expone la cabecera, que el navegador ocultaba en las respuestas a otro origen. Sin ella, el front no podía mostrar la cuenta regresiva de un 429.

### Agregado
- **B16.1 · Cotizar un cambio de plan (R54):** `POST /api/pagos/cambio-plan/cotizar` dice cuánto se cobra hoy (precio, crédito y monto) o desde cuándo aplica, sin cobrar. El front lo muestra antes de confirmar y no repite la fórmula del prorrateo.
- **B16 · Renovación automática, cambio de medio y cambio de plan (R52 a R55):** job diario a las 06:00 que renueva con la fuente guardada el último día pagado y reintenta los días 1, 3 y 5 de gracia, sin correr la fecha de corte y sin cobrar dos veces (índices únicos parciales). `PUT /api/pagos/medio` cambia el medio y, en gracia, cobra de inmediato. `POST /api/pagos/suscripcion/reanudar`. `POST /api/pagos/cambio-plan`: subir cobra el plan nuevo menos lo no usado y empieza hoy; bajar se programa para el final del periodo (`DELETE` lo cancela). `/api/salon` agrega `enGracia`, `proximoCobro`, `planSiguiente` y `periodoSiguiente`; los cobros, `origen` e `intento`. `POST /api/admin/pagos/jobs` corre los jobs a mano. Migración V4.
- **B15 · Cobro con Wompi y prueba gratis (R48 a R51):** contratar Solo o Equipo con tarjeta o Nequi (la tarjeta se tokeniza en el navegador), webhook con checksum, consulta de respaldo que le pregunta a Wompi por un cobro pendiente, historial de cobros, cancelar la renovación, prueba gratis de Equipo por 14 días (una por salón, sin tarjeta, 200 respuestas de IA) y tarea diaria que pasa a Gratis los planes vencidos. Migración V3.
- **B14 · Planes Gratis, Solo y Equipo (R45, R46):** precios en pesos en la configuración (Solo 39.900 y Equipo 79.900 al mes; el anual cuesta 10 meses), `GET /api/publico/planes`, `periodo` y `vigenteHasta` en el salón `chatIa` en el catálogo público y `PUT /api/admin/salones/{id}/plan` para asignar un plan a mano en pruebas, el piloto o soporte (R47). La IA queda solo en los planes pagos, con un cupo de uso justo que se renueva el 1 de cada mes ([ADR-0013](docs/adr/0013-planes-propios-y-wompi.md)).
- **B13 · Editar los datos del salón (R44):** `PUT /api/salon` cambia nombre, ciudad, dirección y teléfono. El slug se conserva para no romper los enlaces públicos.
- **B12 · Editar y desactivar estilistas (R43):** `PUT /api/estilistas/{id}` cambia nombre, servicios, estado y, si viene, la contraseña. No se puede desactivar a quien tiene citas pendientes o confirmadas por terminar (409). Desactivar o cambiar la contraseña cierra todas sus sesiones. La respuesta de estilistas agrega `servicioIds`.
- **B7 · Cualquier estilista (R40):** `estilistaId` opcional en la disponibilidad y al agendar. Sin él, la disponibilidad une las horas de todos los estilistas que ofrecen el servicio y la reserva asigna al libre con menos citas ese día.
- **B9 · Horario en el catálogo público (R42):** `GET /api/publico/salones/{slug}` agrega `horaApertura`, `horaCierre` y `abreDomingos`, para que la web bloquee días y horas cerradas sin interpretar el texto.

### Cambiado
- **B14 · Límite de estilistas (R9):** ahora solo lo tiene el plan Solo (1 activo); Gratis y Equipo no tienen límite. Los salones PRO pasan a Equipo con 30 días de plan pagado (migración V2).
- **B12 · Cupo del plan GRATIS (R9):** cuenta solo estilistas activos, así que desactivar a uno libera su cupo.
- **B8 · Tono de tú (R41):** mensajes de error, de pago y el mensaje seguro del chatbot pasan a tú; los prompts del chatbot y del recordatorio piden tutear.

### Eliminado
- **B14 · Stripe:** se retiran la integración, la dependencia `stripe-java`, la tabla `eventos_stripe`, la columna `stripe_suscripcion_id` y los paquetes de créditos. El cobro pasa a Wompi en el B15.

### Documentación
- Documentación completa del proyecto: `docs/` (arquitectura, seguridad, base de datos, configuración, integraciones, operación), ADRs, `CONTRIBUTING.md`, y `SPEC.md` y `AGENTS.md` versionados.

## [1.1.0] · 2026-11-20 · Endurecimiento para producción

Tanda B0–B6, basada en una revisión de seguridad completa del backend (ver [`docs/seguridad.md`](docs/seguridad.md#revisión-de-seguridad-noviembre-2026)).

### Agregado
- **B0 · CI:** GitHub Actions corre `./mvnw verify` en cada PR y en `main`; Dependabot semanal para Maven, GitHub Actions y Docker; plantilla de PR. `main` protegida con un ruleset ([ADR-0011](docs/adr/0011-github-flow-con-ci-obligatorio.md)).
- **B2 · CORS:** orígenes permitidos por la variable `CORS_ORIGENES`, validados al arrancar (sin comodines, solo `https://` o `http://localhost`).
- **B3 · Sesiones:** refresh token aleatorio en cookie `httpOnly` (`SameSite=Strict`, `Path=/api/auth`), guardado como hash SHA-256, con rotación, detección de reuso y ventana de gracia de 10 s. Endpoints `POST /api/auth/refresh` y `POST /api/auth/logout`. Limpieza diaria de sesiones vencidas ([ADR-0005](docs/adr/0005-jwt-corto-y-refresh-token-en-cookie.md)).
- **B4 · Rate limit:** Bucket4j en memoria por IP, por correo (login) y por salón (chat y reservas). Responde 429 con `Retry-After` ([ADR-0006](docs/adr/0006-rate-limit-en-memoria-con-bucket4j.md)).
- **B5 · Migraciones:** Flyway con `V1__esquema_inicial.sql` (índices para las consultas de agenda, constraints con nombre y checks de negocio). `compose.yaml` con PostgreSQL 17 para desarrollo ([ADR-0003](docs/adr/0003-postgresql-en-todos-los-entornos.md), [ADR-0004](docs/adr/0004-migraciones-con-flyway-y-validate.md)).

### Cambiado
- **B1 · Configuración segura por defecto:** `JWT_SECRETO` es obligatorio en todos los entornos y se rechazan placeholders sin resolver. Nuevo perfil `prod`: Swagger apagado, sin valores por defecto para la base de datos ni la URL pública, y errores sin detalles internos ([ADR-0008](docs/adr/0008-configuracion-segura-por-defecto.md)).
- **B3:** el access token pasa de 480 a **15 minutos**. El login deja de ser transacción de solo lectura.
- **B4:** `server.forward-headers-strategy` pasa de `framework` a `native`, porque `framework` dejaba falsificar la IP del cliente ([ADR-0007](docs/adr/0007-ip-real-con-forward-headers-native.md)).
- **B5:** MySQL reemplazado por PostgreSQL en local y en CI. `ddl-auto` pasa de `update` a `validate`.
- **B6 · Contenedor:** corre con el usuario sin privilegios `10001`, el `.jar` es de solo lectura y la JVM termina ante un `OutOfMemoryError` ([ADR-0012](docs/adr/0012-contenedor-sin-root.md)).

### Seguridad
- Corregido: secreto JWT con valor por defecto público en el repositorio (crítico).
- Corregido: el chat público permitía agotar los créditos de IA de cualquier salón.
- Corregido: login y registro sin límite de intentos.
- Corregido: IP del cliente falsificable mediante `X-Forwarded-For`.

## [1.0.0] · 2026-11-19 · Entrega del curso

Proyecto final de los módulos 4 y 5 de *Java AI Engineer* (Dev Senior Code), calificado con 5.0/5.0.

### Agregado
- Registro de salones y login con JWT; roles DUENO, ESTILISTA y ADMIN; aislamiento multi-inquilino.
- Catálogo de servicios, estilistas, clientes y agenda con reglas de horario, cruces y transiciones de estado.
- Reserva pública y disponibilidad calculada en Java.
- Recordatorios y chatbot con IA (Gemini con respaldo), créditos atómicos y filtro anti-promesas.
- Pagos con Stripe: plan PRO, paquete de créditos y webhook firmado e idempotente.
- Swagger, colección de Postman con pruebas y despliegue en Render con Supabase.
