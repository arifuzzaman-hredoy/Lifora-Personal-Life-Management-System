import { defineConfig, devices } from '@playwright/test';

const CI = Boolean(process.env.CI);

/**
 * End-to-end suite for the LIFORA web client.
 *
 * It runs against an isolated backend: the Spring test profile with an in-memory H2 database
 * (registration enabled, no production data). Each run registers a fresh account, so the suite
 * never touches real users or production records.
 */
export default defineConfig({
  testDir: './tests/e2e',
  timeout: 90_000,
  expect: { timeout: 15_000 },
  fullyParallel: false,
  workers: 1,
  retries: CI ? 1 : 0,
  reporter: CI ? [['list'], ['html', { open: 'never' }]] : [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL || 'http://localhost:3100',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'setup', testMatch: /auth\.setup\.ts/ },
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'], storageState: 'tests/e2e/.auth/state.json' },
      dependencies: ['setup'],
    },
  ],
  webServer: process.env.E2E_BASE_URL
    ? undefined
    : [
        {
          command:
            'mvn -q test-compile exec:java "-Dexec.mainClass=com.lifora.api.LiforaApplication" "-Dexec.classpathScope=test" "-Dspring.profiles.active=test"',
          cwd: '../backend',
          url: 'http://localhost:8080/actuator/health',
          reuseExistingServer: !CI,
          timeout: 240_000,
        },
        {
          command: 'npm run dev -- -p 3100',
          url: 'http://localhost:3100/login',
          reuseExistingServer: !CI,
          timeout: 120_000,
        },
      ],
});
