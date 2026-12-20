import { test, expect } from "@playwright/test";

test("email opt-in and hosted extraction require deliberate choices", async ({
  page,
}) => {
  let subscribed = false;
  await page.route("**/api/notifications/email", (route) => {
    if (route.request().method() === "PUT")
      subscribed = route.request().postDataJSON().subscribed;
    return route.fulfill({
      json: { available: true, linked: true, subscribed },
    });
  });
  await page.route("**/api/offers/options", (route) =>
    route.fulfill({ json: { hosted: true } }),
  );
  await page.route("**/api/offers/extract", (route) => {
    const consent = route.request().postDataJSON().useHostedAi;
    return route.fulfill({
      json: consent
        ? {
            offers: [
              {
                code: "Offer 1",
                percent: null,
                minimumPaise: 60000,
                capPaise: 8500,
              },
            ],
            unresolved: [],
            aiSuggestions: 1,
          }
        : { offers: [], unresolved: [1], aiSuggestions: 0 },
    });
  });
  const click = (name: string) =>
    page.getByRole("button", { name, exact: true }).last().click();
  await page.goto("/");
  await click("Get started");
  await page.getByLabel("Full name").fill("Demo");
  await page.getByLabel("Email").fill(crypto.randomUUID() + "@example.test");
  await page.locator("[name=password]").fill("local-demo-password");
  await click("Create account");
  await click("My account");
  const alerts = page.getByLabel(/Email me when/);
  await expect(alerts).not.toBeChecked();
  await alerts.click();
  await expect(alerts).toBeChecked();
  await expect(page.getByText("Email alerts enabled.")).toBeVisible();
  expect(subscribed).toBe(true);
  await alerts.click();
  await expect(alerts).not.toBeChecked();
  await expect(page.getByText(/Email alerts off/)).toBeVisible();
  await click("Close");
  await click("Create community");
  await page.getByLabel("Community name").fill("Demo");
  await click("Create community");
  await click("Start an order");
  await page.getByText("Paste offers").first().click();
  const offer = "Knock 85 off when my basket hits 600";
  await page.getByLabel("Paste offers").fill(offer);
  await click("Extract offers");
  await expect(page.getByText(/Check original lines/)).toBeVisible();
  await expect(page.getByLabel("Paste offers")).toHaveValue(offer);
  await page.getByLabel("Use AI for unfamiliar offers").check();
  await click("Extract offers");
  await expect(page.getByText(/suggested by AI/)).toBeVisible();
  await expect(page.locator("[name=cap0]")).toHaveValue("85");
});
