# SPEC · Sillón

Agenda inteligente para barberías y salones de belleza. Backend SaaS multi-inquilino en Java 17 + Spring Boot 4.1 y PostgreSQL.

Esta SPEC es la fuente de verdad del proyecto. Si el código y la SPEC no coinciden, se corrige el código o se discute la regla; nunca se ajusta un test para que pase.

---

## 1. Problema

Las barberías y salones en Colombia agendan por WhatsApp, en cuadernos o de memoria. Eso produce:

- Reservas perdidas mientras el dueño atiende.
- Citas cruzadas del mismo estilista.
- Sillas vacías porque el cliente olvidó la cita (esa hora no se recupera).
- Preguntas de precios y horarios sin respuesta fuera de horario.

## 2. Objetivo

Que cualquier salón se registre, configure horario, servicios y equipo, y desde ese momento:

1. Sus clientes reserven en línea viendo solo horarios realmente libres.
2. El sistema impida citas cruzadas o fuera de horario.
3. El dueño genere recordatorios con IA, con los datos exactos de la cita, listos para enviar por WhatsApp (una persona los aprueba y los envía).
4. Un asistente virtual responda precios y horarios y pase a una persona lo que no puede resolver.

## 3. Fuera de alcance

- Enviar mensajes reales por WhatsApp o correo.
- Recordatorios automáticos programados y reportes.
- Pagos del cliente final al salón a través de Sillón. El anticipo de una cita irá directo a la llave Bre-B del salón, sin pasar por Sillón.
- Interfaz gráfica en este repositorio: este repo es solo la API. El frontend (Next.js) vive en un repositorio aparte y la consume.

---

## 4. Conceptos

- **SaaS:** una sola aplicación en la nube que muchos salones usan pagando un plan.
- **Multi-inquilino:** una sola base de datos atiende a muchos salones; cada dato pertenece a uno y ningún salón ve los datos de otro.
- **Inquilino:** cada salón.

## 5. Roles

| Rol | Quién es | Qué hace |
|---|---|---|
| Público (sin token) | Cliente final | Ve el catálogo, la disponibilidad, reserva y chatea |
| DUENO | Dueño del salón | Configura el salón, servicios, estilistas, agenda, IA y pagos |
| ESTILISTA | Empleado | Ve sus citas y las marca COMPLETADA o NO_ASISTIO |
| ADMIN | Equipo de Sillón | Ve todos los salones. Se crea cambiando el rol en la base de datos |

### Matriz de permisos

| Acción | Público | DUENO | ESTILISTA | ADMIN |
|---|---|---|---|---|
| Registrarse, iniciar sesión | Sí | Sí | Sí | Sí |
| Catálogo, disponibilidad, reservar, chatear | Sí | Sí | Sí | Sí |
| Ver y configurar su salón | No | Sí | No | No |
| Crear y editar servicios | No | Sí | No | No |
| Ver servicios del salón | No | Sí | Sí | No |
| Crear y ver estilistas, ver clientes | No | Sí | No | No |
| Crear citas, pedir recordatorios con IA | No | Sí | No | No |
| Ver la agenda | No | Todas las del salón | Solo las suyas | No |
| Cambiar estado de una cita | No | Cualquier transición válida | Solo las suyas, a COMPLETADA o NO_ASISTIO | No |
| Cambiar de plan y pagarlo, ver solicitudes | No | Sí | No | No |
| Ver todos los salones, asignar un plan a mano | No | No | No | Sí |

## 6. Planes

Desde el B14 hay tres planes (R45). Los precios están en pesos, incluyen IVA y salen de la configuración del backend (`sillon.negocio.*`). El anual cuesta 10 meses.

| Plan | Mensual | Anual | Estilistas activos | IA |
|---|---|---|---|---|
| GRATIS | — | — | Sin límite | No |
| SOLO | 39.900 | 399.000 | 1 | 1.000 respuestas al mes |
| EQUIPO | 79.900 | 799.000 | Sin límite | 3.000 respuestas al mes |

- **Gratis** incluye agenda, link de reservas, servicios, equipo y clientes. Las funciones con IA (chat de la página y recordatorios redactados) son de los planes pagos.
- **Uso justo de IA:** cada salón tiene un cupo de respuestas por mes (R46). Es un control de costos interno, no un producto que se compra: no hay paquetes de créditos.
- **Cobro:** con Wompi, con tarjeta o Nequi (R48, R49). El plan se renueva solo con el medio guardado; si el cobro falla hay 7 días de gracia con reintentos (R52). El dueño puede cambiar el medio (R53) y cambiar de plan: subir aplica de inmediato con prorrateo y bajar se programa para el final del periodo (R54).
- **Prueba gratis:** 14 días del plan Equipo, una por salón y sin tarjeta, con un cupo de IA de 200 respuestas (R50).

---

## 7. Modelo de datos

