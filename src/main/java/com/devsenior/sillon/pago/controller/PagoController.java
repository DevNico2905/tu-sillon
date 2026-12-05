package com.devsenior.sillon.pago.controller;

import com.devsenior.sillon.pago.dto.AceptacionResponse;
import com.devsenior.sillon.pago.dto.CambioMedioResponse;
import com.devsenior.sillon.pago.dto.CambioPlanRequest;
import com.devsenior.sillon.pago.dto.CambioPlanResponse;
import com.devsenior.sillon.pago.dto.CobroResponse;
import com.devsenior.sillon.pago.dto.CotizacionCambioResponse;
import com.devsenior.sillon.pago.dto.MedioPagoRequest;
import com.devsenior.sillon.pago.dto.SuscripcionRequest;
import com.devsenior.sillon.pago.dto.WebhookResponse;
import com.devsenior.sillon.pago.service.CambioPlanService;
import com.devsenior.sillon.pago.service.PagoService;
import com.devsenior.sillon.pago.service.WebhookService;
import com.devsenior.sillon.salon.dto.SalonResponse;
import com.devsenior.sillon.seguridad.model.UsuarioPrincipal;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "7 Pagos", description = "Planes pagos con Wompi y prueba gratis")
@RestController
@RequestMapping("/api/pagos")
public class PagoController {

    private final PagoService pagoService;
    private final CambioPlanService cambioPlanService;
    private final WebhookService webhookService;

    public PagoController(PagoService pagoService, CambioPlanService cambioPlanService,
                          WebhookService webhookService) {
        this.pagoService = pagoService;
        this.cambioPlanService = cambioPlanService;
        this.webhookService = webhookService;
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/aceptacion")
    public AceptacionResponse aceptacion() {
        return pagoService.aceptacion();
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/suscripcion")
    public CobroResponse suscribir(@AuthenticationPrincipal UsuarioPrincipal usuario,
                                   @Valid @RequestBody SuscripcionRequest request) {
        return pagoService.suscribir(usuario.getSalonId(), usuario.getUsername(), request);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/suscripcion/cancelar")
    public SalonResponse cancelarRenovacion(@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return pagoService.cancelarRenovacion(usuario.getSalonId());
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/suscripcion/reanudar")
    public SalonResponse reanudarRenovacion(@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return pagoService.reanudarRenovacion(usuario.getSalonId());
    }

    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/medio")
    public CambioMedioResponse cambiarMedio(@AuthenticationPrincipal UsuarioPrincipal usuario,
                                            @Valid @RequestBody MedioPagoRequest request) {
        return pagoService.cambiarMedio(usuario.getSalonId(), usuario.getUsername(), request);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/cambio-plan")
    public CambioPlanResponse cambiarPlan(@AuthenticationPrincipal UsuarioPrincipal usuario,
                                          @Valid @RequestBody CambioPlanRequest request) {
        return cambioPlanService.cambiar(usuario.getSalonId(), usuario.getUsername(), request);
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/cambio-plan/cotizar")
    public CotizacionCambioResponse cotizarCambioPlan(@AuthenticationPrincipal UsuarioPrincipal usuario,
                                                      @Valid @RequestBody CambioPlanRequest request) {
        return cambioPlanService.cotizar(usuario.getSalonId(), request);
    }

    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/cambio-plan")
    public SalonResponse cancelarCambioPlan(@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return cambioPlanService.cancelar(usuario.getSalonId());
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/prueba")
    public SalonResponse iniciarPrueba(@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return pagoService.iniciarPrueba(usuario.getSalonId());
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/cobros")
    public List<CobroResponse> cobros(@AuthenticationPrincipal UsuarioPrincipal usuario) {
        return pagoService.listar(usuario.getSalonId());
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/cobros/{id}")
    public CobroResponse cobro(@AuthenticationPrincipal UsuarioPrincipal usuario, @PathVariable Long id) {
        return pagoService.consultar(usuario.getSalonId(), id);
    }

    /** Público. El cuerpo llega crudo para verificar el checksum antes de usar nada. */
    @PostMapping("/webhook")
    public WebhookResponse webhook(@RequestBody String cuerpo,
                                   @RequestHeader(value = "X-Event-Checksum", required = false) String checksum) {
        return webhookService.procesar(cuerpo, checksum);
    }
}
