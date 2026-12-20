import { test, expect, type Page } from "@playwright/test";
test("private shared order on desktop and mobile", async ({
  page,
  browser,
}) => {
  const phone = await browser.newPage({
    viewport: { width: 390, height: 844 },
  });
  const click = (p: Page, name: string) =>
    p.getByRole("button", { name, exact: true }).click();
  async function signup(p: Page, name: string) {
    await p.goto("/");
    await expect(
      p.getByRole("heading", { name: /Order together/ }),
    ).toBeVisible({ timeout: 15000 });
    await p.screenshot({
      path: "test-results/" + name + ".png",
      fullPage: true,
      animations: "disabled",
    });
    await click(p, "Get started");
    await p.getByLabel("Full name").fill(name);
    await p.getByLabel("Email").fill(crypto.randomUUID() + "@example.com");
    await p.locator("[name=password]").fill("local-test-example");
    await click(p, "Create account");
    await expect(p.getByText("Welcome, " + name + "!")).toBeVisible({
      timeout: 45000,
    });
  }
  await signup(page, "Owner");
  await click(page, "Create community");
  await page.getByLabel("Community name").fill("Green Valley");
  await page
    .getByRole("dialog")
    .getByRole("button", { name: "Create community" })
    .click();
  await click(page, "Invite");
  await click(page, "Generate code");
  const code = await page.getByLabel("Invite code").inputValue();
  await click(page, "Close");
  await click(page, "Start an order");
  await page.getByLabel("Restaurant").fill("Dosa House");
  await page
    .getByText("Add delivery or platform charges", { exact: false })
    .click();
  await page.getByLabel("Extra charges for everyone").fill("40");
  await click(page, "Add offer");
  await page.locator("[name=percent0]").fill("20");
  await page.locator("[name=min0]").fill("400");
  await page.locator("[name=cap0]").fill("100");
  await click(page, "Add another offer");
  await page.locator("select").last().selectOption("flat");
  await page.locator("[name=min1]").fill("349");
  await page.locator("[name=cap1]").fill("50");
  await page
    .getByRole("dialog")
    .screenshot({ path: "test-results/offers.png" });
  await click(page, "Start group order");
  async function add(p: Page, name: string) {
    await p.getByPlaceholder("Dosa", { exact: true }).fill(name);
    await p.getByLabel("Price (₹)").fill("200");
    await p.getByText("Compare with ordering alone", { exact: false }).click();
    await p.getByLabel("Your checkout total").fill("250");
    await expect(p.getByText(/You could save/)).toBeVisible();
    await click(p, "Join order");
    await expect(p.getByText("View my cart")).toBeVisible();
  }
  await add(page, "Private meal");
  await signup(phone, "Guest");
  await click(phone, "Join with code");
  await phone.getByLabel("Invite code").fill(code);
  await click(phone, "Join community");
  await click(phone, "Members (2)");
  await expect(phone.locator(".members li")).toHaveCount(2);
  await expect(phone.locator(".members")).toContainText("Guest (you)");
  await click(phone, "Open orders");
  await expect(phone.locator(".card progress")).toHaveCount(2);
  await phone.getByText("View order").click();
  await expect(phone.getByText("Private meal")).toHaveCount(0);
  await add(phone, "Dinner");
  await expect(page.getByText("Minimum reached").first()).toBeVisible({
    timeout: 13000,
  });
  await expect(phone.getByText("Minimum reached").first()).toBeVisible();
  await expect(phone.getByText(/Offer 1.*80 off/)).toBeVisible();
  await phone.screenshot({
    path: "test-results/dashboard.png",
    fullPage: true,
  });
  expect(
    await phone.evaluate(() => document.documentElement.scrollWidth),
  ).toBeLessThanOrEqual(390);
  await phone.getByText("View my cart").click();
  await expect(phone.locator('input[value="Dinner"]')).toBeVisible();
  await click(phone, "Close");
  await click(phone, "My account");
  await click(phone, "Log out");
  await expect(phone.getByRole("link", { name: "Try demo" })).toBeVisible();
  await phone.close();
});