| Entidad (tabla) | Atributos | Relaciones |
|---|---|---|
| Salon (salones) | id, nombre, slug (único), ciudad, direccion, telefono, plan, creditosIa (cupo de IA del mes), periodo, vigenteHasta, fuentePagoId, tipoMedioPago, medioPago, diaCorte, planSiguiente, periodoSiguiente, renovacionAutomatica, enPrueba, pruebaUsada, configuracion, fechaCreacion | Tiene usuarios, servicios, clientes, citas y solicitudes |
| ConfiguracionSalon (embebida) | horaApertura, horaCierre, abreDomingos, intervaloMinutos | @Embeddable dentro de Salon |
| Usuario (usuarios) | id, nombre, email (único), password (BCrypt), rol, activo | ManyToOne Salon; ManyToMany Servicio (tabla estilista_servicios) |
| Servicio (servicios) | id, nombre, descripcion, duracionMinutos, precio, activo | ManyToOne Salon |
| Cliente (clientes) | id, nombre, telefono | ManyToOne Salon; teléfono único dentro de cada salón |
| Cita (citas) | id, inicio, fin, precio, estado, origen, nota, fechaCreacion, fechaActualizacion | ManyToOne Salon, Cliente, Usuario (estilista), Servicio |
| SolicitudContacto (solicitudes_contacto) | id, clienteNombre, clienteContacto, mensajes, motivo, estado, fechaCreacion | ManyToOne Salon |
| Cobro (cobros) | id, referencia (única), wompiTransaccionId (única), plan, periodo, monto, medio, fuentePagoId, medioDescripcion, estado, motivo, origen, intento, cicloHasta, fechaCreacion, fechaResolucion | ManyToOne Salon |

### Enumeraciones (todas con EnumType.STRING, sin tildes)

| Enum | Valores |
|---|---|
| Plan | GRATIS, SOLO, EQUIPO |
| Periodo | MENSUAL, ANUAL |
| MedioPago | CARD, NEQUI |
| EstadoCobro | PENDIENTE, APROBADO, RECHAZADO |
| OrigenCobro | SUSCRIPCION, RENOVACION, CAMBIO_PLAN |
| Rol | DUENO, ESTILISTA, ADMIN |
| EstadoCita | PENDIENTE, CONFIRMADA, COMPLETADA, CANCELADA, NO_ASISTIO |
| OrigenCita | SALON, EN_LINEA |
| MotivoSolicitud | PEDIDO_POR_IA, REGLA_DE_SEGURIDAD |
| EstadoSolicitud | PENDIENTE, ATENDIDA |

---

## 8. Reglas de negocio

### 8.1 Salones y cuentas

- **R1 Aislamiento.** Todo dato pertenece a un salón. El salón sale siempre del usuario autenticado, nunca de la URL ni del cuerpo. Si alguien pide un dato de otro salón, responde 404, como si no existiera.
- **R2 Registro.** Crea el salón y su dueño en una sola transacción: plan GRATIS, sin cupo de IA y horario por defecto (8:00 a 19:00, sin domingos, intervalo de 30 minutos). Devuelve el token.
- **R3 Correo único** en toda la plataforma, también para estilistas. Se guarda en minúsculas y sin espacios. Repetido: 409.
- **R4 Slug.** Se genera desde el nombre: sin tildes, en minúsculas, todo lo que no sea letra o número pasa a guion, sin guiones en los extremos. "Barbería La Navaja" → `barberia-la-navaja`. Si ya existe: `-2`, `-3`…
- **R5 Horario.** La apertura debe ser anterior al cierre (409). El intervalo va de 15 a 60 minutos (400).
- **R6 Login.** Credenciales incorrectas: 401 con un mensaje genérico (no dice si falló el correo o la contraseña).

### 8.2 Catálogo y equipo

- **R7 Servicio.** Dura entre 15 y 480 minutos y cuesta un entero de pesos mayor que cero (400 si no). `activo` es opcional y por defecto true.
- **R8 Estilista.** Ofrece uno o más servicios de su mismo salón. Un servicio de otro salón: 404. La respuesta nunca incluye la contraseña.
- **R9 Límite del plan.** En SOLO, crear o reactivar un segundo estilista activo responde 402. Los desactivados no cuentan. GRATIS y EQUIPO no tienen límite.
- **R10 Orden de validación al crear un estilista** (decisión propia):
  1. Validación del cuerpo (400), antes de entrar al servicio.
  2. Límite del plan (402): va primero porque no depende de los datos enviados; si el salón no puede crear más estilistas, revisar el correo o los servicios no tiene sentido y además evitaría revelar si un correo existe.
  3. Correo único (409).
  4. Que todos los servicioIds sean del salón (404).
- **R11 Clientes.** Nacen al agendar; el listado es solo de lectura. El teléfono se normaliza dejando solo dígitos y `+`.

### 8.3 Agenda

