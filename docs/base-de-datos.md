# Base de datos

PostgreSQL 17 en todos los entornos ([ADR-0003](adr/0003-postgresql-en-todos-los-entornos.md)). El esquema lo crea y evoluciona **Flyway**; Hibernate solo lo valida ([ADR-0004](adr/0004-migraciones-con-flyway-y-validate.md)).

## Diagrama entidad-relación

```mermaid
erDiagram
    SALONES ||--o{ USUARIOS : "tiene"
    SALONES ||--o{ SERVICIOS : "ofrece"
    SALONES ||--o{ CLIENTES : "atiende"
    SALONES ||--o{ CITAS : "agenda"
    SALONES ||--o{ SOLICITUDES_CONTACTO : "recibe"
    SALONES ||--o{ COBROS : "paga"
    USUARIOS ||--o{ CITAS : "atiende como estilista"
    USUARIOS ||--o{ ESTILISTA_SERVICIOS : ""
    SERVICIOS ||--o{ ESTILISTA_SERVICIOS : ""
    SERVICIOS ||--o{ CITAS : ""
    CLIENTES ||--o{ CITAS : "reserva"
    USUARIOS ||--o{ SESIONES_REFRESCO : "inicia sesión"

    SALONES {
        bigint id PK
        varchar slug UK
        varchar plan "GRATIS | SOLO | EQUIPO"
        int creditos_ia "cupo de IA del mes, >= 0"
        varchar periodo "MENSUAL | ANUAL, null en GRATIS"
        date vigente_hasta "null en GRATIS"
        bigint fuente_pago_id "fuente de Wompi"
        varchar tipo_medio_pago "CARD | NEQUI"
        int dia_corte "día en que empieza cada ciclo"
        varchar plan_siguiente "cambio programado, o null"
        varchar periodo_siguiente "null si no hay cambio"
        boolean renovacion_automatica
        boolean en_prueba
        boolean prueba_usada "una prueba por salón"
        time hora_apertura
        time hora_cierre
        int intervalo_minutos
        boolean abre_domingos
    }
    USUARIOS {
        bigint id PK
        bigint salon_id FK
        varchar email UK
        varchar password "BCrypt"
        varchar rol "DUENO | ESTILISTA | ADMIN"
        boolean activo
    }
    SERVICIOS {
        bigint id PK
        bigint salon_id FK
        int duracion_minutos "15 a 480"
        int precio "> 0, pesos"
        boolean activo
    }
    ESTILISTA_SERVICIOS {
        bigint estilista_id PK,FK
        bigint servicio_id PK,FK
    }
    CLIENTES {
        bigint id PK
        bigint salon_id FK
        varchar telefono "único por salón"
    }
    CITAS {
        bigint id PK
        bigint salon_id FK
        bigint cliente_id FK
        bigint estilista_id FK
        bigint servicio_id FK
        timestamp inicio
        timestamp fin "> inicio"
        int precio "congelado al agendar"
        varchar estado
        varchar origen "SALON | EN_LINEA"
    }
    SOLICITUDES_CONTACTO {
        bigint id PK
        bigint salon_id FK
        varchar mensajes "máx. 2000"
        varchar motivo
        varchar estado
    }
    COBROS {
        bigint id PK
        bigint salon_id FK
        varchar referencia UK "la que se envía a Wompi"
        varchar wompi_transaccion_id UK
        varchar plan "SOLO | EQUIPO"
        varchar periodo "MENSUAL | ANUAL"
        int monto "pesos, > 0"
        varchar medio "CARD | NEQUI"
        varchar estado "PENDIENTE | APROBADO | RECHAZADO"
        varchar origen "SUSCRIPCION | RENOVACION | CAMBIO_PLAN"
        int intento "1 a 4 en las renovaciones"
        date ciclo_hasta "ciclo que renueva, solo en RENOVACION"
    }
    SESIONES_REFRESCO {
        bigint id PK
        bigint usuario_id FK
        varchar hash UK "SHA-256"
        varchar familia
        timestamptz expira_en
        timestamptz expira_absoluto
        timestamptz usado_en
        timestamptz revocado_en
    }
```

## Índices y por qué existen

PostgreSQL **no crea índices automáticamente en las llaves foráneas**. Cada índice responde a una consulta concreta:

