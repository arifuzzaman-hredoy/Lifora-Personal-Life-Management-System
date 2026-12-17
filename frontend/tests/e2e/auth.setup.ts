import { test as setup, expect } from '@playwright/test';
import fs from 'node:fs';

const authFile = 'tests/e2e/.auth/state.json';

/**
 * Registers a brand new account for this run against the isolated test backend and stores its
 * session cookie. No existing account or production record is ever used or modified.
 */
setup('register an isolated account', async ({ request }) => {
  const email = `e2e-${Date.now()}-${Math.random().toString(36).slice(2, 8)}@lifora.test`;
  const password = 'Str0ngPass!2026';
  const res = await request.post('/api/v1/auth/register', {
    headers: { 'X-Requested-With': 'lifora-web' },
    data: { email, password, fullName: 'E2E Owner' },
  });
  expect(res.status(), await res.text()).toBe(201);
  fs.mkdirSync('tests/e2e/.auth', { recursive: true });
  await request.storageState({ path: authFile });
  fs.writeFileSync('tests/e2e/.auth/account.json', JSON.stringify({ email, password }));
});
