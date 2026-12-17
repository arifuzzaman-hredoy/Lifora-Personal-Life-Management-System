import { test, expect } from '@playwright/test';

/**
 * Core end-to-end flows against the isolated test backend (H2, fresh account).
 * Every test creates its own uniquely named data and cleans it up, so order does not matter.
 */

test('dashboard loads with real summary widgets', async ({ page }) => {
  await page.goto('/dashboard');
  await expect(page.getByRole('heading', { level: 1 })).toContainText(/Good \w+, E2E/);
  await expect(page.getByText('Tasks open')).toBeVisible();
  await expect(page.getByText("Today's schedule")).toBeVisible();
  await expect(page.getByText('Daily summary')).toBeVisible();
});

test('tasks: create, complete and delete', async ({ page }) => {
  const title = `E2E task ${Date.now()}`;
  await page.goto('/tasks');
  await page.getByRole('main').getByRole('button', { name: 'Add task', exact: true }).first().click();
  await page.locator('#tf-title').fill(title);
  await page.getByRole('button', { name: 'Create task' }).click();
  const row = page.locator('tr', { hasText: title });
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: `Complete ${title}` }).click();
  await expect(row.getByRole('button', { name: `Complete ${title}` })).toHaveCount(0);
  await row.getByRole('button', { name: 'Delete task' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Delete task' }).click();
  await expect(page.locator('tr', { hasText: title })).toHaveCount(0);
});

test('finance: add and delete a transaction', async ({ page }) => {
  const description = `E2E transaction ${Date.now()}`;
  await page.goto('/finance');
  await page.getByRole('tab', { name: 'Transactions' }).click();
  await page.getByRole('button', { name: 'Add transaction' }).first().click();
  await page.locator('#rm-amount').fill('123.45');
  await page.locator('#rm-description').fill(description);
  await page.getByRole('dialog').getByRole('button', { name: 'Create', exact: true }).click();
  const row = page.locator('tr', { hasText: description });
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: 'Delete' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Delete' }).click();
  await expect(page.locator('tr', { hasText: description })).toHaveCount(0);
});

test('AI assistant: executes a tool and requires confirmation for deletion', async ({ page, request }) => {
  const title = `E2E AI task ${Date.now()}`;
  await page.goto('/ai');
  const input = page.getByLabel('Message the assistant');
  await input.fill(`Add task ${title} tomorrow at 9am`);
  await page.getByRole('button', { name: 'Send' }).click();
  await expect.poll(async () => {
    const res = await request.get('/api/v1/tasks');
    const tasks = await res.json();
    return tasks.some((t: any) => t.title === title);
  }, { timeout: 30_000 }).toBe(true);

  const tasks = await (await request.get('/api/v1/tasks')).json();
  const created = tasks.find((t: any) => t.title === title);
  await input.fill(`delete task ${created.id}`);
  await page.getByRole('button', { name: 'Send' }).click();
  await page.getByRole('button', { name: 'Confirm' }).click();
  await expect.poll(async () => (await request.get(`/api/v1/tasks/${created.id}`)).status(), { timeout: 30_000 }).toBe(404);
});

test('AI memory: add and delete from settings', async ({ page }) => {
  const memory = `E2E memory ${Date.now()}`;
  await page.goto('/settings');
  await page.getByRole('tab', { name: 'AI & integrations' }).click();
  await page.getByLabel('New memory').fill(memory);
  await page.getByRole('button', { name: 'Add memory' }).click();
  await expect(page.getByText(memory)).toBeVisible();
  await page.getByRole('button', { name: 'Delete memory' }).first().click();
  await page.getByRole('dialog').getByRole('button', { name: 'Delete memory' }).click();
  await expect(page.getByText(memory)).toHaveCount(0);
});

test('notifications: send a test notification, mark it read and delete it', async ({ page }) => {
  await page.goto('/notifications');
  await page.getByRole('button', { name: 'Send test' }).click();
  const title = 'Test notification';
  await expect(page.getByText(title).first()).toBeVisible();
  await page.getByRole('button', { name: `Mark ${title} as read` }).first().click();
  await expect(page.getByRole('button', { name: `Mark ${title} as unread` }).first()).toBeVisible();
  await page.getByRole('button', { name: `Delete ${title}` }).first().click();
  await page.getByRole('dialog').getByRole('button', { name: 'Delete' }).click();
  await expect(page.getByRole('button', { name: `Delete ${title}` })).toHaveCount(0);
});

test('language: Bangla switch persists and English restores', async ({ page }) => {
  await page.goto('/dashboard');
  const toggle = page.locator('button:has(svg.lucide-languages)').first();
  await toggle.click();
  await expect(page.locator('html')).toHaveAttribute('lang', 'bn');
  await expect.poll(() => page.evaluate(() => localStorage.getItem('lifora_lang'))).toBe('bn');
  await expect.poll(() => page.evaluate(() => /[\u0980-\u09FF]/.test(document.body.innerText))).toBe(true);
  await page.reload();
  await expect(page.locator('html')).toHaveAttribute('lang', 'bn');
  await page.locator('button:has(svg.lucide-languages)').first().click();
  await expect(page.locator('html')).toHaveAttribute('lang', 'en');
});

