# Integraciones externas

## Pagos: Wompi

Sillón le cobra a los **salones** su plan (Solo o Equipo, mensual o anual) con Wompi, la pasarela de Bancolombia. Se eligió por su tarifa, porque acepta personas naturales y porque permite cobrar automáticamente a tarjeta **y a Nequi** ([ADR-0013](adr/0013-planes-propios-y-wompi.md)).

| Ticket | Qué agrega |
|---|---|
| B14 | Planes, precios y cupo de IA en el backend. Se retira Stripe |
| B15 | Fuente de pago (tarjeta o Nequi), primer cobro, webhook firmado e idempotente, consulta de respaldo, historial de cobros, prueba gratis de 14 días y paso a Gratis al vencer |
| B16 | Renovación automática con reintentos los días 1, 3 y 5 de los 7 días de gracia, cambio del medio de pago y cambio de plan con prorrateo |

Wompi no tiene motor de suscripciones: guarda el medio de pago y cobra cuando Sillón se lo pide. El ciclo de renovación es de Sillón.

### Flujo de un pago (R48, R49)

```mermaid
sequenceDiagram
    participant N as Navegador
    participant W as Wompi
    participant A as API de Sillón
    N->>A: GET /api/pagos/aceptacion
    A->>W: GET /merchants/{llave pública}
    A-->>N: llave pública y tokens de aceptación
    N->>W: tokenizar tarjeta o Nequi (llave pública)
    W-->>N: token
    N->>A: POST /api/pagos/suscripcion (plan, periodo, token, aceptaciones)
    A->>W: POST /payment_sources (llave privada)
    A->>W: POST /transactions (precio del backend, referencia, firma de integridad)
    A-->>N: cobro PENDIENTE
    W-->>A: webhook transaction.updated (checksum)
    N->>A: GET /api/pagos/cobros/{id} (si sigue pendiente, la API consulta a Wompi)
    A-->>N: APROBADO o RECHAZADO
```

- **Los datos de la tarjeta nunca pasan por la API:** el navegador los manda directo a Wompi.
- **Respaldo del webhook:** si el cobro sigue pendiente, `GET /api/pagos/cobros/{id}` le pregunta a Wompi. Así funciona en local, donde Wompi no puede llegar a `localhost`, y si un webhook se pierde.
- **Idempotencia:** el webhook y la consulta comparten `ResolucionCobro`. Un cobro resuelto no se vuelve a aplicar.

### Renovación y reintentos (R52)

El job `RenovacionService` corre todos los días a las 06:00 de Bogotá y cobra a la fuente guardada, sin el dueño enfrente:

| Día | Qué pasa |
|---|---|
| Último día pagado (`vigenteHasta`) | Primer intento. Si se aprueba, el cliente nunca ve la gracia |
| Días 1, 3 y 5 después | Reintentos. El plan sigue activo y el panel muestra el aviso de pago fallido (`enGracia`) |
| Día 8 | `VencimientoService` pasa el salón a Gratis (R51) |

- **La fecha de corte no se corre:** el ciclo nuevo empieza el día siguiente al renovado, aunque se cobre en un reintento.
- **Cambiar el medio en gracia** (`PUT /api/pagos/medio`) cobra de inmediato, sin esperar al siguiente reintento (R53).
- **Cobros sin respuesta:** si Wompi no responde al crear la transacción, el cobro queda en proceso con su referencia; el webhook lo encuentra por la referencia. Si en 24 horas nadie lo confirma, queda rechazado.
- **Cambio de plan (R54):** subir cobra la diferencia prorrateada y empieza un ciclo hoy; bajar se programa y lo cobra la renovación.

### Probar en el sandbox

1. Crea la cuenta en Wompi y, en modo de pruebas, copia las llaves y los dos secretos a `secrets.properties` (ver [`configuracion.md`](configuracion.md)).
2. Usa los datos de prueba de la documentación de Wompi: hay una tarjeta que se aprueba y otra que se rechaza, y números de Nequi que se aprueban o se rechazan.
3. Para probar la renovación sin esperar días, `scripts/probar-b16.mjs` corre la base local hacia atrás en el tiempo (mueve `vigente_hasta`) y llama a `POST /api/admin/pagos/jobs` (R55).
4. El webhook en local no hace falta (ver el respaldo). En producción se configura en el panel de Wompi hacia `https://api.dominio.com/api/pagos/webhook`.

