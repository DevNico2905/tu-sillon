package com.devsenior.sillon.pago.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuración de Wompi (prefijo sillon.wompi). La llave pública no es secreta: el front la usa para
 * tokenizar. La privada y los dos secretos viven en secrets.properties o en variables de entorno (R33).
 */
@ConfigurationProperties(prefix = "sillon.wompi")
public record WompiProperties(
        String url,
        String llavePublica,
        String llavePrivada,
        String secretoEventos,
        String secretoIntegridad,
        int timeoutSegundos
) {

    public String urlSinBarraFinal() {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Sin llaves reales la app arranca igual; cobrar responde 503. */
    public boolean configurada() {
        return llavePrivada != null && !llavePrivada.isBlank() && !llavePrivada.contains("sin_configurar");
    }
}