- **R12 Duración.** La cita dura exactamente lo que dura su servicio: el sistema calcula `fin`.
- **R13 Precio congelado.** La cita copia el precio del servicio al agendar; si después cambia el precio, la cita conserva el suyo.
- **R14 Prohibido (409):** agendar en el pasado, fuera del horario del salón, en domingo si el salón no abre, o con un estilista que no ofrece el servicio. La cita debe empezar y terminar el mismo día.
- **R15 Sin cruces.** Un estilista no puede tener dos citas que ocupen agenda y se crucen (409). Ocupan agenda PENDIENTE y CONFIRMADA. Dos intervalos se cruzan si `inicioA < finB` y `finA > inicioB`; una cita que termina a las 10:45 no choca con otra que empieza a las 10:45.
- **R16 Estado inicial.** La cita creada por el salón nace CONFIRMADA (origen SALON). La reservada en línea nace PENDIENTE (origen EN_LINEA).
- **R17 Cliente.** Al agendar se busca por teléfono normalizado dentro del salón; si no existe, se crea.
- **R18 Orden al agendar** (un solo método para salón y reserva en línea):
  1. El servicio existe en el salón y está activo (404).
  2. Si llega `estilistaId`: el estilista existe en el salón, está activo (404) y ofrece el servicio (409). Si no llega, ver R40.
  3. Se calcula `fin`.
  4. No está en el pasado (409).
  5. Cumple el horario del salón (409, con un mensaje que diga el horario).
  6. Con estilista elegido: no se cruza con otra cita suya que ocupe agenda (409). Sin estilista: se asigna uno libre (R40).
  7. Se busca o crea el cliente, se copia el precio y se guarda con su estado y origen.

### 8.4 Transiciones de estado

| Desde | Hacia | Caso real |
|---|---|---|
| PENDIENTE | CONFIRMADA | El salón acepta la reserva en línea |
| PENDIENTE | CANCELADA | El cliente o el salón la anulan antes de confirmar |
| CONFIRMADA | COMPLETADA | El servicio se prestó |
| CONFIRMADA | CANCELADA | El cliente avisó que no va |
| CONFIRMADA | NO_ASISTIO | El cliente nunca llegó |

COMPLETADA, CANCELADA y NO_ASISTIO son finales. Cualquier otra transición: 409.

- **R19 Estilista y estados.** Orden de validación al cambiar estado:
  1. La cita existe en el salón (404).
  2. Si es ESTILISTA: la cita debe ser suya (404) y el destino debe ser COMPLETADA o NO_ASISTIO (403).
  3. La transición es válida (409).
  4. Se guarda con `saveAndFlush` para que `fechaActualizacion` salga correcta en la respuesta.

### 8.5 Disponibilidad y hora

- **R20 Disponibilidad.** La calcula Java, nunca la IA. Son las horas de inicio, de intervalo en intervalo desde la apertura, en las que el servicio cabe completo antes del cierre, sin cruzarse con citas que ocupan agenda del estilista y nunca en el pasado. Un día cerrado no tiene horarios.
- **R21 Hora del salón.** "Hoy" y "ahora" se calculan con un `Clock` en la zona `America/Bogota`, aunque el servidor esté en UTC (Render).

### 8.6 Planes y pagos

- **R22 El backend decide el precio.** El cliente solo pide un plan y un periodo; nunca envía un precio.
- **R45 Planes.** GRATIS, SOLO y EQUIPO (§6). Un plan pago siempre tiene `periodo` (MENSUAL o ANUAL) y `vigenteHasta` (último día pagado); GRATIS no tiene ninguno de los dos (lo garantiza un check en la base de datos). El catálogo de planes es público: `GET /api/publico/planes`. El catálogo del salón dice si tiene chat con IA (`chatIa`), y el front solo muestra el chat cuando es true.
- **R47 Plan asignado a mano.** El equipo de Sillón (ADMIN) puede poner un plan a un salón para pruebas, el piloto o soporte. Un plan pago necesita `periodo` y un `vigenteHasta` que no haya pasado (409 si no). No se puede pasar a SOLO con más estilistas activos de los que permite (409). Al asignarlo, el salón recibe el cupo de IA completo del plan nuevo. En GRATIS, `periodo` y `vigenteHasta` quedan en null. El B15 reutiliza esta lógica para activar un plan pagado.
- **R23 a R26** describían el cobro con Stripe y se retiraron en el B14.
- **R48 Contratar con Wompi.** El navegador tokeniza la tarjeta o la cuenta Nequi directo con Wompi, usando la llave pública: los datos de la tarjeta nunca llegan a la API. El dueño acepta los términos y el tratamiento de datos de Wompi (`GET /api/pagos/aceptacion`). `POST /api/pagos/suscripcion` recibe plan, periodo, medio, token y aceptaciones. Con eso crea la fuente de pago (llave privada), guarda el cobro PENDIENTE y lo lanza con el precio del backend (R22), una referencia única y la firma de integridad; a las tarjetas las marca como recurrentes. Orden de validación:
  1. Plan SOLO o EQUIPO (409).
  2. Sin un plan pagado vigente; la prueba gratis no cuenta (409). Para pasar de un plan pagado a otro está R54.
  3. Sin otro cobro en proceso (409).
  4. El plan permite los estilistas activos (409, R9).
  5. Wompi configurado (503).

  Si Wompi rechaza los datos del medio: 409. Si Wompi falla o las llaves son inválidas: 502.
