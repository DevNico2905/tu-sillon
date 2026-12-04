-- =====================================================================
-- V2 · Planes Gratis, Solo y Equipo (B14, SPEC R45 y R46)
--   * PRO pasa a EQUIPO, que es el plan sin límite de estilistas
--   * periodo (MENSUAL o ANUAL) y vigente_hasta: null en GRATIS
--   * creditos_ia pasa a ser el cupo de IA del mes: GRATIS no incluye IA
--   * se retira Stripe: la columna de la suscripción y la tabla de eventos
-- =====================================================================

alter table salones drop constraint ck_salones_plan;
update salones set plan = 'EQUIPO' where plan = 'PRO';
alter table salones add constraint ck_salones_plan check (plan in ('GRATIS', 'SOLO', 'EQUIPO'));

alter table salones add column periodo varchar(10);
alter table salones add column vigente_hasta date;

-- Los salones que eran PRO conservan 30 días de plan pagado desde hoy; después renuevan con Wompi (B15)
update salones set periodo = 'MENSUAL', vigente_hasta = current_date + 30 where plan = 'EQUIPO';

alter table salones add constraint ck_salones_periodo check (periodo in ('MENSUAL', 'ANUAL'));
-- Un plan pago siempre tiene periodo y fecha de vigencia; GRATIS no tiene ninguno de los dos
alter table salones add constraint ck_salones_plan_pagado check (
    (plan = 'GRATIS' and periodo is null and vigente_hasta is null)
    or (plan <> 'GRATIS' and periodo is not null and vigente_hasta is not null)
);

-- Cupo de IA del mes según el plan (mismos valores que sillon.negocio.cupo-ia-*)
update salones set creditos_ia = 0 where plan = 'GRATIS';
update salones set creditos_ia = 3000 where plan = 'EQUIPO';

alter table salones drop column stripe_suscripcion_id;
drop table eventos_stripe;