**El anticipo de una cita no pasa por Sillón:** el cliente le paga a la llave Bre-B del salón y el dueño lo marca como recibido. Así Sillón no maneja dinero de terceros.

---

## Inteligencia artificial

Dos funciones: **recordatorios** (el dueño los pide para una cita) y **chatbot** (público, en la página del salón). Solo están en los planes pagos, y cada respuesta gasta **1 unidad del cupo de IA** del mes (R46).

### Proveedores y fallback

```mermaid
flowchart LR
    A[AsistenteIA] -->|"@Order(1)"| G[ProveedorOpenAi<br/>Gemini con formato OpenAI]
    G -->|ok| R[RespuestaIA + factura]
    G -->|falla| C[ProveedorClaude<br/>@Order 2]
    C -->|ok| R
    C -->|falla| E[503 IaNoDisponible]
```

- **Sin SDKs:** HTTP directo con `RestClient` ([ADR-0010](adr/0010-ia-por-http-con-fallback-y-creditos-atomicos.md)). Agregar un proveedor es implementar `ProveedorIA` y darle un `@Order`.
- **Tipos de fallo en el log:** `ERROR` es de configuración (respuestas 400, 401, 403 o 404: llave, URL o modelo mal configurados) y hay que arreglarlo; `WARN` es temporal (429, 5xx o tiempo agotado). En ambos casos se intenta el siguiente proveedor.
- **Sin llave configurada:** el proveedor falla sin hacer la llamada HTTP.
- **Factura:** cada respuesta incluye proveedor, modelo, tokens y costo estimado en USD, calculado con los precios por millón de tokens de la configuración.

### Cupo de IA

1. Se **verifica** que el plan incluya IA y que quede cupo **antes** de llamar a la IA (402 si no).
2. Se **consumen** solo si la IA respondió, con `UPDATE salones SET creditos_ia = creditos_ia - 1 WHERE id = ? AND creditos_ia > 0`: atómico y nunca negativo.
3. Si la IA responde un JSON inválido, la unidad **ya se consumió** (502): la IA sí trabajó y costó tokens.
4. El 1 de cada mes se renueva el cupo completo de cada plan: 1.000 respuestas en Solo y 3.000 en Equipo.

### Prompts

Viven en `src/main/resources/prompts/` y se cargan con `BibliotecaPrompts`. Nunca van dentro del código Java.

| Prompt | Variables | Responde |
|---|---|---|
| `recordatorio.txt` | `salon`, `cliente`, `datos` | `{"mensaje": "…"}` (máximo 700 caracteres) |
| `chatbot.txt` | `salon`, `direccion`, `horario`, `catalogo`, `cliente` | `{"respuesta": "…", "escalar": true \| false}` |

**Reglas de diseño:**

- Los **datos verificados** los calcula Java (servicio, estilista, fecha y hora formateadas para Colombia, valor, dirección) y van como líneas con etiqueta. La IA solo redacta.
- El **texto del cliente** va siempre como mensaje de usuario, nunca dentro de las instrucciones.
- **Filtro anti-promesas en Java:** si la respuesta del chatbot menciona descuentos, cupones, gratis, promociones o reembolsos, se reemplaza por un mensaje seguro fijo y se crea una solicitud con motivo `REGLA_DE_SEGURIDAD`. Se aceptan los falsos positivos a cambio de que la IA nunca prometa algo que el salón no ofrece.
- **Escalar:** si la IA indica `escalar: true` (por ejemplo, el cliente quiere agendar o cancelar), se crea una solicitud de contacto con los mensajes del cliente para que una persona responda.

### Costos

Con los precios de la configuración (0.30 USD de entrada y 2.50 USD de salida por millón de tokens), un recordatorio o un mensaje de chat típico cuesta una fracción de centavo de dólar. La protección contra abuso no está en el precio por llamada, sino en el cupo mensual por salón y en el rate limit por salón del chat (100 por hora).
