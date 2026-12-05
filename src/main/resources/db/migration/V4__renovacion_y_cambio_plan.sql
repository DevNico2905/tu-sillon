-- =====================================================================
-- V4 · Renovación automática, cambio de medio y cambio de plan (B16, SPEC R52 a R55)
--   * salones: tipo del medio guardado, día de corte del ciclo y cambio de plan programado
--   * cobros: de dónde viene cada cobro, número de intento y ciclo que renueva
-- =====================================================================

-- Tipo del medio guardado (CARD o NEQUI): la renovación lo necesita para cobrar
alter table salones add column tipo_medio_pago varchar(10);
alter table salones add constraint ck_salones_tipo_medio_pago check (tipo_medio_pago in ('CARD', 'NEQUI'));

-- Los salones que ya pagaron en el B15 toman el tipo del último cobro hecho con su fuente
update salones s
set tipo_medio_pago = (select c.medio
                       from cobros c
                       where c.salon_id = s.id and c.fuente_pago_id = s.fuente_pago_id
                       order by c.id desc
                       limit 1)
where s.fuente_pago_id is not null;

-- Día del mes en que empieza cada ciclo: evita que la fecha de corte se corra (31 de enero → 28 de febrero → 31 de marzo)
alter table salones add column dia_corte integer;
alter table salones add constraint ck_salones_dia_corte check (dia_corte between 1 and 31);

update salones
set dia_corte = extract(day from vigente_hasta + interval '1 day')::integer
where vigente_hasta is not null and en_prueba = false;

-- Cambio a un plan menor programado para el final del periodo (R54)
alter table salones add column plan_siguiente varchar(10);
alter table salones add column periodo_siguiente varchar(10);
alter table salones add constraint ck_salones_plan_siguiente check (plan_siguiente in ('SOLO', 'EQUIPO'));
alter table salones add constraint ck_salones_periodo_siguiente check (periodo_siguiente in ('MENSUAL', 'ANUAL'));
alter table salones add constraint ck_salones_cambio_completo
    check ((plan_siguiente is null) = (periodo_siguiente is null));

-- Origen e intento de cada cobro. Los del B15 son todos SUSCRIPCION en su primer intento
alter table cobros add column origen varchar(15) not null default 'SUSCRIPCION';
alter table cobros add column intento integer not null default 1;
alter table cobros add column ciclo_hasta date;
alter table cobros add constraint ck_cobros_origen check (origen in ('SUSCRIPCION', 'RENOVACION', 'CAMBIO_PLAN'));
alter table cobros add constraint ck_cobros_intento check (intento between 1 and 10);
alter table cobros add constraint ck_cobros_ciclo_renovacion check ((origen = 'RENOVACION') = (ciclo_hasta is not null));

-- Red de seguridad contra cobros dobles: un salón nunca tiene dos cobros en proceso,
-- y un ciclo se renueva una sola vez aunque el job corra dos veces
create unique index uk_cobros_un_pendiente_por_salon on cobros (salon_id) where estado = 'PENDIENTE';
create unique index uk_cobros_renovacion_aprobada on cobros (salon_id, ciclo_hasta)
    where origen = 'RENOVACION' and estado = 'APROBADO';
