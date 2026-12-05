// Prueba de punta a punta del B16 (renovación, cambio de medio y cambio de plan) contra el backend local
// y el SANDBOX real de Wompi.
//
// Requisitos:
//   1. secrets.properties con las 4 llaves de Wompi en modo de pruebas.
//   2. Backend corriendo en http://localhost:8080 con el B16.
//   3. PostgreSQL local de compose.yaml (contenedor sillon-postgres): el script mueve fechas para simular
//      que pasaron los días, y convierte en ADMIN a un usuario de prueba para correr los jobs.
//
// Uso: node scripts/probar-b16.mjs
//
// Gasta 3 registros (el límite es 3 por hora): reinicia el backend antes de correrlo.
// Solo toca los salones y el usuario que el mismo script crea.

import { execFileSync } from "node:child_process";

const API = process.env.API ?? "http://localhost:8080";
const WOMPI = "https://sandbox.wompi.co/v1";
let fallas = 0;

function revisar(condicion, texto) {
  if (!condicion) fallas++;
  console.log(`${condicion ? "OK   " : "FALLA"} ${texto}`);
}

async function pedir(url, { metodo = "GET", cuerpo, token } = {}) {
  const res = await fetch(url, {
    method: metodo,
    headers: { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: cuerpo ? JSON.stringify(cuerpo) : undefined,
  });
  const texto = await res.text();
  let datos = null;
  try {
    datos = texto ? JSON.parse(texto) : null;
  } catch {
    datos = texto;
  }
  return { estado: res.status, datos };
}

const api = (ruta, opciones) => pedir(API + ruta, opciones);

function exigir(r, esperado, paso) {
  if (r.estado !== esperado) throw new Error(`${paso}: esperaba ${esperado} y llegó ${r.estado} ${JSON.stringify(r.datos)}`);
  return r.datos;
}

const esperar = (ms) => new Promise((r) => setTimeout(r, ms));

/** SQL directo en la base local. Solo valores que genera este script: ids numéricos, fechas y correos propios. */
function sql(consulta) {
  return execFileSync("docker", ["exec", "sillon-postgres", "psql", "-U", "sillon", "-d", "sillon", "-tAc", consulta], {
    encoding: "utf8",
  }).trim();
}

// ---------- Fechas: la misma cuenta que Vigencia.java ----------
const hoy = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Bogota" }).format(new Date());
const fecha = (texto) => new Date(`${texto}T00:00:00Z`);
const texto = (d) => d.toISOString().slice(0, 10);
const masDias = (t, n) => texto(new Date(fecha(t).getTime() + n * 86400000));
const diasEntre = (a, b) => Math.round((fecha(b) - fecha(a)) / 86400000);
const diasDelMes = (ano, mes) => new Date(Date.UTC(ano, mes + 1, 0)).getUTCDate();
function masMeses(t, n) {
  const d = fecha(t);
  const ano = d.getUTCFullYear() + Math.floor((d.getUTCMonth() + n) / 12);
  const mes = (d.getUTCMonth() + n) % 12;
  return texto(new Date(Date.UTC(ano, mes, Math.min(d.getUTCDate(), diasDelMes(ano, mes)))));
}
/** Último día pagado de un ciclo mensual que empieza en inicio, con ese día de corte. */
function finMensual(inicio, diaCorte) {
  const siguiente = fecha(masMeses(inicio, 1));
  const ano = siguiente.getUTCFullYear();
  const mes = siguiente.getUTCMonth();
  return masDias(texto(new Date(Date.UTC(ano, mes, Math.min(diaCorte, diasDelMes(ano, mes))))), -1);
}
function creditoMensual(precio, vigenteHasta) {
  const siguienteCorte = masDias(vigenteHasta, 1);
  const inicio = masMeses(siguienteCorte, -1);
  const porUsar = Math.max(0, Math.min(diasEntre(inicio, siguienteCorte), diasEntre(hoy, siguienteCorte)));
  return Math.round((precio * porUsar) / diasEntre(inicio, siguienteCorte));
}
const diaDeHoy = Number(hoy.slice(8, 10));

// ---------- Lo que hace el navegador y el front ----------
async function registrar(nombre) {
  const marca = `${Date.now()}-${Math.floor(Math.random() * 1000)}`;
  const email = `b16-${marca}@prueba.co`;
  const r = await api("/api/auth/registro", {
    metodo: "POST",
    cuerpo: {
      salonNombre: `${nombre} ${marca}`,
      ciudad: "Rionegro",
      direccion: "Calle 1 # 2-3",
      telefono: "3001234567",
      nombre: "Dueño B16",
      email,
      password: "Prueba-B16-2026",
    },
  });
  if (r.estado === 429) throw new Error("429 en el registro: el límite es 3 por hora. Reinicia el backend.");
  const datos = exigir(r, 201, "registro");
  return { token: datos.token, salonId: datos.salonId, email };
}

async function tokenizarTarjeta(llavePublica, numero) {
  const r = await pedir(`${WOMPI}/tokens/cards`, {
    metodo: "POST",
    token: llavePublica,
    cuerpo: { number: numero, cvc: "123", exp_month: "12", exp_year: "30", card_holder: "Prueba Sillon" },
  });
  return exigir(r, 201, "tokenizar tarjeta").data.id;
}

/** Aceptaciones nuevas en cada pago: Wompi no deja reusarlas. */
async function medio(sesion, numero) {
  const acep = exigir(await api("/api/pagos/aceptacion", { token: sesion }), 200, "aceptación");
  return {
    medio: "CARD",
    token: await tokenizarTarjeta(acep.llavePublica, numero),
    aceptacion: acep.aceptacion,
    aceptacionDatos: acep.aceptacionDatos,
    descripcionMedio: `VISA •••• ${numero.slice(-4)}`,
  };
}

async function esperarCobro(sesion, id) {
  for (let i = 0; i < 30; i++) {
    const cobro = exigir(await api(`/api/pagos/cobros/${id}`, { token: sesion }), 200, "consultar cobro");
    if (cobro.estado !== "PENDIENTE") return cobro;
    await esperar(2000);
  }
  throw new Error("El cobro siguió PENDIENTE después de 60 segundos");
}

async function suscribirSolo(sesion) {
  const cobro = exigir(
    await api("/api/pagos/suscripcion", {
      metodo: "POST",
      token: sesion,
      cuerpo: { plan: "SOLO", periodo: "MENSUAL", ...(await medio(sesion, "4242424242424242")) },
    }),
    200,
    "suscribir",
  );
  return esperarCobro(sesion, cobro.id);
}

const salon = async (sesion) => exigir(await api("/api/salon", { token: sesion }), 200, "mi salón");
const cobros = async (sesion) => exigir(await api("/api/pagos/cobros", { token: sesion }), 200, "historial");
const correrJobs = async (admin) => exigir(await api("/api/admin/pagos/jobs", { metodo: "POST", token: admin }), 200, "jobs");
const moverVencimiento = (salonId, dia) => sql(`update salones set vigente_hasta = '${dia}' where id = ${Number(salonId)}`);

try {
  console.log(`Hoy en Bogotá: ${hoy}\n`);
  const a = await registrar("Prueba B16 cambio de plan");
  const b = await registrar("Prueba B16 gracia");
  const admin = await registrar("Prueba B16 admin");
  sql(`update usuarios set rol = 'ADMIN' where email = '${admin.email}'`);
  const tokenAdmin = exigir(
    await api("/api/auth/login", { metodo: "POST", cuerpo: { email: admin.email, password: "Prueba-B16-2026" } }),
    200,
    "login del admin",
  ).token;

  // ---------------------------------------------------------------- Salón A
  console.log("— Subir de plan con prorrateo");
  revisar((await suscribirSolo(a.token)).estado === "APROBADO", "A pagó Solo mensual con la 4242");
  const mitadDeCiclo = masDias(hoy, 14);
  moverVencimiento(a.salonId, mitadDeCiclo);
  const esperado = 79900 - creditoMensual(39900, mitadDeCiclo);
  const subida = exigir(
    await api("/api/pagos/cambio-plan", { metodo: "POST", token: a.token, cuerpo: { plan: "EQUIPO", periodo: "MENSUAL" } }),
    200,
    "subir de plan",
  );
  revisar(subida.resultado === "INMEDIATO" && subida.cobro.monto === esperado,
    `subir a Equipo cobra $${subida.cobro.monto} (esperado $${esperado}: el plan nuevo menos lo no usado)`);
  revisar((await esperarCobro(a.token, subida.cobro.id)).estado === "APROBADO", "el cobro de la subida quedó APROBADO");
  let salonA = await salon(a.token);
  revisar(salonA.plan === "EQUIPO" && salonA.creditosIa === 3000 && salonA.vigenteHasta === finMensual(hoy, diaDeHoy),
    `A quedó en Equipo con cupo de 3000 y un ciclo nuevo desde hoy hasta ${salonA.vigenteHasta}`);

  console.log("\n— Bajar de plan: se programa");
  const bajada = exigir(
    await api("/api/pagos/cambio-plan", { metodo: "POST", token: a.token, cuerpo: { plan: "SOLO", periodo: "MENSUAL" } }),
    200,
    "bajar de plan",
  );
  revisar(bajada.resultado === "PROGRAMADO" && bajada.cobro === null && bajada.salon.plan === "EQUIPO"
    && bajada.salon.planSiguiente === "SOLO", "bajar a Solo queda programado, sin cobro, y sigue en Equipo");
  const cancelado = exigir(await api("/api/pagos/cambio-plan", { metodo: "DELETE", token: a.token }), 200, "cancelar cambio");
  revisar(cancelado.planSiguiente === null, "cancelar el cambio lo quita");
  exigir(
    await api("/api/pagos/cambio-plan", { metodo: "POST", token: a.token, cuerpo: { plan: "SOLO", periodo: "MENSUAL" } }),
    200,
    "volver a programar",
  );

  console.log("\n— Renovación el último día pagado, con el cambio programado");
  moverVencimiento(a.salonId, hoy);
  const corrida = await correrJobs(tokenAdmin);
  revisar(corrida.renovacionesIntentadas >= 1, `el job intentó ${corrida.renovacionesIntentadas} renovación(es)`);
  let historialA = await cobros(a.token);
  const renovacionA = historialA[0];
  revisar(renovacionA.origen === "RENOVACION" && renovacionA.plan === "SOLO" && renovacionA.monto === 39900
    && renovacionA.intento === 1, "la renovación cobró Solo ($39900) en el primer intento");
  revisar((await esperarCobro(a.token, renovacionA.id)).estado === "APROBADO", "la renovación quedó APROBADA");
  salonA = await salon(a.token);
  revisar(salonA.plan === "SOLO" && salonA.planSiguiente === null && salonA.vigenteHasta === finMensual(masDias(hoy, 1), diaDeHoy),
    `A pasó a Solo y el ciclo nuevo empieza mañana: vigente hasta ${salonA.vigenteHasta}`);

  await correrJobs(tokenAdmin);
  historialA = await cobros(a.token);
  revisar(historialA.length === 3, "correr los jobs otra vez no cobra de nuevo");

  // ---------------------------------------------------------------- Salón B
  console.log("\n— Pago fallido, gracia y cambio de medio");
  revisar((await suscribirSolo(b.token)).estado === "APROBADO", "B pagó Solo mensual con la 4242");
  const cambio = exigir(
    await api("/api/pagos/medio", { metodo: "PUT", token: b.token, cuerpo: await medio(b.token, "4111111111111111") }),
    200,
    "cambiar a la 4111",
  );
  revisar(cambio.cobro === null && cambio.salon.medioPago === "VISA •••• 1111", "con el plan al día, cambiar el medio no cobra");

  const ayer = masDias(hoy, -1);
  moverVencimiento(b.salonId, ayer);
  await correrJobs(tokenAdmin);
  let historialB = await cobros(b.token);
  const fallida = await esperarCobro(b.token, historialB[0].id);
  revisar(historialB[0].origen === "RENOVACION" && fallida.estado === "RECHAZADO",
    `la renovación con la 4111 quedó ${fallida.estado}: "${fallida.motivo}"`);
  let salonB = await salon(b.token);
  revisar(salonB.enGracia && salonB.plan === "SOLO" && salonB.proximoCobro === masDias(ayer, 3),
    `B sigue en Solo, en gracia, con el próximo intento el ${salonB.proximoCobro}`);

  await correrJobs(tokenAdmin);
  revisar((await cobros(b.token)).length === historialB.length, "máximo un intento por día");

  const arreglo = exigir(
    await api("/api/pagos/medio", { metodo: "PUT", token: b.token, cuerpo: await medio(b.token, "4242424242424242") }),
    200,
    "cambiar a la 4242 en gracia",
  );
  revisar(arreglo.cobro !== null && arreglo.cobro.intento === 2, "en gracia, cambiar el medio cobra de inmediato (intento 2)");
  revisar((await esperarCobro(b.token, arreglo.cobro.id)).estado === "APROBADO", "el cobro con el medio nuevo quedó APROBADO");
  salonB = await salon(b.token);
  revisar(!salonB.enGracia && salonB.vigenteHasta === finMensual(hoy, diaDeHoy),
    `B salió de la gracia y el ciclo sigue desde el vencido: vigente hasta ${salonB.vigenteHasta}`);
} catch (error) {
  fallas++;
  console.error(`\nFALLA inesperada: ${error.message}`);
}

console.log(fallas === 0 ? "\nTodo en verde." : `\n${fallas} prueba(s) fallaron.`);
process.exit(fallas === 0 ? 0 : 1);
