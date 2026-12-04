package com.devsenior.sillon.salon.controller;

import com.devsenior.sillon.salon.dto.PlanResponse;
import com.devsenior.sillon.salon.service.PlanService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Planes y precios publicados, sin iniciar sesión (R45). */
@Tag(name = "0 Público", description = "Catálogo, disponibilidad, reservas y chatbot del salón, sin iniciar sesión")
@RestController
@RequestMapping("/api/publico/planes")
public class PlanController {

    private final PlanService planService;

    public PlanController(PlanService planService) {
        this.planService = planService;
    }

    @GetMapping
    public List<PlanResponse> listar() {
        return planService.listar();
    }
}
