import { test, expect } from "@playwright/test";

test("one-click demo compares real pricing without mutating a community", async ({
  page,
}) => {
  const writes: string[] = [];
  page.on("request", (r) => {
    if (r.method() !== "GET") writes.push(r.url());
  });
  await page.goto("/");
  await expect(page.getByText("You pay ₹360")).toBeVisible();
  await page.screenshot({ path: "test-results/landing.png", fullPage: true });
  await page.getByRole("button", { name: "With Arjun" }).click();
  await expect(page.getByText("You pay ₹330 · ₹30 less")).toBeVisible();
  await page.locator("video").evaluate(async (v) => {
    v.muted = true;
    await v.play();
    v.pause();
  });
  await page.getByRole("link", { name: "Try demo" }).click();
  await expect(page.getByText("Best · −₹100")).toBeVisible();
  await page.screenshot({ path: "test-results/preview.png", fullPage: true });
  await page.getByRole("button", { name: "Simulate Arjun joining" }).click();
  await expect(page.getByText("Best · −₹145")).toBeVisible();
  await expect(page.getByText("Together you save ₹105")).toBeVisible();
  await page.getByRole("button", { name: "Simulate paying ₹495" }).click();
  await expect(page.getByText("Arjun sent ₹165", { exact: true })).toBeVisible();
  await page.getByRole("button", { name: "Confirm received" }).click();
  await expect(page.getByText("Fully settled")).toBeVisible();
  await page.getByRole("button", { name: "Try another order" }).click();
  await expect(page.getByText("Choose your dinner")).toBeVisible();
  await page.getByRole("link", { name: "Exit demo" }).click();
  await expect(page.getByRole("link", { name: "Try demo" })).toBeVisible();
  expect(writes).toEqual([]);
});
test("direct link and menu choices work on a phone", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await page.goto("/");
  await expect(page.getByText("You pay ₹360")).toBeVisible();
  await page.screenshot({
    path: "test-results/landing-phone.png",
    fullPage: true,
  });
  await page.goto("/#demo");
  await page.getByRole("button", { name: /Paneer dosa/ }).click();
  await expect(page.getByText("₹169 to go")).toBeVisible();
  await page.getByRole("button", { name: "Pizza Corner" }).click();
  await expect(page.getByText("Best · −₹135")).toBeVisible();
  await page.getByRole("button", { name: "Simulate Arjun joining" }).click();
  await expect(page.getByText("Best · −₹197.5", { exact: true })).toBeVisible();
  await page.screenshot({
    path: "test-results/preview-phone.png",
    fullPage: true,
  });
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth),
  ).toBeLessThanOrEqual(360);
  await page.getByRole("button", { name: "Reset demo" }).click();
  await expect(page.getByText("Best · −₹100")).toBeVisible();
});
