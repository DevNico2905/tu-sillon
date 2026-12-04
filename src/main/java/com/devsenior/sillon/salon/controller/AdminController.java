package com.devsenior.sillon.salon.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import com.devsenior.sillon.salon.dto.AsignarPlanRequest;
import com.devsenior.sillon.salon.dto.SalonResponse;
import com.devsenior.sillon.salon.service.PlanService;
import com.devsenior.sillon.salon.service.SalonService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Equipo de Sillón (ADMIN). El primer ADMIN se crea cambiando el rol directamente en la base de datos. */
@Tag(name = "9 Administración", description = "Equipo de Sillón (rol ADMIN)")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final SalonService salonService;
    private final PlanService planService;

    public AdminController(SalonService salonService, PlanService planService) {
        this.salonService = salonService;
        this.planService = planService;
    }

    @GetMapping("/salones")
    public List<SalonResponse> salones() {
        return salonService.listarTodos();
    }

    /** Asigna un plan a mano: pruebas, piloto o soporte (R47). */
    @PutMapping("/salones/{id}/plan")
    public SalonResponse asignarPlan(@PathVariable Long id, @Valid @RequestBody AsignarPlanRequest request) {
        return planService.asignar(id, request);
    }
}
