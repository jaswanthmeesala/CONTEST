import { test, expect, type APIRequestContext } from "@playwright/test";
test("a closed estimate separates the coupon from individual savings", async ({
  page,
  browser, baseURL,
}) => {
  await page.setViewportSize({ width: 390, height: 900 });
  const other = await browser.newContext({ baseURL });
  async function send(
    client: APIRequestContext,
    path: string,
    data: unknown,
    method = "POST",
  ) {
    const csrf = await (await client.get("/api/auth/csrf")).json();
    const response = await client.fetch("/api/" + path, {
      method,
      headers: { [csrf.headerName]: csrf.token },
      ...(path === "auth/login"
        ? { form: data as Record<string, string> }
        : { data }),
    });
    expect(response.ok(), path).toBeTruthy();
    return response;
  }
  const a = page.request,
    b = other.request;
  for (const client of [a, b]) {
    const email = crypto.randomUUID() + "@example.com",
      password = "local-test-example";
    await send(client, "auth/register", {
      email,
      password,
      displayName: client === a ? "Owner" : "Neighbour",
    });
    await send(client, "auth/login", { email, password });
  }
  const group =
    "communities/" +
    (await (await send(a, "communities", { name: "Green Valley" })).json()).id;
  await send(
    b,
    "communities/join",
    await (await send(a, group + "/invites", {})).json(),
  );
  const pool = await (
    await send(a, group + "/pools", {
      restaurant: "LE AREBIA",
      feePaise: 20000,
      deadline: new Date(Date.now() + 16000).toISOString(),
      offers: [
        { code: "SAVE20", percent: 20, minimumPaise: 50000, capPaise: 20000 },
        {
          code: "FLAT100",
          percent: null,
          minimumPaise: 34900,
          capPaise: 10000,
        },
      ],
    })
  ).json();
  await send(
    a,
    "pools/" + pool.id + "/cart",
    {
      soloTotalPaise: 35000,
      items: [{ name: "Biryani", quantity: 2, unitPaise: 15000 }],
    },
    "PUT",
  );
  await send(
    b,
    "pools/" + pool.id + "/cart",
    {
      soloTotalPaise: 30000,
      items: [{ name: "Other", quantity: 1, unitPaise: 25000 }],
    },
    "PUT",
  );
  await page.goto("/");
  await page.getByRole("button", { name: "History" }).click();
  await page.getByText("LE AREBIA").click({ timeout: 45000 });
  await expect(page.getByText("How we split the bill")).toBeVisible();
  await expect(page.getByText(/You save ₹10/)).toBeVisible();
  await expect(page.locator(".split tbody tr").last()).toContainText("₹300");
  await expect(page.locator(".split tbody tr").first()).toContainText("₹340");
  await page
    .getByRole("dialog")
    .screenshot({ path: "test-results/receipt.png", animations: "disabled" });
  await page.getByLabel("Total paid").fill("650");
  await page.getByLabel("Coupon off").fill("110");
  await page.getByLabel("I paid for the group").check();
  page.once("dialog", (d) => d.accept());
  await page.getByRole("button", { name: "Record payment" }).click();
  await expect(page.getByText("₹305 to collect")).toBeVisible();
  const guest = await other.newPage();
  await guest.goto("/");
  await guest.getByRole("button", { name: "History" }).click();
  await guest.getByText("LE AREBIA").click();
  await guest.getByRole("button", { name: "I sent my share" }).click();
  await expect(guest.getByText("Sent · awaiting receipt")).toBeVisible();
  await page.bringToFront();
  await expect(page.getByText("Sent · awaiting receipt")).toBeVisible();
  await page.getByRole("dialog").evaluate((el) => (el.scrollTop = 0));
  await page
    .getByRole("dialog")
    .screenshot({ path: "test-results/settlement.png" });
  await page.getByRole("button", { name: "Confirm received" }).click();
  await expect(page.getByText("Fully settled")).toBeVisible();
  await other.close();
});