test('prayer reminders: enable, change timing and disable', async ({ page }) => {
  await page.goto('/settings');
  await page.getByRole('tab', { name: 'Notifications' }).click();
  const fajr = page.getByRole('switch', { name: 'Enable Fajr reminder' });
  const timing = page.getByRole('combobox', { name: 'Fajr reminder timing' });
  if ((await fajr.getAttribute('aria-checked')) === 'true') {
    await fajr.click();
    await expect.poll(() => fajr.getAttribute('aria-checked')).toBe('false');
  }
  await fajr.click();
  await expect.poll(() => fajr.getAttribute('aria-checked')).toBe('true');
  await timing.selectOption('15');
  await expect(page.getByText('Prayer reminder settings saved').first()).toBeVisible();
  await page.reload();
  await page.getByRole('tab', { name: 'Notifications' }).click();
  await expect(page.getByRole('combobox', { name: 'Fajr reminder timing' })).toHaveValue('15');
  await page.getByRole('switch', { name: 'Enable Fajr reminder' }).click();
  await expect.poll(() => page.getByRole('switch', { name: 'Enable Fajr reminder' }).getAttribute('aria-checked')).toBe('false');
});

test('profile: edited bio is saved and survives a reload', async ({ page }) => {
  const bio = `E2E bio ${Date.now()}`;
  await page.goto('/settings');
  await page.locator('#set-bio').fill(bio);
  await page.getByRole('button', { name: 'Save profile' }).click();
  await expect(page.getByText('Profile saved').first()).toBeVisible();
  await page.reload();
  await expect(page.locator('#set-bio')).toHaveValue(bio);
});

test('AI settings show the provider library, model selection and failover controls', async ({ page }) => {
  await page.goto('/settings');
  await page.getByRole('tab', { name: 'AI & integrations' }).click();
  await expect(page.getByText('AI Provider Library')).toBeVisible();
  for (const name of ['Google Gemini', 'Groq', 'OpenRouter', 'NVIDIA NIM', 'Cloudflare Workers AI', 'Cohere']) {
    await expect(page.getByText(name, { exact: true }).first()).toBeVisible();
  }
  await expect(page.getByText('Model selection')).toBeVisible();
  await expect(page.getByText('Active AI configuration')).toBeVisible();
  await expect(page.getByText('Usage & limits')).toBeVisible();
  await expect(page.getByText('Automatic failover')).toBeVisible();
});

test('integrations settings show Gmail SMTP and Telegram forms', async ({ page }) => {
  await page.goto('/settings');
  await page.getByRole('tab', { name: 'Integrations', exact: true }).click();
  await expect(page.getByText('Gmail SMTP')).toBeVisible();
  await expect(page.getByLabel('SMTP host')).toHaveValue('smtp.gmail.com');
  await expect(page.getByLabel('SMTP port')).toHaveValue('587');
  await expect(page.getByText('Telegram').first()).toBeVisible();
  await expect(page.getByLabel('Chat ID')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Save configuration' })).toHaveCount(2);
});

test('official LIFORA logo is used in the app, manifest and favicon', async ({ page }) => {
  await page.goto('/dashboard');
  const logo = page.locator('img[src*="lifora-logo"]').first();
  await expect(logo).toBeVisible();
  const dimensions = await logo.evaluate((el) => ({ width: (el as HTMLImageElement).naturalWidth, height: (el as HTMLImageElement).naturalHeight }));
  expect(dimensions.width).toBeGreaterThan(0);
  expect(dimensions.height).toBeGreaterThan(0);
  const manifest = await page.evaluate(() => fetch('/manifest.webmanifest').then((r) => r.json()));
  expect(manifest.icons.map((icon: any) => icon.src)).toEqual(['/brand/icon-192.png', '/brand/icon-512.png']);
  const favicon = await page.evaluate(() => document.querySelector('link[rel="icon"]')?.getAttribute('href'));
  expect(favicon).toContain('/brand/');
  for (const asset of ['/brand/icon-192.png', '/brand/icon-512.png', '/brand/favicon-32.png', '/brand/apple-touch-icon.png', '/brand/lifora-logo.jpg']) {
    const response = await page.request.get(asset);
    expect(response.status(), asset).toBe(200);
  }
});

test('mobile: navigation drawer works and the page does not overflow', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/dashboard');
  await page.getByRole('button', { name: 'Open navigation' }).click();
  await expect(page.getByRole('navigation', { name: 'Main navigation' })).toBeVisible();
  await page.getByRole('link', { name: 'Task Management' }).click();
  await expect(page).toHaveURL(/\/tasks/);
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  expect(overflow).toBeLessThanOrEqual(1);
});
