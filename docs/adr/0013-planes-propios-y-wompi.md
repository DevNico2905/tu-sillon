# ADR-0013 · Planes en pesos con renovación propia y cobro con Wompi

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto

El proyecto del curso cobraba con Stripe: una suscripción PRO de 15 USD y paquetes de créditos de IA. Para venderle a barberías de Colombia, eso no sirve:

- Stripe no abre cuentas a negocios colombianos, hasta donde sabemos.
- Los barberos pagan con Nequi, PSE o tarjeta débito, y piensan en pesos.
- Los créditos de IA son un concepto técnico que el dueño no tiene por qué entender.
- Según el DANE, el 94 % de los micronegocios del sector son de cuenta propia, así que un plan gratis limitado por número de estilistas deja a casi todo el mercado en el plan gratis.

## Decisión

- **Tres planes en pesos:**
  - GRATIS: agenda y link de reservas, sin IA.
  - SOLO: 39.900 al mes, 1 estilista activo.
  - EQUIPO: 79.900 al mes, sin límite de estilistas.
  - El anual cuesta 10 meses.
  - Los precios viven en `sillon.negocio.*` y el backend los decide (R22).
- **La IA solo en los planes pagos**, con un cupo mensual de uso justo que se renueva el 1 de cada mes. El cupo reutiliza la columna `creditos_ia` y el descuento atómico de ADR-0010. Ya no se venden créditos.
- **Cobro con Wompi** (B15): fuente de pago tokenizada (tarjeta o Nequi), primer cobro y webhook firmado. Wompi no tiene motor de suscripciones, así que la renovación, los reintentos (días 1, 3 y 5) y los 7 días de gracia los maneja Sillón con una tarea programada (B16).
- **El anticipo de una cita no pasa por Sillón:** va a la llave Bre-B del salón.
- Se retira Stripe (código, dependencia, tabla y columna) en la migración V2.

## Alternativas consideradas

- **Mercado Pago:** tiene motor de suscripciones con reintentos y SDK de Java oficial, lo que ahorraría el B16. Se descartó porque es más cara (2,79 % a 3,29 % + $800 + IVA contra 2,65 % + $700 + IVA de Wompi) y porque solo cobra automáticamente a tarjeta, no a Nequi.
- **ePayco:** tiene suscripciones y es la más avanzada en Bre-B, pero su API de suscripciones no tiene un contrato REST público claro y sus tarifas son las menos transparentes.
- **Plan gratis limitado por estilistas (como antes):** deja a casi todo el mercado en gratis. Se prefirió limitar por funciones.

## Consecuencias

- Sillón controla el ciclo de cobro: puede prorratear, dar gracia y reintentar como quiera. A cambio, ese código y sus pruebas son responsabilidad propia (B16).
- Los salones que eran PRO pasan a EQUIPO con 30 días pagados. Después tienen que registrar un medio de pago en Wompi.
- El cupo de IA es interno: si el costo por respuesta cambia, se ajusta en la configuración sin cambiar el producto.
- Reemplaza a ADR-0009.
