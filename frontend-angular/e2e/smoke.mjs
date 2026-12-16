// Prueba de navegador reproducible sin AWS. Las API y Cognito son simulados.
// El objetivo es comprobar la UI, PKCE/state y llamadas HTTP; NO valida el IdP real.
import { chromium } from 'playwright';
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';

const base = 'http://localhost:5173';
const api = 'https://api.eft-test.invalid';
const idp = 'https://cognito.eft-test.invalid';
const clientId = 'eft-test-client';
const cors = {'access-control-allow-origin': base, 'access-control-allow-methods': 'GET, POST, PUT, DELETE, OPTIONS', 'access-control-allow-headers': 'authorization, content-type'};
const browser = await chromium.launch({headless: true});
const context = await browser.newContext();
const page = await context.newPage();
let mode = true;
let seq = 1;
let orders = [];
let checkedBearer = false;
let authentications = 0;
let lastOAuth;
const syntheticToken = () => 'header.' + Buffer.from(JSON.stringify({
  token_use: 'access', client_id: clientId,
  exp: Math.floor(Date.now() / 1000) + 300, 'cognito:groups': ['APROBADOR']
})).toString('base64url') + '.test-signature';

try {
  await context.route(base + '/config.json', async route => route.fulfill({
    json: {modoLocal: mode, apiUrl: api, reportingUrl: api, auditUrl: api, cognitoDomain: idp, clientId, redirectUri: base+'/'}
  }));
  await context.route(api + '/**', async route => {
    const request = route.request();
    if (request.method() === 'OPTIONS') return route.fulfill({status: 204, headers: cors});
    const url = new URL(request.url());
    const method = request.method();
    const id = Number(url.pathname.split('/')[2]);
    if (!mode && request.headers().authorization === 'Bearer ' + await page.evaluate(() => sessionStorage.getItem('access_token'))) checkedBearer = true;
    let data;
    if (url.pathname === '/pedidos' && method === 'GET') data = orders;
    else if (url.pathname === '/pedidos' && method === 'POST') {
      data = {id: seq++, descripcion: request.postDataJSON().descripcion, estado: 'PENDIENTE', comentario: null};
      orders.push(data);
    } else if (url.pathname.endsWith('/aprobar') && method === 'PUT') {
      data = orders.find(o => o.id === id); data.estado = 'APROBADO'; data.comentario = request.postDataJSON().comentario;
    } else if (url.pathname.endsWith('/rechazar') && method === 'PUT') {
      data = orders.find(o => o.id === id); data.estado = 'RECHAZADO'; data.comentario = request.postDataJSON().comentario;
    } else if (/^\/pedidos\/\d+$/.test(url.pathname) && method === 'PUT') {
      data = orders.find(o => o.id === id); data.descripcion = request.postDataJSON().descripcion;
    } else if (/^\/pedidos\/\d+$/.test(url.pathname) && method === 'DELETE') {
      orders = orders.filter(o => o.id !== id); data = {};
    } else if (url.pathname === '/reportes/metricas') {
      data = {totalEventos: 8, pedidosObservados: 2, eventosUltimoMinuto: 2, eventosPorTipo: {PEDIDO_APROBADO: 1}, calculadoEn: new Date().toISOString()};
    } else if (url.pathname === '/auditoria/eventos') {
      data = {content: [{eventId:'test',pedidoId:1,tipo:'PEDIDO_APROBADO',estado:'APROBADO',actor:'prueba',occurredAt:new Date().toISOString()}],totalElements:1};
    } else return route.fulfill({status: 404, headers: cors});
    return route.fulfill({json: data, headers: cors});
  });
  await context.route(idp + '/**', async route => {
    const req = route.request();
    const u = new URL(req.url());
    if (req.method() === 'OPTIONS') return route.fulfill({status: 204, headers: cors});
    if (u.pathname === '/oauth2/authorize') {
      lastOAuth = u.searchParams;
      assert.equal(lastOAuth.get('response_type'), 'code');
      assert.equal(lastOAuth.get('code_challenge_method'), 'S256');
      assert.ok(lastOAuth.get('state'));
      return route.fulfill({status: 302, headers: {location: base+'/?code=test-code&state='+lastOAuth.get('state')}});
    }
    if (u.pathname === '/oauth2/token') {
      const params = new URLSearchParams(req.postData());
      assert.equal(params.get('code'), 'test-code');
      assert.equal(createHash('sha256').update(params.get('code_verifier')).digest('base64url'), lastOAuth.get('code_challenge'));
      authentications++;
      return route.fulfill({json: {access_token: syntheticToken(), refresh_token:'not-stored'}, headers: cors});
    }
    if (u.pathname === '/logout') return route.fulfill({status: 302, headers: {location: base+'/'}});
    return route.fulfill({status: 404});
  });
  page.setDefaultTimeout(20000);
  await page.goto(base);
  await page.getByText('MODO LOCAL · SOLICITANTE').waitFor();
  await page.getByPlaceholder('Ej: Compra de 5 notebooks para oficina').fill('Pedido smoke');
  await page.getByRole('button', {name:'Crear pedido',exact:true}).click();
  await page.getByText('Pedido smoke',{exact:true}).waitFor();
  page.once('dialog', d => d.accept('Pedido editado'));
  await page.getByRole('button',{name:'Editar',exact:true}).click();
  await page.getByText('Pedido editado',{exact:true}).waitFor();
  await page.getByRole('button',{name:'Cambiar a APROBADOR'}).click();
  await page.getByRole('button',{name:'Aprobar',exact:true}).click();
  await page.getByText('APROBADO',{exact:true}).first().waitFor();
  await page.getByText('Eventos procesados',{exact:true}).waitFor();
  await page.getByText('Historial de acciones',{exact:true}).waitFor();
  assert.equal(orders[0].estado, 'APROBADO');
  await page.getByRole('button',{name:'Cambiar a SOLICITANTE'}).click();
  await page.getByPlaceholder('Ej: Compra de 5 notebooks para oficina').fill('Pedido rechazo');
  await page.getByRole('button',{name:'Crear pedido',exact:true}).click();
  await page.getByText('Pedido rechazo',{exact:true}).waitFor();
  await page.getByRole('button',{name:'Cambiar a APROBADOR'}).click();
  await page.getByPlaceholder('Escribe un comentario para aprobar o rechazar').fill('No autorizado');
  await page.getByRole('button',{name:'Rechazar',exact:true}).click();
  await page.getByText('RECHAZADO',{exact:true}).first().waitFor();
  console.log('OK: vistas locales, creación, edición, aprobación, rechazo y métricas/auditoría simuladas');

  mode = false;
  await page.goto(base+'/?code=invalid&state=invalid');
  await page.getByText('La respuesta OAuth no coincide con la solicitud de inicio de sesión.').waitFor();
  assert.equal(authentications, 0);
  await page.getByRole('button',{name:'Iniciar sesión con Cognito'}).click();
  await page.getByRole('button',{name:'Cerrar sesión'}).waitFor();
  await page.getByText('Historial de acciones',{exact:true}).waitFor();
  await page.getByText('Pedido editado',{exact:true}).waitFor();
  assert.equal(authentications, 1);
  assert.equal(checkedBearer, true);
  assert.equal(await page.evaluate(() => sessionStorage.getItem('refresh_token')), null);
  assert.equal(await page.evaluate(() => sessionStorage.getItem('oauth_state')), null);
  await page.getByRole('button',{name:'Cerrar sesión'}).click();
  await page.getByRole('button',{name:'Iniciar sesión con Cognito'}).waitFor();
  assert.equal(await page.evaluate(() => sessionStorage.getItem('access_token')),null);
  console.log('OK: OAuth simulado, rechazo state incorrecto, PKCE S256, Bearer, rol y cierre de sesión');
} finally {
  await browser.close();
}