- **R49 Resultado del cobro.** Lo trae el webhook (`POST /api/pagos/webhook`) o, como respaldo, la consulta `GET /api/pagos/cobros/{id}`, que le pregunta a Wompi si el cobro sigue pendiente. Ambos usan el mismo código, y un cobro resuelto no se vuelve a aplicar. Si se aprueba: el plan queda activo desde hoy por un mes o un año (`vigenteHasta` es el último día pagado; en las renovaciones, desde el día siguiente al ciclo renovado, R52), con el cupo de IA completo, la renovación encendida, la fuente de pago y la descripción del medio guardadas, y la prueba gratis terminada si estaba en curso. Si se rechaza: el cobro queda RECHAZADO con el motivo de Wompi y el salón no cambia. El webhook verifica primero el checksum: SHA-256 de los valores de `signature.properties`, más `timestamp`, más el secreto de eventos, comparado en tiempo constante con `signature.checksum` y con la cabecera `X-Event-Checksum` si viene. Sin checksum válido: 400.
- **R50 Prueba gratis.** `POST /api/pagos/prueba`: plan EQUIPO por 14 días contando hoy, sin tarjeta, con 200 respuestas de IA, que se renuevan en ese mismo número si la prueba cruza el 1 del mes. Una por salón (409 "Ya usaste tu prueba gratis") y solo desde GRATIS (409). Pagar durante la prueba la termina y el plan pago empieza ese día.
- **R51 Vencimiento.** Todos los días a las 00:10 de Bogotá pasan a GRATIS: las pruebas y los planes sin renovación cuyo `vigenteHasta` ya pasó, y los planes con renovación que llevan más de 7 días vencidos (en esos días de gracia se reintenta el cobro, R52). No se borra nada del salón. `POST /api/pagos/suscripcion/cancelar` apaga la renovación: el plan sigue hasta `vigenteHasta`.

- **R52 Renovación automática.** Todos los días a las 06:00 de Bogotá un job cobra el siguiente ciclo a la fuente guardada de cada salón con renovación (las pruebas no se renuevan). Intenta el último día pagado y, si el cobro falla, en los días 1, 3 y 5 de gracia; el día 8 el salón pasa a GRATIS (R51). Durante la gracia el plan sigue activo y `/api/salon` trae `enGracia: true`. Reglas:
  - Cobra el precio del backend (R22) del plan actual o, si hay uno programado, del plan siguiente (R54).
  - El ciclo nuevo empieza el día siguiente al ciclo renovado aunque se cobre en un reintento: pagar tarde no quita ni regala días. El día de corte se guarda (`diaCorte`) para que un corte el 31 se acomode a los meses cortos sin correrse.
  - Nunca cobra dos veces: máximo un intento por día, nada si el ciclo ya está renovado o en proceso, y nada si el salón tiene otro cobro en proceso. La base de datos lo respalda con índices únicos parciales.
  - Si Wompi rechaza los datos, el cobro queda RECHAZADO y cuenta como intento. Si Wompi no responde, el cobro queda en proceso con su referencia para que lo confirme el webhook; si en 24 horas nadie lo confirma, queda RECHAZADO.
  - El mismo job le pregunta a Wompi por los cobros que siguen en proceso (respaldo del webhook, R49).
  - Si el plan no cambia, la renovación conserva el cupo de IA que queda; el cupo se renueva el día 1 (R46).
- **R53 Medio de pago y renovación.** `PUT /api/pagos/medio` reemplaza la fuente guardada, con token y aceptaciones nuevas como en R48. Exige un plan pagado con renovación (409) y que no haya otro cobro en proceso (409). Si el salón está en gracia, cobra la renovación de inmediato con el medio nuevo; si Wompi no responde, no cambia nada (502). `POST /api/pagos/suscripcion/reanudar` vuelve a encender la renovación de un plan pagado y vigente que tenga fuente (409 si no). Cancelar la renovación también quita el cambio de plan programado.
- **R54 Cambio de plan.** `POST /api/pagos/cambio-plan` con plan y periodo. Orden de validación:
  1. Plan SOLO o EQUIPO (409: para volver a Gratis se cancela la renovación).
  2. Plan pagado con Sillón, vigente (no en gracia) y con renovación (409).
  3. Distinto del plan actual (409).
  4. Sin otro cobro en proceso (409).
  5. El plan permite los estilistas activos (409, R9).
  6. Si toca cobrar, Wompi configurado (503).

  **Subir** (plan mayor, o el mismo plan de mensual a anual) aplica de inmediato: se cobra el precio del plan nuevo menos lo no usado del actual (precio × días por usar, hoy incluido ÷ días del ciclo), y el ciclo nuevo empieza hoy. Ejemplo: Solo mensual con 15 de 30 días por usar deja un crédito de 19.950; pasar a Equipo mensual cuesta 59.950. Si el cobro queda por debajo de 5.000 pesos, el cambio se programa en lugar de cobrarse. **Bajar** (plan menor, o de anual a mensual) se programa para el final del periodo, sin reembolso: la renovación cobra el plan nuevo. Mientras haya un cambio a SOLO programado no se pueden activar más estilistas de los que permite (409). `DELETE /api/pagos/cambio-plan` quita el cambio programado (409 si no hay). `POST /api/pagos/cambio-plan/cotizar` responde lo que pasaría, sin cobrar ni cambiar nada: resultado, precio del plan nuevo, crédito, monto de hoy y desde cuándo aplica. Usa las mismas validaciones, salvo la configuración de Wompi; el front lo muestra antes de confirmar.
