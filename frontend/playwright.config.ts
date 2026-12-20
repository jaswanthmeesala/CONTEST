import { defineConfig } from "@playwright/test";
export default defineConfig({
  workers: 1,
  webServer: [
    {
      command:
        'mvn -f ../backend/pom.xml spring-boot:test-run "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --server.port=18083 --cartpool.web-url=http://localhost:15176 --cartpool.local.data-directory= --cartpool.mail.enabled=false --cartpool.google.client-id="',
      url: "http://127.0.0.1:18083/api/auth/csrf",
      timeout: 240000,
    },
    { command: "npm run dev -- --mode e2e", url: "http://localhost:15176" },
  ],
  testDir: "tests",
  timeout: 150000,
  expect: { timeout: 15000 },
  use: { baseURL: "http://localhost:15176", channel: "chrome", headless: true },
});
