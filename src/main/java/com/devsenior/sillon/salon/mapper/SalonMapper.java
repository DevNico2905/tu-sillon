package com.devsenior.sillon.salon.mapper;

import com.devsenior.sillon.salon.dto.ConfiguracionResponse;
import com.devsenior.sillon.salon.dto.SalonResponse;
import com.devsenior.sillon.salon.model.ConfiguracionSalon;
import com.devsenior.sillon.salon.model.Salon;
import com.devsenior.sillon.salon.model.Vigencia;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class SalonMapper {

    private final Clock clock;

    @Autowired
    public SalonMapper(Clock clock) {
        this.clock = clock;
    }

    /** Para pruebas que no miran la facturación: usa la hora de Bogotá. */
    public SalonMapper() {
        this(Clock.system(ZoneId.of("America/Bogota")));
    }

    public SalonResponse toResponse(Salon salon) {
        ConfiguracionSalon c = salon.getConfiguracion();
        ConfiguracionResponse configuracion = new ConfiguracionResponse(
                c.getHoraApertura(), c.getHoraCierre(), c.isAbreDomingos(), c.getIntervaloMinutos());
        LocalDate hoy = LocalDate.now(clock);
        boolean pagado = salon.tienePlanPagado();
        boolean enGracia = pagado && Vigencia.enGracia(salon.getVigenteHasta(), hoy);
        LocalDate proximoCobro = null;
        if (pagado && salon.isRenovacionAutomatica()) {
            // Desde el último día pagado, el intento del día ya corrió a las 06:00: el próximo es de mañana en adelante
            LocalDate desde = hoy.isBefore(salon.getVigenteHasta()) ? hoy : hoy.plusDays(1);
            proximoCobro = Vigencia.proximoIntento(salon.getVigenteHasta(), desde).orElse(null);
        }
        return new SalonResponse(salon.getId(), salon.getNombre(), salon.getSlug(), salon.getCiudad(),
                salon.getDireccion(), salon.getTelefono(), salon.getPlan(), salon.getCreditosIa(),
                configuracion, salon.getFechaCreacion(), salon.getPeriodo(), salon.getVigenteHasta(),
                salon.isEnPrueba(), salon.isPruebaUsada(), salon.isRenovacionAutomatica(), salon.getMedioPago(),
                enGracia, proximoCobro, salon.getPlanSiguiente(), salon.getPeriodoSiguiente());
    }
}
