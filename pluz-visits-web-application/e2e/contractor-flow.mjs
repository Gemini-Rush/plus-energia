// E2E del panel del contratista contra el backend real (datos de ejemplo).
//   1) backend:  cd ../pluz-visits-web-services && mvn spring-boot:run
//   2) web:      npm start
//   3) e2e:      npm run e2e        (WEB_URL=http://localhost:4200 por defecto)
import { chromium } from 'playwright';
import assert from 'node:assert/strict';

const WEB = process.env.WEB_URL ?? 'http://localhost:4200';
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1440, height: 1000 } });
const step = (name) => console.log('  ✓', name);

try {
  await page.goto(`${WEB}/ingresar`);
  await page.fill('input[name=username]', 'carlos.ramos');
  await page.fill('input[name=password]', 'Pluz2026!');
  await page.click('button[type=submit]');
  await page.getByText('Los técnicos usan la app móvil').waitFor();
  step('un técnico no puede entrar al panel');

  await page.fill('input[name=username]', 'marco.lara');
  await page.click('button[type=submit]');
  await page.waitForURL('**/resumen');
  await page.getByText('Presencia del cliente').waitFor();
  await page.getByText('Rendimiento por técnico').waitFor();
  step('el coordinador ve los indicadores en vivo');

  await page.goto(`${WEB}/citas`);
  const row = page.locator('article.row', { hasText: 'María Quispe' });
  await row.waitFor();
  await row.locator('app-technician-picker .trigger').click();
  await page.locator('[role=option]', { hasText: 'Carlos Ramos' }).click();
  await row.getByRole('button', { name: 'Asignar' }).click();
  const sent = page.locator('section.sent');
  await sent.waitFor();
  assert.match(await sent.innerText(), /Te atenderá Carlos Ramos/);
  assert.equal(await page.locator('article.row', { hasText: 'María Quispe' }).count(), 0);
  step('asignar a Carlos Ramos envía el WhatsApp con su nombre y saca la cita de la lista');

  await page.goto(`${WEB}/rutas`);
  const carlos = page.locator('article.route', { hasText: 'Carlos Ramos' });
  await carlos.waitFor();
  await carlos.getByText('María Quispe').waitFor();
  const orders = await carlos.locator('.node').allInnerTexts();
  assert.deepEqual(orders.map(Number), orders.map((_, i) => i + 1));
  step('María Quispe aparece en la ruta de Carlos, con las paradas numeradas en orden');

  await page.goto(`${WEB}/tecnicos`);
  await page.getByText('Ruta de hoy de Carlos Ramos').waitFor();
  step('la ficha del técnico muestra su ruta de hoy');
  console.log('E2E OK');
} catch (error) {
  await page.screenshot({ path: 'e2e/failure.png', fullPage: true });
  console.error('E2E falló:', error.message);
  process.exitCode = 1;
} finally {
  await browser.close();
}
