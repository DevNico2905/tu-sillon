package com.devsenior.sillon.pago.controller;

import com.devsenior.sillon.pago.dto.ResumenCobrosResponse;
import com.devsenior.sillon.pago.service.RenovacionService;
import com.devsenior.sillon.pago.service.VencimientoService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Equipo de Sillón (ADMIN): correr a mano los jobs de cobro, por ejemplo después de una caída (R55). */
@Tag(name = "9 Administración", description = "Equipo de Sillón (rol ADMIN)")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/admin/pagos")
public class AdminPagoController {

    private final VencimientoService vencimientoService;
    private final RenovacionService renovacionService;

    public AdminPagoController(VencimientoService vencimientoService, RenovacionService renovacionService) {
        this.vencimientoService = vencimientoService;
        this.renovacionService = renovacionService;
    }

    /**
     * Corre los dos jobs del día en el mismo orden que el calendario: primero pasa a GRATIS los vencidos y luego
     * renueva. Es seguro correrlo varias veces: nunca cobra dos veces el mismo ciclo ni dos veces el mismo día.
     */
    @PostMapping("/jobs")
    public ResumenCobrosResponse correrJobs() {
        int vencidos = vencimientoService.vencer();
        ResumenCobrosResponse r = renovacionService.ejecutar();
        return new ResumenCobrosResponse(r.pendientesResueltos(), r.renovacionesIntentadas(), r.aprobadas(),
                r.rechazadas(), r.enProceso(), vencidos);
    }
}
