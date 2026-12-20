import { test, expect, type Page } from "@playwright/test";

test("coupon paste, private notification and exact pool after sign-in", async ({
  page,
  browser,
}) => {
  test.setTimeout(240000);
  const member = await browser.newPage({
    viewport: { width: 390, height: 844 },
  });
  const click = (p: Page, name: string) =>
    p.getByRole("button", { name, exact: true }).click();
  const password = "local-test-example";
  async function signup(p: Page) {
    const email = crypto.randomUUID() + "@example.com";
    await p.goto("/");
    await click(p, "Get started");
    await p.getByLabel("Full name").fill("Sam");
    await p.getByLabel("Email").fill(email);
    await p.locator("[name=password]").fill(password);
    await click(p, "Create account");
    await expect(p.getByText("Welcome, Sam!")).toBeVisible({ timeout: 45000 });
    return email;
  }
  async function group(p: Page, name: string) {
    await click(p, "Create community");
    await p.getByLabel("Community name").fill(name);
    await p
      .getByRole("dialog")
      .getByRole("button", { name: "Create community" })
      .click();
    await expect(p.getByRole("heading", { name })).toBeVisible();
  }
  await signup(page);
  await group(page, "Zephyr Homes");
  await click(page, "Invite");
  await click(page, "Generate code");
  const code = await page.getByLabel("Invite code").inputValue();
  await click(page, "Close");
  const email = await signup(member);
  await group(member, "Another community");
  await member.getByRole("button", { name: "Another community" }).click();
  await click(member, "Join with code");
  await member.getByLabel("Invite code").fill(code);
  await click(member, "Join community");
  await expect(
    member.getByRole("heading", { name: "Zephyr Homes" }),
  ).toBeVisible();
  await click(page, "Start an order");
  await page.getByLabel("Restaurant").fill("Dosa Corner");
  await page.getByText("Paste offers", { exact: false }).first().click();
  const paste = page.getByLabel("Paste offers");
  await paste.fill("shop for 500 and get 100 off");
  await click(page, "Extract offers");
  await expect(page.locator("[name=min0]")).toHaveValue("500");
  await expect(page.locator("[name=cap0]")).toHaveValue("100");
  await paste.fill("150 off on orders above 649\nshop for 700, get 200 off");
  await click(page, "Extract offers");
  await expect(page.locator("[name=min1]")).toHaveValue("649");
  await expect(page.locator("[name=cap1]")).toHaveValue("150");
  await expect(page.locator("[name=min2]")).toHaveValue("700");
  await expect(page.locator("[name=cap2]")).toHaveValue("200");
  await click(page, "Start group order");
  await expect(
    page.getByRole("heading", { name: "Dosa Corner" }).last(),
  ).toBeVisible();
  await click(member, "Notifications");
  const join = member.getByRole("link", { name: "Join now" });
  const link = await join.getAttribute("href");
  await member
    .getByRole("dialog")
    .screenshot({ path: "test-results/inbox.png" });
  await join.click();
  const pool = member
    .getByRole("dialog")
    .getByRole("heading", { name: "Dosa Corner" });
  await expect(pool).toBeVisible();
  await click(member, "Close");
  await click(member, "My account");
  await click(member, "Log out");
  await expect(member.getByRole("link", { name: "Try demo" })).toBeVisible();
  await member.goto(link!);
  const dialog = member.getByRole("dialog");
  await dialog.getByLabel("Email").fill(email);
  await dialog.locator("[name=password]").fill(password);
  await dialog.getByRole("button", { name: "Log in" }).click();
  await expect(pool).toBeVisible({ timeout: 40000 });
  await expect(
    member.getByRole("heading", { name: "Zephyr Homes" }),
  ).toBeVisible();
  await expect(
    member.getByRole("button", { name: "Join order" }),
  ).toBeVisible();
  await member.close();
});
