package com.devsenior.sillon.pago.model;

import com.devsenior.sillon.salon.model.Periodo;
import com.devsenior.sillon.salon.model.Plan;
import com.devsenior.sillon.salon.model.Salon;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Un intento de cobrarle un plan a un salón con Wompi (R48, R49, R52, R54). */
@Entity
@Table(name = "cobros")
public class Cobro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "salon_id", nullable = false)
    private Salon salon;

    /** Referencia única que Sillón le manda a Wompi, por ejemplo "SILLON-14-6f1c…". */
    @Column(nullable = false, length = 60, unique = true)
    private String referencia;

    @Column(length = 60, unique = true)
    private String wompiTransaccionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Plan plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Periodo periodo;

    /** En pesos, decidido por el backend (R22). */
    @Column(nullable = false)
    private int monto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MedioPago medio;

    /** Fuente de pago de Wompi de este intento. Pasa al salón solo si el cobro se aprueba. */
    @Column(nullable = false)
    private Long fuentePagoId;

    @Column(length = 40)
    private String medioDescripcion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EstadoCobro estado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private OrigenCobro origen = OrigenCobro.SUSCRIPCION;

    /** 1 en el primer intento; en las renovaciones sube con cada reintento del mismo ciclo (R52). */
    @Column(nullable = false)
    private int intento = 1;

    /** Solo en las renovaciones: el vigenteHasta del ciclo que se está renovando. */
    private LocalDate cicloHasta;

    /** Por qué se rechazó, en palabras de Wompi. */
    private String motivo;

    @Column(nullable = false)
    private LocalDateTime fechaCreacion;

    private LocalDateTime fechaResolucion;

    @PrePersist
    void alCrear() {
        fechaCreacion = LocalDateTime.now(ZoneId.of("America/Bogota"));
    }

    public boolean estaResuelto() {
        return estado != EstadoCobro.PENDIENTE;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Salon getSalon() {
        return salon;
    }

    public void setSalon(Salon salon) {
        this.salon = salon;
    }

    public String getReferencia() {
        return referencia;
    }

    public void setReferencia(String referencia) {
        this.referencia = referencia;
    }

    public String getWompiTransaccionId() {
        return wompiTransaccionId;
    }

    public void setWompiTransaccionId(String wompiTransaccionId) {
        this.wompiTransaccionId = wompiTransaccionId;
    }

    public Plan getPlan() {
        return plan;
    }

    public void setPlan(Plan plan) {
        this.plan = plan;
    }

    public Periodo getPeriodo() {
        return periodo;
    }

    public void setPeriodo(Periodo periodo) {
        this.periodo = periodo;
    }

    public int getMonto() {
        return monto;
    }

    public void setMonto(int monto) {
        this.monto = monto;
    }

    public MedioPago getMedio() {
        return medio;
    }

    public void setMedio(MedioPago medio) {
        this.medio = medio;
    }

    public Long getFuentePagoId() {
        return fuentePagoId;
    }

    public void setFuentePagoId(Long fuentePagoId) {
        this.fuentePagoId = fuentePagoId;
    }

    public String getMedioDescripcion() {
        return medioDescripcion;
    }

    public void setMedioDescripcion(String medioDescripcion) {
        this.medioDescripcion = medioDescripcion;
    }

    public EstadoCobro getEstado() {
        return estado;
    }

    public void setEstado(EstadoCobro estado) {
        this.estado = estado;
    }

    public OrigenCobro getOrigen() {
        return origen;
    }

    public void setOrigen(OrigenCobro origen) {
        this.origen = origen;
    }

    public int getIntento() {
        return intento;
    }

    public void setIntento(int intento) {
        this.intento = intento;
    }

    public LocalDate getCicloHasta() {
        return cicloHasta;
    }

    public void setCicloHasta(LocalDate cicloHasta) {
        this.cicloHasta = cicloHasta;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public LocalDateTime getFechaCreacion() {
        return fechaCreacion;
    }

    public LocalDateTime getFechaResolucion() {
        return fechaResolucion;
    }

    public void setFechaResolucion(LocalDateTime fechaResolucion) {
        this.fechaResolucion = fechaResolucion;
    }
}
