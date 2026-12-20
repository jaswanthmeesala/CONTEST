import { test, expect } from "@playwright/test";

test("restaurant selection imports offers and menu items without typing prices", async ({
  page,
}) => {
  const mocks: Record<string, unknown> = {
    status: { connected: true },
    addresses: [{ id: "home", label: "Home" }],
    restaurants: [{ id: "r1", name: "Kitchen", offer: "Save up to ₹100" }],
    coupons: [
      {
        label: "SAVE",
        terms: "Flat ₹100 off above ₹349",
        rule: {
          code: "SAVE",
          percent: null,
          minimumPaise: 34900,
          capPaise: 10000,
        },
      },
      { label: "CARD", terms: "Credit card only", rule: null },
    ],
    menu: {
      categories: [{ items: [{ name: "Idli", price: 180 }] }],
      hasMore: false,
    },
  };
  await page.route("**/api/swiggy/*", (route) =>
    route.fulfill({ json: mocks[route.request().url().split("/").pop()!] }),
  );
  const offers = mocks.coupons;
  mocks.coupons = [];
  await page.goto("/");
  const click = (name: string) =>
    page.getByRole("button", { name, exact: true }).last().click();
  await click("Get started");
  await page.getByLabel("Full name").fill("Mira");
  await page.getByLabel("Email").fill(crypto.randomUUID() + "@example.com");
  await page.locator("[name=password]").fill("example-password");
  await click("Create account");
  await click("Create community");
  await page.getByLabel("Community name").fill("Block A");
  await click("Create community");
  await click("Start an order");
  await page.getByLabel("Search restaurants").fill("Kitchen");
  await click("Search restaurants");
  await page.getByRole("button", { name: /Kitchen/ }).click();
  await expect(page.getByText(/Restaurant listing/)).toBeVisible();
  await expect(page.getByText(/Swiggy returned no/)).toBeVisible();
  mocks.coupons = offers;
  await click("Refresh offers");
  await expect(page.getByRole("checkbox")).toBeChecked();
  await expect(page.getByText("Excluded from estimate")).toBeVisible();
  await click("Start group order");
  await click("Get menu");
  const idli = page.getByRole("button", { name: /Idli/ });
  await idli.click();
  await idli.click();
  await expect(page.getByText(/Estimated share.*260/)).toBeVisible();
  await click("Join order");
  await expect(page.locator(".card progress")).toHaveCount(1);
  await expect(page.locator(".card")).toContainText("SAVE · ₹100 off");
});
