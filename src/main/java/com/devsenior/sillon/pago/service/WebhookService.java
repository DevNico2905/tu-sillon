package com.devsenior.sillon.pago.service;

import com.devsenior.sillon.compartido.excepcion.FirmaInvalidaException;
import com.devsenior.sillon.pago.config.WompiProperties;
import com.devsenior.sillon.pago.dto.WebhookResponse;
import com.devsenior.sillon.pago.model.Cobro;
import com.devsenior.sillon.pago.repository.CobroRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Eventos de Wompi (R49). Primero se verifica el checksum: SHA-256 de los valores que indica
 * signature.properties, más el timestamp, más el secreto de eventos. Sin checksum válido: 400.
 */
@Service
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);
    private static final String TRANSACCION_ACTUALIZADA = "transaction.updated";

    private final WompiProperties propiedades;
    private final ObjectMapper objectMapper;
    private final CobroRepository cobroRepository;
    private final ResolucionCobro resolucion;

    public WebhookService(WompiProperties propiedades, ObjectMapper objectMapper, CobroRepository cobroRepository,
                          ResolucionCobro resolucion) {
        this.propiedades = propiedades;
        this.objectMapper = objectMapper;
        this.cobroRepository = cobroRepository;
        this.resolucion = resolucion;
    }

    @Transactional
    public WebhookResponse procesar(String cuerpo, String checksumCabecera) {
        Map<String, Object> evento = leer(cuerpo);
        verificarChecksum(evento, checksumCabecera);

        if (!TRANSACCION_ACTUALIZADA.equals(evento.get("event"))) {
            return new WebhookResponse(true, false);
        }
        Map<String, Object> transaccion = mapa(mapa(evento.get("data")).get("transaction"));
        String referencia = texto(transaccion.get("reference"));
        Optional<Cobro> cobro = referencia == null ? Optional.empty() : cobroRepository.findByReferencia(referencia);
        if (cobro.isEmpty()) {
            log.info("Evento de Wompi sin cobro de Sillón: referencia {}", referencia);
            return new WebhookResponse(true, false);
        }
        String transaccionId = texto(transaccion.get("id"));
        if (cobro.get().getWompiTransaccionId() == null) {
            cobro.get().setWompiTransaccionId(transaccionId);
        }
        boolean aplicado = resolucion.aplicar(cobro.get(), new ClienteWompi.Transaccion(
                transaccionId, texto(transaccion.get("status")), texto(transaccion.get("status_message"))));
        return new WebhookResponse(true, aplicado);
    }

    private void verificarChecksum(Map<String, Object> evento, String checksumCabecera) {
        Map<String, Object> firma = mapa(evento.get("signature"));
        Object propiedadesFirma = firma.get("properties");
        String checksum = texto(firma.get("checksum"));
        Object timestamp = evento.get("timestamp");
        if (!(propiedadesFirma instanceof List<?> lista) || checksum == null || timestamp == null) {
            throw new FirmaInvalidaException("El evento no trae una firma válida");
        }
        Map<String, Object> datos = mapa(evento.get("data"));
        StringBuilder concatenado = new StringBuilder();
        for (Object ruta : lista) {
            Object valor = buscar(datos, String.valueOf(ruta));
            concatenado.append(valor == null ? "" : String.valueOf(valor));
        }
        concatenado.append(timestamp).append(propiedades.secretoEventos());
        String esperado = ClienteWompi.sha256(concatenado.toString());

        boolean coincide = iguales(esperado, checksum.toLowerCase());
        boolean cabeceraCoincide = checksumCabecera == null || iguales(esperado, checksumCabecera.toLowerCase());
        if (!coincide || !cabeceraCoincide) {
            throw new FirmaInvalidaException("La firma del evento no es válida");
        }
    }

    /** "transaction.amount_in_cents" → data.transaction.amount_in_cents */
    private static Object buscar(Map<String, Object> datos, String ruta) {
        Object actual = datos;
        for (String parte : ruta.split("\\.")) {
            if (!(actual instanceof Map<?, ?> m)) {
                return null;
            }
            actual = m.get(parte);
        }
        return actual;
    }

    private static boolean iguales(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> leer(String cuerpo) {
        try {
            Map<String, Object> evento = objectMapper.readValue(cuerpo, Map.class);
            if (evento == null) {
                throw new FirmaInvalidaException("El evento está vacío");
            }
            return evento;
        } catch (JacksonException ex) {
            throw new FirmaInvalidaException("El evento no es un JSON válido");
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapa(Object valor) {
        return valor instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    private static String texto(Object valor) {
        return valor == null ? null : String.valueOf(valor);
    }
}
