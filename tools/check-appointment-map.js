// playwright-cli run-code --filename=tools/check-appointment-map.js
// Run as Banco on the fresh academic scenario "Sostegno scolastico" / +SUD.
// Exercises the form in memory only. Reload to restore the initial venue.
async page => {
  const panel = page.locator('[data-appt-picker]:visible').first();
  const map = panel.locator('[data-appt-canvas]');
  const legend = panel.getByRole('list', { name: 'Legenda della mappa' });
  const point = map.locator('.v366-marker');
  const field = name => panel.locator('[name="' + name + '"]');
  const check = (condition, message) => { if (!condition) throw new Error(message); };

  await map.scrollIntoViewIfNeeded();
  await legend.getByText('Salerno', { exact: true }).waitFor();
  await map.getByText('Confini ISTAT 2023', { exact: false }).waitFor();
  await legend.getByText('Posizione approssimativa').waitFor();
  await point.press('Enter');
  await map.locator('.leaflet-popup').waitFor();
  await map.getByRole('button', { name: 'Ricentra la mappa' }).click();
  await map.locator('.leaflet-popup').waitFor({ state: 'hidden' });

  await panel.getByRole('button', { name: 'Rimuovi posizione' }).click();
  await legend.getByText('Posizione non disponibile').waitFor();
  check(!await point.count(), 'Punto inatteso senza coordinate');
  for (const name of ['latitude', 'longitude']) check(!await field(name).inputValue(), name);
  await field('venue').fill('Via Roma 1');
  await panel.getByRole('option').filter({ hasText: /^Via Roma 1$/ }).first().click();
  await legend.getByText('Posizione precisa').waitFor();
  const saved = await field('latitude').inputValue();
  check(saved && await field('longitude').inputValue(), 'Coordinate mancanti');
  await legend.getByRole('button', { name: 'Dettaglio strada' }).click();
  await map.getByRole('button', { name: 'Ricentra la mappa' }).click();
  check(await field('latitude').inputValue() === saved, 'Lo zoom ha cambiato il punto');
  const box = await point.boundingBox();
  await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2);
  await page.mouse.down();
  await page.mouse.move(box.x + box.width / 2, box.y - 8, { steps: 8 });
  await page.mouse.up();
  check(await field('latitude').inputValue() !== saved, 'Correzione manuale non applicata');
  return 'OK';
}
