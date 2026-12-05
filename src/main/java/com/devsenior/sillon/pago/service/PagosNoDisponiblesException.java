package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.compartido.excepcion.ExcepcionApi;
import org.springframework.http.HttpStatus;

/** 503: el servidor no tiene las llaves de Wompi configuradas. */
public class PagosNoDisponiblesException extends ExcepcionApi {

    public PagosNoDisponiblesException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "Los pagos no están disponibles en este momento. Intenta de nuevo en un rato");
    }
}