| Índice | Consulta que acelera |
|---|---|
| `idx_citas_estilista_inicio` | Detectar cruces al agendar y calcular la disponibilidad de un estilista |
| `idx_citas_salon_inicio` | La agenda del día del salón (`GET /api/citas?fecha=`) |
| `idx_citas_cliente`, `idx_citas_servicio` | Búsquedas por cliente o servicio, y verificación de las FK |
| `idx_servicios_salon` | Catálogo del salón |
| `idx_usuarios_salon_rol` | Listar los estilistas de un salón y contar los activos del plan Solo |
| `idx_estilista_servicios_servicio` | Estilistas que ofrecen un servicio |
| `idx_solicitudes_salon_fecha` | Bandeja de solicitudes, de la más reciente a la más antigua |
| `idx_cobros_salon_fecha` | Historial de cobros del salón y buscar si hay uno en proceso |
| `uk_cobros_un_pendiente_por_salon` (único parcial, `where estado = 'PENDIENTE'`) | Red de seguridad: un salón nunca tiene dos cobros en proceso, aunque el job y el dueño cobren al mismo tiempo (R52) |
| `uk_cobros_renovacion_aprobada` (único parcial, solo renovaciones aprobadas) | Red de seguridad: un ciclo se renueva una sola vez (R52) |
| `idx_sesion_familia` | Revocar una sesión completa |
| `idx_sesion_expira_absoluto` | Limpieza diaria de sesiones vencidas |
| `idx_sesion_usuario` | Sesiones de un usuario |

Los `unique` (`slug`, `email`, `hash`, `salon_id + telefono`, `referencia` y `wompi_transaccion_id` de los cobros) ya crean su propio índice.

## Integridad en la base de datos

Las reglas viven en Java, pero la base de datos tiene una **segunda barrera** contra bugs y cambios hechos a mano:

- `check` en todos los enums: estado, origen, plan, rol, motivo.
- `ck_citas_fin_despues_de_inicio`, `ck_servicios_duracion` (15 a 480), `ck_servicios_precio_positivo`, `ck_salones_creditos_no_negativos`, `ck_salones_horario` (apertura antes del cierre).
- `ck_salones_cambio_completo` (plan y periodo siguientes van juntos) y `ck_cobros_ciclo_renovacion` (solo las renovaciones tienen `ciclo_hasta`).
- Todas las constraints tienen nombre legible (`fk_citas_cliente`, `uk_salones_slug`…), así un error de PostgreSQL dice qué regla se violó.

## Flyway: reglas de trabajo

| Regla | Por qué |
|---|---|
| Archivos en `src/main/resources/db/migration/V<n>__descripcion.sql`, con **dos** guiones bajos | Con uno solo, Flyway ignora el archivo sin avisar |
| Nunca se edita una migración aplicada | Flyway guarda el checksum de cada una; si cambia, la app no arranca |
| Cada cambio de entidad va con su migración en el **mismo PR** | `validate` no detecta todo (ver abajo) |
| Agregar un valor a un enum persistido requiere una migración que actualice su `check` | Si no, PostgreSQL rechaza el valor nuevo |
| En tablas grandes, crear índices con `create index concurrently` en una migración aparte | Evita bloquear la tabla en producción |

### Qué valida `ddl-auto=validate` y qué no

| Valida ✅ | No valida ❌ |
|---|---|
| Que existan las tablas de cada entidad | Longitud de los `varchar` |
| Que existan las columnas mapeadas | `nullable`, `unique`, índices, `check` |
| Que los tipos sean compatibles | Llaves foráneas |

## Operaciones comunes

```bash
# Encender o apagar la base local
docker compose up -d
docker compose down

# Empezar de cero (BORRA los datos locales)
docker compose down -v && docker compose up -d

# Consola SQL
docker exec -it sillon-postgres psql -U sillon -d sillon

# Estado de las migraciones
docker exec sillon-postgres psql -U sillon -d sillon -c "select version, description, success, installed_on from flyway_schema_history order by installed_rank;"
```

## Producción

- **Base nueva y vacía:** Flyway la crea desde `V1`. No se reutiliza la base del despliegue del curso.
- **Conexión:** directa o *session pooler* (puerto 5432), **no** *transaction pooler* (6543). Flyway necesita una sesión estable para su bloqueo de migración.
- **Pool de conexiones:** `spring.datasource.hikari.maximum-pool-size=5`, pensado para los planes gratuitos de PostgreSQL gestionado. Súbelo según el plan.
- Respaldos y restauración: ver [`operacion.md`](operacion.md).
