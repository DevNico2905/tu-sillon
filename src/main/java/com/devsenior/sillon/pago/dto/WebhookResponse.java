package com.devsenior.sillon.pago.dto;

/** {@code aplicado} es false si el evento no era de un cobro de Sillón o el cobro ya estaba resuelto. */
public record WebhookResponse(boolean recibido, boolean aplicado) {
}
