// Browser E2E con microservicios reales del Compose temporal. Sin IDaaS real.
// No ejecutarlo contra datos de negocio: crea, edita, aprueba, rechaza y elimina pedidos de prueba.
import { createRequire } from 'node:module';
import { mkdir } from 'node:fs/promises';
import assert from 'node:assert/strict';
const require = createRequire(new URL('../frontend-angular/package.json', import.meta.url));
const { chromium } = require('playwright');

const browser = await chromium.launch({headless: true});
const page = await browser.newPage({viewport:{width:1440,height:1000}, deviceScaleFactor:1});
const marker = 'UI EFT ' + Date.now();
const dir = 'eft-browser-evidence';
await mkdir(dir,{recursive:true});
page.setDefaultTimeout(30000);

const create = async description => {
  await page.getByPlaceholder('Ej: Compra de 5 notebooks para oficina').fill(description);
  await page.getByRole('button',{name:'Crear pedido',exact:true}).click();
  const row = page.locator('tbody tr').filter({hasText:description});
  await row.waitFor();
  return row;
};
const screenshot = name => page.screenshot({path:dir+'/'+name+'.png',fullPage:true});

try {
  await page.goto('http://localhost:5173');
  await page.getByText('MODO LOCAL · SOLICITANTE',{exact:true}).waitFor();
  const order = await create(marker+' aprobacion');
  const reject = await create(marker+' rechazo');
  const disposable = await create(marker+' temporal');
  const id = Number((await order.locator('td').first().innerText()).trim().replace('#',''));
  assert.ok(id > 0);
  page.once('dialog', d => d.accept(marker+' editado'));
  await order.getByRole('button',{name:'Editar',exact:true}).click();
  const edited = page.locator('tbody tr').filter({hasText:marker+' editado'});
  await edited.waitFor();
  await screenshot('01-solicitante-pedido-editado-local');
  page.once('dialog', d => d.accept());
  await disposable.getByRole('button',{name:'Eliminar',exact:true}).click();
  await disposable.waitFor({state:'detached'});
  console.log('OK: Angular real crea, edita y elimina mediante backend Docker');

  await page.getByRole('button',{name:'Cambiar a APROBADOR'}).click();
  await page.getByPlaceholder('Escribe un comentario para aprobar o rechazar').fill('Validacion real UI');
  await edited.getByRole('button',{name:'Aprobar',exact:true}).click();
  await edited.getByText('APROBADO',{exact:true}).waitFor();
  await page.getByPlaceholder('Escribe un comentario para aprobar o rechazar').fill('Rechazo real UI');
  await reject.getByRole('button',{name:'Rechazar',exact:true}).click();
  await reject.getByText('RECHAZADO',{exact:true}).waitFor();

  await page.getByText('Eventos procesados',{exact:true}).waitFor();
  await page.locator('app-analytics input[type=number]').fill(String(id));
  const audit = page.locator('app-analytics tbody tr').filter({hasText:'#'+id}).filter({hasText:'PEDIDO_APROBADO'});
  await audit.waitFor({timeout:90000});
  assert.equal(await edited.getByText('APROBADO',{exact:true}).count(),1);
  await screenshot('02-aprobador-reporteria-auditoria-local');
  console.log('OK: Angular real aprueba/rechaza y muestra reporte y auditoria Kafka');
  // Capturas adicionales de consolas del mismo clúster temporal de CI.
  // La captura visual es auxiliar: la validación técnica ya se ejecutó por API.
  const capture = async (name, fn) => {
    const consolePage = await browser.newPage({viewport:{width:1440,height:1000},deviceScaleFactor:1});
    consolePage.setDefaultTimeout(20000);
    try {
      await fn(consolePage);
      await consolePage.screenshot({path:dir+'/'+name+'.png',fullPage:true});
      console.log('OK: captura real '+name);
    } catch (e) {
      console.log('AVISO: captura opcional '+name+' no disponible: '+e.message.split('\n')[0]);
    } finally { await consolePage.close(); }
  };
  await capture('03-rabbitmq-colas-cluster-local', async p => {
    await p.goto('http://localhost:15674/');
    await p.locator('input[name=username]').fill('admin');
    await p.locator('input[name=password]').fill(process.env.LOCAL_RABBIT_PASSWORD || 'admin123');
    await p.locator('input[type=submit]').click();
    await p.getByText('Overview',{exact:true}).first().waitFor();
    await p.goto('http://localhost:15674/#/queues');
    await p.getByText('pedidos.events.queue',{exact:true}).first().waitFor();
    await p.getByText('pedidos.aprobaciones.dlq',{exact:true}).first().waitFor();
  });
  await capture('04-kafka-topicos-cluster-local', async p => {
    await p.goto('http://localhost:8090/ui/clusters/pedidos360/all-topics');
    await p.getByText('pedidos.eventos.v1',{exact:true}).first().waitFor();
    await p.getByText('pedidos.auditoria.v1',{exact:true}).first().waitFor();
  });

} finally {
  await browser.close();
}
