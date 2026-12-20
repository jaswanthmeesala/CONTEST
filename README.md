# CartPool

Share an order with neighbours, compare restaurant offers and split the bill down to the paisa.

[Deploy CartPool on Render](https://render.com/deploy?repo=https://github.com/jaswanthmeesala/CONTEST) · [Deployment guide and Swiggy application](docs/deployment.md)

[Try the interactive demo](https://cartpool.onrender.com/#demo) without an account. Keep the two selected dishes and simulate Arjun joining. The winning coupon changes from ₹100 to ₹145. Confirm the simulated repayment or reset to explore a different menu. The demo uses sample prices and the Java pricing service. It creates no orders or payments.

To try the full workflow with two accounts, create a community. Choose **Start an order → Try a sample restaurant with two offers**. Add a masala dosa and a paneer dosa. Use **Invite → Generate code → Copy invite link** to invite a second account in a private browser. Add another masala dosa from the second account.


The public API estimates shared order costs. Signed-in members can create private communities, issue owner-only invitations, open pools and manage their own carts. At the deadline the backend freezes each quote and records each member's share. See the [session and pool API guide](docs/session-api.md) and [end-to-end HTTP tests](backend/src/test/java/com/cartpool/CommunityFlowTest.java).

## Start the web app

For the current preview, press F5 in VS Code or run this from the repository root in PowerShell.

```powershell
mvn -f backend/pom.xml spring-boot:test-run '-Dspring-boot.run.arguments=--server.address=127.0.0.1 --server.port=8083 --server.servlet.session.cookie.name=CARTPOOL_INBOX --cartpool.swiggy.callback=http://localhost:5176/api/swiggy/callback'
```

Run `npm ci` and `npm run dev` from `frontend` in a second terminal. Open [CartPool](http://localhost:5176/). This URL matches the development OAuth callback. Use a private window to try an invitation. Both profiles should use the same URL. Use synthetic data for testing.

### Google sign-in and community members

Follow [Google’s web client setup](https://developers.google.com/identity/gsi/web/guides/get-google-api-clientid). Add `http://localhost` and `http://localhost:5176` to Authorized JavaScript origins. Add test users if required by your Google project. Create `backend/.cartpool/google.properties` and set `cartpool.google.client-id=YOUR_WEB_CLIENT_ID.apps.googleusercontent.com` using the complete web client ID. Alternatively set CARTPOOL_GOOGLE_CLIENT_ID. Restart the backend from the backend directory. The Google button appears in both authentication forms when configured. No OAuth secret or Gmail app password goes in this file.

A new Google sign-in creates a profile. Existing password users sign in first, then link Google under My account using the same email. Spring checks the signature against Google’s public keys. The server also checks the issuer, intended client, expiry, verified email and session nonce. A nonce is a random value tied to a sign-in attempt. It prevents a token issued for another session from being reused here. The stable Google subject identifies the account after linking. See [token verification](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token).

Members shows names, owner status and a flag for your own row. The database query checks membership in the same statement and returns no contact details. A skipped solo comparison is stored as null, so a missing price never appears as zero savings. Extra charges are optional and shared equally. The estimate starts with food only when charges are unknown.

### Optional hosted services

The [Render configuration guide](docs/deployment.md#activate-optional-hosted-services) covers HTTPS email via Brevo and opt-in offer extraction via Groq using GPT-OSS 20B. Each can be enabled independently. Local development retains Gmail SMTP and Ollama.

### Community alerts

The bell shows the last 40 notifications across your communities. The demo runs in preview mode. See [email setup and delivery guarantees](docs/email.md) to configure an SMTP sender and public link origin.

### Offer comparison and checkout

Pool creation accepts up to 20 offers. Each has a label, minimum item subtotal in paise, and either a percentage and cap or a flat amount in capPaise with percent null. A minimum is inclusive. Ties go to the first offer. No stacking. Eligible items are assumed to include every item. The estimate excludes any restrictions the group has not checked, such as payment method or first-order eligibility. The server calculates the selection from the current basket and again under the closing lock.

Paste one offer per line. Common spend-first, flat and percentage offers are parsed locally without AI. On local development only unresolved lines are sent to Ollama qwen3:1.7b, up to eight per request. Review its suggestions before saving. Only checkout participants can request /api/pools/{id}/split. It contains anonymous amounts and a flag for the caller. Item names and solo checkout values remain private.

Connect Swiggy in Start an order before entering the form. After OAuth, reopen the form and choose a saved address to search restaurants. Selecting a restaurant calls [fetch_food_coupons](https://mcp.swiggy.com/builders/docs/reference/food/fetch_food_coupons/) with the selected address and restaurant. A recognized rule contributes to the estimate unless unchecked. Ambiguous or restricted cards can be reviewed separately. Thresholds describe the shared basket, which may differ from the current Swiggy cart. Only checkout can confirm the discount. Each user connects their own account to browse menu items for a linked pool. Check prices and customizations in Swiggy. After closing, the organizer can review their existing Swiggy cart and offers via get_food_cart and fetch_food_coupons. This requires the same restaurant and address. Compare line items in Swiggy. CartPool never changes that cart, applies coupons or places an order. Configure CARTPOOL_SWIGGY_CALLBACK and obtain Swiggy approval before production use. See the [developer quickstart](https://mcp.swiggy.com/builders/docs/start/developer/).

### From quote to reimbursement

Editing a cart calls POST /api/pools/{id}/preview with draft item and solo totals. A repeatable-read transaction uses the existing pricing engine to replace the caller's previous basket in memory. No cart is saved until submission.

When the pool closes, the order organizer can open History and record an external payment. Only use this when the receipt item subtotal matches the pool. The amount paid plus the actual discount minus the food subtotal gives the final common fees. The same rounding rules apply as for the original quote. A row lock serializes concurrent submissions. Repeating identical amounts is safe. Changing a recorded bill is blocked. The original estimate stays visible for comparison.

The organizer sees names, amounts and statuses. Members see their own reimbursement. Reporting a transfer does not reduce the outstanding amount until the organizer confirms receipt. The organizer can undo a mistaken confirmation. The demo tracks full amounts only and does not transfer or independently verify money.

Run `npm run build` to type-check and build the web client. With Chrome and Maven installed, `npm test` in frontend runs Playwright on isolated ports 15176 and 18083 using temporary PostgreSQL with email disabled. A production server must route /api to the backend and serve the frontend on the same origin.

## Run the backend in VS Code

Open the repository root with JDK 21, Maven and the Java Extension Pack installed. Wait for Java project import, then select **CartPool backend** and press F5. Alternatively use the command at the top of this file. Run tests with `mvn -f backend/pom.xml test`.

### Local data and restarts

Both VS Code launch options and the Maven preview use the same PostgreSQL files in `backend/.cartpool/postgres`. Start only one backend at a time. The first run creates an empty database. Later launches reuse it, including accounts, linked Google identities, communities, order history, carts and reimbursement records. Sign in again after restarting. Swiggy connections also live in the session, so reconnect when needed. If an order deadline passed while offline, the scheduled worker closes it after startup.

The local PostgreSQL instance uses trusted loopback connections. Use it on a private development computer with demo data only. Git ignores the data directory. To back up locally, stop CartPool, wait for PostgreSQL to exit and copy the entire `postgres` directory to private storage. Keep the original until you verify the copy. Avoid copying a running database or mixing files from different clusters. Earlier temporary previews and their backups are separate.

For deployment, set SPRING_DATASOURCE_URL (a PostgreSQL JDBC URL), SPRING_DATASOURCE_USERNAME and SPRING_DATASOURCE_PASSWORD for a dedicated CartPool database and use `mvn -f backend/pom.xml spring-boot:run`. Flyway applies migrations on startup. Keep credentials out of Git.

See the [database design and concurrency review](docs/database-design.md).

With the server running, paste this into a PowerShell terminal.

```powershell
$body = @'
{
  "members": [
    {"itemsPaise":28000, "soloTotalPaise":33000},
    {"itemsPaise":32000, "soloTotalPaise":37000},
    {"itemsPaise":25000, "soloTotalPaise":30000},
    {"itemsPaise":20000, "soloTotalPaise":25000}
  ],
  "feePaise":6000,
  "coupon":{"minimumPaise":99900, "percent":30, "capPaise":25000}
}
'@
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/quotes -ContentType application/json -Body $body | ConvertTo-Json -Depth 5
```

Expect ₹1,050 in items, ₹250 off, ₹60 in shared fees and ₹860 due. The individual checkout totals include their own fees and discounts. Together they add up to ₹1,250, so the pool saves ₹390. Remove the coupon field to compare a checkout without an offer.

## Backend review

1. [Application entry point](backend/src/main/java/com/cartpool/CartPoolApplication.java) starts Spring Boot. Component scanning finds the controller and service in the pricing subpackage.
2. [Controller](backend/src/main/java/com/cartpool/pricing/QuoteController.java) receives the JSON body via POST. The quote is temporary. POST lets us send nested inputs in a request body. Repeating this operation creates no orders.
3. [Input records](backend/src/main/java/com/cartpool/pricing/QuoteRequest.java) specify the shape and bounds. Boxed Long distinguishes missing amounts from explicit zero. Nested validation prevents an empty pool or a zero subtotal reaching the division step.
4. [Service](backend/src/main/java/com/cartpool/pricing/PricingService.java) has no mutable fields. Spring can share one instance across concurrent requests because each calculation uses local variables. Constructor injection lets the controller receive that service. Unit tests can construct it directly without starting Spring.
5. [Response](backend/src/main/java/com/cartpool/pricing/Quote.java) lists shares in input order. Negative savings mean someone would pay more.

### Why the last paisa matters

For ₹1 and ₹2 of eligible items sharing a one-paisa discount, the exact shares are one third and two thirds of a paisa. Rounding down both loses the entire discount. Instead, calculate whole paise first and give the leftover paisa to the larger fraction. This is the largest remainder method. Equal fractions use input order. Keep that order stable when loading participants from a database.

The coupon applies to all items before fees. The percentage discount rounds down to whole paise and is capped. Common fees split equally, with any extra paise assigned in input order. Every quote should satisfy `sum(due) = subtotal - discount + fees`. Group savings alone cannot tell us whether every member benefits.

[Pricing tests](backend/src/test/java/com/cartpool/pricing/PricingTest.java) check arithmetic in isolation. [HTTP tests](backend/src/test/java/com/cartpool/pricing/QuoteApiTest.java) start the application on a random port to check routing, JSON conversion and validation together.
