# CartPool contest deployment

## Free path

Use [Deploy to Render](https://render.com/deploy?repo=https://github.com/jaswanthmeesala/CONTEST). Sign in, review the Blueprint and confirm both the Docker web service and PostgreSQL instance say **Free** in Singapore. Stop if a charge is shown. A workspace with an existing free database may be ineligible. Keep that database intact. The Blueprint disables automatic deployment. Use Manual Deploy for subsequent releases.

React is compiled by Vite. Maven bundles the generated files into Spring Boot. One HTTPS origin serves both the UI and the API, so requests use the same session cookie. The production profile reads Render’s hostname for order links, uses secure cookies, and connects to the private database. Flyway creates the schema. This starts with an empty database. Keep it to synthetic demo data until signup verification, abuse controls, backups and privacy review are complete.

Open the service URL and check `/api/health` for `{"status":"ok"}`. This verifies the database too. Try the two-account flow in the README. Confirm invite links use the public hostname. Open History after the deadline and check individual estimates. An invite link is single-use, expires after 24 hours and requires a confirmation click. Treat it like a private code.

[Render free limits](https://render.com/docs/free) include idle sleep after 15 minutes and database expiration after 30 days. Wake the app before presenting. A sleeping worker handles overdue orders after waking. Log in again after a restart. Free web services block common SMTP ports, so use the bell and invitation links. Keep Gmail credentials off this host. No high-availability or ongoing free database commitment is implied.

## Google and offer extraction

Password login works without Google. To enable Google, add the exact public HTTPS origin without a path to the [Google web client](https://developers.google.com/identity/gsi/web/guides/get-google-api-clientid). Set CARTPOOL_GOOGLE_CLIENT_ID in the web service environment and redeploy. The popup flow uses only the web client ID.

Common coupon phrases work on both builds. Try “Shop for 500 and get 100 off”. The Java parser extracts numbers and the pricing service uses integer paise. Only the local development build tries Ollama for unresolved pasted text. Install [Ollama](https://ollama.com/), run `ollama pull qwen3:1.7b` and keep the local Ollama service running. The backend checks numeric suggestions against the input. Review every suggestion before saving. The free web service cannot reach a developer laptop via localhost. Keep AI disabled there. Show the optional AI path in a local recording. Never expose an unauthenticated Ollama port publicly.

## Swiggy production application

[Apply through Builders Club](https://mcp.swiggy.com/builders/access/) after the public hostname is known. Follow the [production checklist](https://mcp.swiggy.com/builders/docs/build/ship-to-production/). Use the exact callback `https://YOUR-HOST/api/swiggy/callback` with the actual Render hostname. Include the deployed URL, repository, real contact details, expected usage and a short recording of the local OAuth flow, restaurant search, menu, coupons and checkout review. Hide addresses, phone numbers, tokens and any personal data.

Select **Apply as Developer**. Provide your security contact, architecture and hosting details. In Render, open **Connect → Outbound** and copy the [regional outbound IP ranges](https://render.com/docs/outbound-ip-addresses). Disclose that these are shared and ask whether Swiggy accepts them. If dedicated addresses are required, keep the integration disabled on the free deployment. Review the terms personally before accepting.

For the data-handling declaration, explain that saved addresses are used to search within a session, the Swiggy token stays in server memory, and the group database stores selected restaurant identifiers, menu items, prices and selected offer rules. Other members can see the restaurant, shared offer rules and totals. Describe actual retention, deletion and access controls. Confirm the permitted retention period with Swiggy and implement any required changes before enabling this integration.

Suggested use-case description

> CartPool helps residents of private communities coordinate a single food order. Each person signs in independently. We request read-only food tools to select a saved address, search restaurants, browse a menu, check coupons and review an existing cart. CartPool compares offers and estimates individual shares. The organizer completes checkout outside CartPool. We do not submit orders, collect funds or modify Swiggy carts.

Requested tools are `get_addresses`, `search_restaurants`, `get_restaurant_menu`, `fetch_food_coupons` and `get_food_cart`. The local integration uses OAuth with PKCE and keeps credentials in the server session. Confirm Swiggy permits the proposed group sharing of prices and offers before enabling. After allowlisting, confirm the OAuth client type and scopes with Swiggy. For the supported public PKCE flow set CARTPOOL_SWIGGY_ENABLED=true and CARTPOOL_SWIGGY_CALLBACK to the approved URL. If assigned a public client ID, set CARTPOOL_SWIGGY_CLIENT_ID. A different grant or secret-based client requires an implementation change. Test before inviting real users.

[Coupon cards](https://mcp.swiggy.com/builders/docs/reference/food/fetch_food_coupons/) depend on cart state and COD eligibility. When the list is empty, verify the restaurant and address in Swiggy, add an item there if desired, then refresh offers. The app never changes the external cart. A listing banner is informational. Unavailable coupons start unchecked. Verify all actual discounts at checkout.