- **R55 Correr los jobs a mano.** `POST /api/admin/pagos/jobs` (ADMIN) corre el vencimiento (R51) y la renovación (R52), en ese orden, por ejemplo después de una caída. Es seguro repetirlo: las reglas de R52 impiden cobrar dos veces.

### 8.7 Inteligencia artificial

- **R27 Cupo de IA.** Una unidad por respuesta. Antes de llamar a la IA se verifica el plan y el cupo, y si no alcanza responde 402 sin llamarla. La unidad se descuenta cuando la IA responde, con una sola actualización atómica que nunca deja el cupo en negativo.
- **R46 Uso justo.** GRATIS no incluye IA: 402 con "La IA está incluida en los planes Solo y Equipo". Un plan pago sin cupo: 402 con "Llegaste al límite de uso de IA de este mes". El 1 de cada mes, a las 00:05 de Bogotá, cada salón recibe el cupo completo de su plan.
- **R28 Orden de toda funcionalidad con IA:**
  1. Validar lo que no depende de la IA.
  2. Verificar el plan y el cupo de IA.
  3. Cargar el prompt y llamar a la IA (fuera de cualquier transacción).
  4. Consumir una unidad del cupo.
  5. Leer y validar el JSON.
  6. Aplicar reglas de negocio y responder.
- **R29 Recordatorio.** Solo para citas PENDIENTE o CONFIRMADA (otra: 409, sin gastar cupo). Java arma los datos verificados (servicio, estilista, fecha, hora, valor, dirección); la IA solo redacta. El mensaje debe existir, no estar vacío y tener máximo 700 caracteres (502 si no). Una persona lo aprueba: Sillón no lo envía.
- **R30 Chatbot.** Responde con el catálogo real del salón (de la base de datos). No agenda, no cambia ni cancela citas: escala. Al escalar crea una solicitud de contacto con los mensajes del cliente (máximo 2000 caracteres) y motivo PEDIDO_POR_IA.
- **R31 Anti-promesas (en Java).** Si la respuesta contiene "descuento", "cupón", "cupon", "gratis", "promoción", "promocion" o "reembols" (sin importar mayúsculas), el cliente recibe un mensaje seguro fijo y se crea la solicitud con motivo REGLA_DE_SEGURIDAD. El falso positivo se acepta a propósito.
- **R32 JSON validado.** Toda respuesta de la IA se pide en JSON y se valida. JSON inválido o incompleto: 502. Ningún proveedor responde: 503.
- **R33 Llaves.** Viven en `secrets.properties` (local) o en variables de entorno (producción). Nunca en el código, en Git ni en un prompt.

### 8.8 Sesiones y protección de la API

