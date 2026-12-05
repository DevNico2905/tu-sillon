package com.devsenior.sillon.pago.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class ConfiguracionWompi {

    /** Cliente HTTP de Wompi con tiempo máximo: una pasarela colgada no debe bloquear la petición del dueño. */
    @Bean
    public RestClient wompiRestClient(RestClient.Builder builder, WompiProperties propiedades) {
        Duration timeout = Duration.ofSeconds(propiedades.timeoutSegundos());
        HttpClient cliente = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(cliente);
        fabrica.setReadTimeout(timeout);
        return builder.clone().requestFactory(fabrica).baseUrl(propiedades.urlSinBarraFinal()).build();
    }
}
