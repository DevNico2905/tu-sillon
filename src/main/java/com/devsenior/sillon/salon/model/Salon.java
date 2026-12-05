package com.devsenior.sillon.salon.model;

import com.devsenior.sillon.pago.model.MedioPago;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** El inquilino del SaaS: cada dato de Sillón pertenece a un salón. */
@Entity
@Table(name = "salones")
public class Salon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, unique = true, length = 120)
    private String slug;

    @Column(nullable = false, length = 60)
    private String ciudad;

    @Column(nullable = false, length = 150)
    private String direccion;

    @Column(nullable = false, length = 30)
    private String telefono;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Plan plan;

    /** Cupo de IA que le queda al salón este mes (uso justo, R46). No es un dato comercial. */
    @Column(nullable = false)
    private int creditosIa;

    /** Null en GRATIS. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Periodo periodo;

    /** Último día pagado del plan. Null en GRATIS. */
    private LocalDate vigenteHasta;

    /** Fuente de pago de Wompi que se cobra en cada renovación (R48). Null si nunca pagó. */
    private Long fuentePagoId;

    /** Descripción del medio para mostrar, por ejemplo "VISA •••• 4242" o "Nequi •••• 1111". */
    @Column(length = 40)
    private String medioPago;

    /** Tipo de la fuente guardada: la renovación lo necesita para cobrar (R52). */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private MedioPago tipoMedioPago;

    /** Día del mes en que empieza cada ciclo pagado. Evita que la fecha de corte se corra en meses cortos. */
    private Integer diaCorte;

    /** Plan menor programado para el final del periodo (R54). Null si no hay cambio programado. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Plan planSiguiente;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Periodo periodoSiguiente;

    @Column(nullable = false)
    private boolean renovacionAutomatica;

    /** El plan actual es la prueba gratis (R50). */
    @Column(nullable = false)
    private boolean enPrueba;

    /** Cada salón tiene una sola prueba gratis (R50). */
    @Column(nullable = false)
    private boolean pruebaUsada;

    @Embedded
    private ConfiguracionSalon configuracion;

    @Column(nullable = false)
    private LocalDateTime fechaCreacion;

    @PrePersist
    void alCrear() {
        fechaCreacion = LocalDateTime.now(ZoneId.of("America/Bogota"));
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getCiudad() {
        return ciudad;
    }

    public void setCiudad(String ciudad) {
        this.ciudad = ciudad;
    }

    public String getDireccion() {
        return direccion;
    }

    public void setDireccion(String direccion) {
        this.direccion = direccion;
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public Plan getPlan() {
        return plan;
    }

    public void setPlan(Plan plan) {
        this.plan = plan;
    }

    public int getCreditosIa() {
        return creditosIa;
    }

    public void setCreditosIa(int creditosIa) {
        this.creditosIa = creditosIa;
    }

    public Periodo getPeriodo() {
        return periodo;
    }

    public void setPeriodo(Periodo periodo) {
        this.periodo = periodo;
    }

    public LocalDate getVigenteHasta() {
        return vigenteHasta;
    }

    public void setVigenteHasta(LocalDate vigenteHasta) {
        this.vigenteHasta = vigenteHasta;
    }

    public Long getFuentePagoId() {
        return fuentePagoId;
    }

    public void setFuentePagoId(Long fuentePagoId) {
        this.fuentePagoId = fuentePagoId;
    }

    public String getMedioPago() {
        return medioPago;
    }

    public void setMedioPago(String medioPago) {
        this.medioPago = medioPago;
    }

    public boolean isRenovacionAutomatica() {
        return renovacionAutomatica;
    }

    public void setRenovacionAutomatica(boolean renovacionAutomatica) {
        this.renovacionAutomatica = renovacionAutomatica;
    }

    public boolean isEnPrueba() {
        return enPrueba;
    }

    public void setEnPrueba(boolean enPrueba) {
        this.enPrueba = enPrueba;
    }

    public boolean isPruebaUsada() {
        return pruebaUsada;
    }

    public void setPruebaUsada(boolean pruebaUsada) {
        this.pruebaUsada = pruebaUsada;
    }

    public MedioPago getTipoMedioPago() {
        return tipoMedioPago;
    }

    public void setTipoMedioPago(MedioPago tipoMedioPago) {
        this.tipoMedioPago = tipoMedioPago;
    }

    public Integer getDiaCorte() {
        return diaCorte;
    }

    public void setDiaCorte(Integer diaCorte) {
        this.diaCorte = diaCorte;
    }

    public Plan getPlanSiguiente() {
        return planSiguiente;
    }

    public Periodo getPeriodoSiguiente() {
        return periodoSiguiente;
    }

    /** Programa (o con nulls, quita) el cambio de plan del final del periodo. */
    public void programarCambio(Plan plan, Periodo periodo) {
        this.planSiguiente = plan;
        this.periodoSiguiente = periodo;
    }

    public boolean tieneCambioProgramado() {
        return planSiguiente != null;
    }

    /** Tiene un plan pagado (no la prueba), con o sin vigencia. */
    public boolean tienePlanPagado() {
        return plan != Plan.GRATIS && !enPrueba && vigenteHasta != null;
    }

    public ConfiguracionSalon getConfiguracion() {
        return configuracion;
    }

    public void setConfiguracion(ConfiguracionSalon configuracion) {
        this.configuracion = configuracion;
    }

    public LocalDateTime getFechaCreacion() {
        return fechaCreacion;
    }

    public void setFechaCreacion(LocalDateTime fechaCreacion) {
        this.fechaCreacion = fechaCreacion;
    }
}