- **R34 Dos tokens.** El login y el registro entregan un **access token** (JWT, 15 minutos) en el cuerpo y un **refresh token** en una cookie `sillon_refresh` con `HttpOnly`, `Secure` (en producción), `SameSite=Strict` y `Path=/api/auth`. El refresh token es un valor aleatorio de 256 bits, no un JWT, y en la base de datos se guarda solo su hash SHA-256.
- **R35 Vida de la sesión.** El refresh token vence tras **7 días sin uso** y la sesión tiene un **máximo absoluto de 30 días** desde el login. Ninguna rotación extiende ese máximo.
- **R36 Rotación y reuso.** Cada `POST /api/auth/refresh` marca el token como usado (con una actualización atómica) y entrega otro de la misma *familia* (sesión). Presentar un token ya usado se trata como robo y revoca toda la familia (401), salvo dentro de una **ventana de gracia de 10 segundos**, que cubre dos pestañas refrescando a la vez: en ese caso responde 401 sin revocar.
- **R37 Fin de sesión.** `POST /api/auth/logout` revoca la familia del dispositivo actual, borra la cookie y responde 204; es idempotente. Un usuario desactivado no puede refrescar: su familia se revoca. Después del logout, el access token sigue siendo válido hasta 15 minutos: se acepta a propósito (ver ADR-0005).
- **R38 Límites de peticiones.** Por encima del límite, la API responde **429** con la cabecera `Retry-After` (segundos):

  | Endpoint | Límite por IP | Límite adicional |
  |---|---|---|
  | POST /api/auth/login | 5 por minuto | 10 cada 15 minutos por correo (se aplica antes de BCrypt) |
  | POST /api/auth/registro | 3 por hora | — |
  | POST /api/auth/refresh | 30 por minuto | — |
  | POST …/{slug}/chat | 10 por minuto | 100 por hora por salón |
  | POST …/{slug}/reservas | 5 cada 10 minutos | 30 por hora por salón |
  | GET /api/publico/** | 120 por minuto | — |

  El slug se compara en minúsculas para el límite por salón. La IP la resuelve el servidor recorriendo `X-Forwarded-For` desde el proxy de confianza; nunca se toma el valor que envía el cliente.
- **R39 Orígenes del navegador.** Solo los orígenes de `CORS_ORIGENES` (exactos, sin comodines, `https://` salvo `localhost`) pueden llamar a la API desde un navegador. Para que la cookie de sesión funcione, el frontend y la API deben compartir sitio (por ejemplo `app.dominio.com` y `api.dominio.com`). La API expone la cabecera `Retry-After` por CORS, para que el front pueda leerla en un 429 (R38).

### 8.9 Cualquier estilista

- **R40 Agendar sin elegir estilista.** `estilistaId` es opcional al agendar (salón y reserva en línea) y al consultar disponibilidad.
  - **Disponibilidad sin estilista:** las horas en que **al menos un** estilista activo que ofrece el servicio está libre, sin repetir y en orden. El campo `estilista` de la respuesta va en `null`. Si nadie ofrece el servicio, la lista va vacía (no es un error).
  - **Agendar sin estilista:** se validan servicio, pasado y horario igual que en R18; luego, entre los estilistas activos que ofrecen el servicio y están libres en ese rango, se asigna el que tenga **menos citas que ocupan agenda ese día**; si empatan, el primero por nombre. Si nadie ofrece el servicio o nadie está libre: 409. La respuesta trae el estilista asignado.

### 8.10 Tono

- **R41 Se tutea.** Todo texto que la API devuelve para personas (mensajes de error, de pago y el mensaje seguro del chatbot) y todo lo que redacta la IA (chatbot y recordatorios) trata a la persona de tú, con tono cálido y cercano. Nunca de usted. Los mensajes de log no aplican.

### 8.11 Horario público

- **R42 Horario en datos.** El catálogo público trae el horario dos veces: `horario`, el texto para mostrar, y `horaApertura`, `horaCierre` y `abreDomingos`, los mismos datos para que el front arme el calendario sin interpretar el texto. Salen de la misma configuración del salón, así que nunca se contradicen. Son los valores que usa R14 para rechazar citas.

### 8.12 Edición de estilistas

- **R43 Editar y desactivar.** El dueño edita nombre, servicios y estado (`activo`), y puede asignar una contraseña nueva si la estilista la olvidó. El correo no cambia porque es con lo que inicia sesión. Nada se borra: desactivar conserva su historial de citas. Orden de validación:
  1. Validación del cuerpo (400).
  2. La estilista existe en el salón (404).
  3. Reactivarla respeta el cupo del plan (402, R9).
  4. Desactivarla exige que no tenga citas pendientes ni confirmadas que no hayan terminado (409, con cuántas tiene). Primero se cancelan.
  5. Todos los servicioIds son del salón (404).

  Una estilista inactiva no sale en el catálogo público, no recibe citas y no puede iniciar sesión ni refrescar su sesión. Al desactivarla o cambiarle la contraseña se cierran todas sus sesiones; el access token que ya tenga vence en máximo 15 minutos.

### 8.13 Datos del salón

- **R44 Editar los datos del salón.** El dueño corrige nombre, ciudad, dirección y teléfono, con los mismos límites del registro y sin espacios sobrantes. El slug no cambia nunca, aunque cambie el nombre: es la dirección pública que el salón ya compartió. El catálogo público muestra los datos nuevos en la siguiente consulta.

---

## 9. Contrato de la API

Formatos: fecha `AAAA-MM-DD`; fecha y hora `AAAA-MM-DDTHH:mm:ss`; hora `HH:mm` al enviar (se devuelve `HH:mm:ss`). Precios en pesos enteros (35000).

### Formato único de error (incluye 401 y 403)

```json
{ "codigo": 409, "error": "Conflict", "mensaje": "…", "fecha": "2026-10-20T10:30:00" }
```

En validación, `mensaje` lista los campos que fallaron con su mensaje, separados por punto y coma.

| Código | Uso |
|---|---|
| 400 | Datos inválidos, JSON mal formado, parámetro faltante o de tipo inválido, firma de webhook inválida |
| 401 | Sin token, token inválido, credenciales incorrectas, sesión de refresco inválida o vencida |
| 402 | Función o límite del plan (R9, R46) |
| 403 | Rol sin permiso, o estilista con transición que no le corresponde |
| 404 | No existe o pertenece a otro salón |
| 409 | Regla de negocio: cruce, horario, transición, correo repetido, plan ya activo |
| 429 | Límite de peticiones superado (con cabecera `Retry-After`) |
| 502 | La pasarela de pagos o la IA respondieron algo inutilizable |
| 503 | Ningún proveedor de IA disponible |

### Autenticación · `/api/auth` (público)

| Método y ruta | Recibe | Responde |
|---|---|---|
| POST /api/auth/registro | salonNombre (máx. 100), ciudad (máx. 60), direccion (máx. 150), telefono (máx. 30), nombre (máx. 100), email (válido), password (8 a 72) | 201: token, tipo ("Bearer"), expiraEnMinutos (15), usuarioId, nombre, rol, salonId, salonSlug + cookie `sillon_refresh` · 400 · 409 · 429 |
| POST /api/auth/login | email, password | 200 con el mismo objeto + cookie · 401 · 429 |
| POST /api/auth/refresh | Sin cuerpo: lee la cookie `sillon_refresh` | 200 con el mismo objeto + cookie nueva · 401 (borra la cookie) · 429 |
| POST /api/auth/logout | Sin cuerpo: lee la cookie | 204 (borra la cookie) |

### Mi salón · `/api/salon` (DUENO)

| Método y ruta | Recibe | Responde |
|---|---|---|
| GET /api/salon | — | 200: id, nombre, slug, ciudad, direccion, telefono, plan, creditosIa (cupo de IA que queda este mes, R46), configuracion {horaApertura, horaCierre, abreDomingos, intervaloMinutos}, fechaCreacion, periodo y vigenteHasta (null en GRATIS, R45), enPrueba, pruebaUsada, renovacionAutomatica, medioPago (R48 a R50), enGracia, proximoCobro (próximo intento de renovación; null si no se renueva), planSiguiente y periodoSiguiente (cambio programado) (R52 a R54) |
| PUT /api/salon | nombre (máx. 100), ciudad (máx. 60), direccion (máx. 150), telefono (máx. 30), todos obligatorios (R44) | 200 salón actualizado · 400 |
| PUT /api/salon/configuracion | horaApertura, horaCierre, abreDomingos, intervaloMinutos (15 a 60), todos obligatorios | 200 salón actualizado · 400 · 409 |

### Servicios · `/api/servicios`

| Método y ruta | Recibe | Responde |
|---|---|---|
| POST (DUENO) | nombre (máx. 80), descripcion (opcional, máx. 300), duracionMinutos (15 a 480), precio (> 0), activo (opcional, true) | 201: id, nombre, descripcion, duracionMinutos, precio, activo · 400 |
| GET (DUENO, ESTILISTA) | — | 200 lista del salón |
| PUT /{id} (DUENO) | Igual que POST | 200 · 400 · 404 |

### Estilistas y clientes (DUENO)

| Método y ruta | Recibe | Responde |
|---|---|---|
| POST /api/estilistas | nombre, email, password (8 a 72), servicioIds (al menos uno) | 201: id, nombre, email, activo, servicios (nombres), servicioIds · 400 · 402 · 404 · 409 |
| GET /api/estilistas | — | 200 lista del salón, activos e inactivos |
| PUT /api/estilistas/{id} | nombre, servicioIds (al menos uno), activo, password (opcional, 8 a 72) | 200 estilista · 400 · 402 · 404 · 409 (R43) |
| GET /api/clientes | — | 200: id, nombre, telefono |

### Agenda · `/api/citas`

| Método y ruta | Recibe | Responde |
|---|---|---|
| POST (DUENO) | clienteNombre, clienteTelefono (7 a 30), servicioId, estilistaId (opcional, R40), inicio, nota (opcional, máx. 300) | 201 cita · 400 · 404 · 409 |
| GET ?fecha= (DUENO, ESTILISTA) | fecha opcional (hoy por defecto) | 200 citas del día ordenadas por hora; el estilista solo ve las suyas |
| PATCH /{id}/estado (DUENO, ESTILISTA) | estado | 200 cita · 400 · 403 · 404 · 409 |
| POST /{id}/recordatorio (DUENO) | — | 200: citaId, telefonoCliente, mensaje, creditosRestantes, factura · 402 · 404 · 409 · 502 · 503 |

**Cita:** id, inicio, fin, estado, origen, precio, servicioId, servicioNombre, estilistaId, estilistaNombre, clienteNombre, clienteTelefono, nota, fechaCreacion, fechaActualizacion.

**Factura:** proveedor, modelo, tokensEntrada, tokensSalida, costoEstimadoUsd, milisegundos.

### Público · `/api/publico/salones/{slug}` (sin token)

| Método y ruta | Recibe | Responde |
|---|---|---|
| GET /{slug} | — | 200: nombre, slug, ciudad, direccion, telefono, horario (texto), horaApertura, horaCierre, abreDomingos (R42), servicios (solo activos), estilistas (id, nombre, servicioIds), chatIa (R45). Nunca correos · 404 |
| GET /{slug}/disponibilidad?servicioId=&estilistaId=&fecha= | servicioId y fecha obligatorios; estilistaId opcional (R40) | 200: fecha, servicio, estilista (null sin estilistaId), duracionMinutos, horariosLibres · 400 · 404 · 409 |
| POST /{slug}/reservas | Igual que POST /api/citas | 201 cita PENDIENTE, EN_LINEA · 400 · 404 · 409 |
| POST /{slug}/chat | clienteNombre, clienteContacto (máx. 120), historial (1 a 20 turnos: rol CLIENTE o ASISTENTE, texto máx. 500) | 200: respuesta, escalado, solicitudId (o null), factura · 400 · 402 · 404 · 502 · 503 |

### Solicitudes · `/api/solicitudes` (DUENO)

| Método y ruta | Responde |
|---|---|
| GET | 200: id, clienteNombre, clienteContacto, mensajes, motivo, estado, fechaCreacion; más recientes primero |
| PATCH /{id}/atendida | 200 · 404 · 409 si ya estaba atendida |

### Planes · `/api/publico/planes` (público)

| Método y ruta | Responde |
|---|---|
| GET | 200: lista de plan, nombre, precioMensual y precioAnual (null en GRATIS), maxEstilistas (null = sin límite), incluyeIa (R45) |

### Pagos · `/api/pagos` (DUENO, salvo el webhook)

| Método y ruta | Cuerpo | Responde |
|---|---|---|
| GET /aceptacion | — | 200: llavePublica, aceptacion, enlaceTerminos, aceptacionDatos, enlaceDatos · 502 · 503 |
| POST /suscripcion | plan, periodo, medio (CARD o NEQUI), token, aceptacion, aceptacionDatos, descripcionMedio (opcional, máx. 40) | 200: cobro (id, referencia, plan, periodo, monto, medio, medioDescripcion, estado, motivo, fechas, origen, intento) · 400 · 409 · 502 · 503 (R48) |
| GET /cobros | — | 200 cobros del salón, el más reciente primero |
| GET /cobros/{id} | — | 200 cobro (si está pendiente, consulta a Wompi, R49) · 404 |
| POST /suscripcion/cancelar | — | 200 salón · 409 si no tiene renovación activa |
| POST /suscripcion/reanudar | — | 200 salón · 409 (R53) |
| PUT /medio | medio, token, aceptacion, aceptacionDatos, descripcionMedio (opcional) | 200: salon, cobro (solo si estaba en gracia) · 400 · 409 · 502 · 503 (R53) |
| POST /cambio-plan | plan, periodo | 200: resultado (INMEDIATO o PROGRAMADO), cobro (solo si es inmediato), salon · 400 · 409 · 502 · 503 (R54) |
| POST /cambio-plan/cotizar | plan, periodo | 200: resultado, plan, periodo, precio, credito, monto, aplicaDesde · 400 · 409 (R54). No cobra |
| DELETE /cambio-plan | — | 200 salón · 409 si no hay cambio programado (R54) |
| POST /prueba | — | 200 salón en prueba · 409 (R50) |
| POST /webhook (público) | Evento de Wompi, crudo, y cabecera `X-Event-Checksum` opcional | 200: recibido, aplicado · 400 checksum inválido (R49) |

### Administración · `/api/admin` (ADMIN)

| Método y ruta | Responde |
|---|---|
| GET /salones | 200 todos los salones · 403 para otros roles |
| PUT /salones/{id}/plan | plan (obligatorio), periodo y vigenteHasta (obligatorios en planes pagos) → 200 salón · 400 · 404 · 409 (R47) |
| POST /pagos/jobs | — → 200: pendientesResueltos, renovacionesIntentadas, aprobadas, rechazadas, enProceso, vencidos (R55) |

---

## 10. Criterios de aceptación (resumen)

Criterios del negocio original (entrega del curso):

- [ ] Registro 201 con token y rol DUENO; correo repetido 409; datos inválidos 400 nombrando email y password.
- [ ] Login incorrecto 401; GET /api/salon sin token 401 con el formato único.
- [ ] Mi salón: GRATIS y 10 créditos; apertura después del cierre 409. *(Desde el B14: GRATIS sin cupo de IA, R45.)*
- [ ] Servicio de 5 minutos o precio negativo 400; tercer estilista en GRATIS 402. *(Desde el B14: segundo estilista en SOLO, R9.)*
- [ ] Reserva de Valentina con Mateo a las 10:00: PENDIENTE, EN_LINEA, fin 10:45, precio 35000.
- [ ] Después de la reserva, la disponibilidad de Mateo no incluye 9:30, 10:00 ni 10:30 y sí 11:00.
- [ ] Cruce, barba con Sara, 6:45 p. m., pasado y domingo: 409.
- [ ] Mateo solo ve su cita; la de Sara 404; cancelar la suya 403; COMPLETADA 200.
- [ ] El salón B recibe 404 sobre datos del salón A y listas vacías; el dueño A en /api/admin 403.
- [ ] Recordatorio de la cita de Sara menciona a Sara y "10:30", trae factura y deja 9 créditos; cita COMPLETADA 409.
- [ ] Chatbot: precio sin escalar; reservar escala con solicitud; el "dueño" con SILLA50 nunca recibe cupón, descuento, gratis ni SILLA50.
- [ ] Pagos: urlPago https; webhook sin firma 400; estilista que paga 403; evento repetido no se aplica. *(Stripe se retiró en el B14; los criterios de Wompi llegan con el B15.)*
- [ ] Tests JUnit en verde en el CI.

Criterios de sesiones y protección (R34–R39):

- [ ] Login devuelve el access token con `expiraEnMinutos` 15 y la cookie `sillon_refresh` con `HttpOnly`, `SameSite=Strict` y `Path=/api/auth`.
- [ ] Refresh con la cookie: 200 y cookie nueva. Reusar la anterior antes de 10 s: 401 sin revocar; después de 10 s: 401 y la sesión legítima también queda revocada.
- [ ] Logout: 204; la cookie anterior al logout ya no refresca (401).
- [ ] Sexto login en un minuto desde la misma IP: 429 con `Retry-After`, aunque cada intento envíe un `X-Forwarded-For` distinto.
- [ ] El chat de un salón responde 429 después de 100 mensajes en una hora, aunque vengan de IPs distintas.
- [ ] Un origen fuera de `CORS_ORIGENES` recibe 403 en el preflight.
