import { test, expect, type Page } from "@playwright/test";

test("hosted sample and invitation work without external accounts", async ({
  page,
  browser,
  baseURL,
}) => {
  const guest = await browser.newPage({ baseURL });
  const click = (p: Page, name: string) =>
    p.getByRole("button", { name, exact: true }).last().click();
  async function signup(p: Page) {
    await p.getByLabel("Full name").fill("Demo");
    await p.getByLabel("Email").fill(crypto.randomUUID() + "@example.test");
    await p.locator("[name=password]").fill("local-demo-password");
    await click(p, "Create account");
  }
  await page.goto("/");
  await click(page, "Get started");
  await signup(page);
  await click(page, "Create community");
  await page.getByLabel("Community name").fill("Demo House");
  await click(page, "Create community");
  await click(page, "Invite");
  await click(page, "Generate code");
  const url = await page.getByLabel("Private invitation link").inputValue();
  await click(page, "Close");
  await click(page, "Start an order");
  await click(page, "Try a sample restaurant with two offers");
  await click(page, "Start group order");
  await click(page, "Masala dosa · ₹180 +");
  await click(page, "Paneer dosa · ₹220 +");
  await click(page, "Join order");
  await expect(page.locator(".card")).toContainText("DEMO100 · ₹100 off");
  await guest.goto(url);
  await click(guest, "New here? Create an account");
  await signup(guest);
  await expect(guest.getByLabel("Invite code")).toHaveValue(
    url.split("#join=")[1],
  );
  await click(guest, "Join community");
  await guest.getByText("View order").click();
  await click(guest, "Masala dosa · ₹180 +");
  await click(guest, "Join order");
  await expect(guest.locator(".card")).toContainText("DEMO25 · ₹145 off");
  await guest.close();
});
