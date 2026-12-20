# CartPool contest deployment

## Free path

Use [Deploy to Render](https://render.com/deploy?repo=https://github.com/jaswanthmeesala/CONTEST). Sign in, review the Blueprint and confirm both the Docker web service and PostgreSQL instance say **Free** in Singapore. Stop if a charge is shown. A workspace with an existing free database may be ineligible. Keep that database intact. The Blueprint disables automatic deployment. Use Manual Deploy for subsequent releases.

React is compiled by Vite. Maven bundles the generated files into Spring Boot. One HTTPS origin serves both the UI and the API, so requests use the same session cookie. The production profile reads Render’s hostname for order links, uses secure cookies, and connects to the private database. Flyway creates the schema. This starts with an empty database. Keep it to synthetic demo data until signup verification, abuse controls, backups and privacy review are complete.

Open the service URL and check `/api/health` for `{"status":"ok"}`. This verifies the database too. Try the two-account flow in the README. Confirm invite links use the public hostname. Open History after the deadline and check individual estimates. An invite link is single-use, expires after 24 hours and requires a confirmation click. Treat it like a private code.

[Render free limits](https://render.com/docs/free) include idle sleep after 15 minutes and database expiration after 30 days. Wake the app before presenting. A sleeping worker handles overdue orders after waking. Log in again after a restart. Free web services block common SMTP ports. Use Brevo over HTTPS or keep the bell and invitation links. Keep Gmail credentials off this host. No high-availability or ongoing free database commitment is implied.

## Activate optional hosted services

The app works without API keys. On Render select the **cartpool** web service, then **Environment**. Keep the existing Google client and database settings. Add only the variables for the features you want. Save and deploy the latest GitHub commit. The Blueprint has automatic deployments disabled. If the deployment still shows an earlier commit, select **Manual Deploy → Deploy latest commit**. Confirm the public health check after deployment.

| Environment variable | Value |
| --- | --- |
| GROQ_API_KEY | A private [Groq Free plan key](https://console.groq.com/keys) |
| BREVO_API_KEY | A private [Brevo API key](https://help.brevo.com/hc/en-us/articles/209467485-Create-and-manage-your-API-keys) |
| CARTPOOL_MAIL_FROM | The email address of the verified Brevo sender |
| CARTPOOL_MAIL_ENABLED | true after configuring both email variables |

Use only free accounts with billing disabled. Never add secrets to GitHub, Vite variables, screenshots or chat. For rollback, remove GROQ_API_KEY or set CARTPOOL_MAIL_ENABLED to false and redeploy. Leave CARTPOOL_AI_ENABLED off in production. It controls local Ollama only.

### Email verification

[Create and verify a sender](https://help.brevo.com/hc/en-us/articles/208836149-Create-a-new-sender-From-name-and-From-email) named CartPool. Confirm transactional sending is active. A free Gmail address can appear with a [Brevo-managed domain](https://help.brevo.com/hc/en-us/articles/16045394674066-Troubleshooting-Domain-authentication). Use the API key, not the Gmail app password or a Brevo SMTP key.

Sign in through Google or link the same Google account under **My account**. Enable **Email me when my communities start an order**. Create a fresh test community containing only yourself and start an order. Verify the inbox and email link. A pre-existing order does not generate new mail. The toggle is account-wide. The bell still works when email is off. If the provider rejects a message, inspect Brevo transactional logs. Check sender verification, account activation, keys and any IP restrictions. See [outbound IP ranges](https://render.com/docs/outbound-ip-addresses).

### AI verification

Under **Start an order → Paste offers**, enable **Use AI for unfamiliar offers**. Try “Knock ₹85 off when my basket hits ₹600”. Check that the proposed minimum is ₹600 and the discount ₹85. A recognized phrase such as “Shop for ₹500 and get ₹100 off” uses zero model calls. The checkbox is hidden when the production key is absent.

Only unrecognized lines are sent to [Groq Chat Completions](https://console.groq.com/docs/api-reference), with up to eight in a single request. Use public offer wording only. GPT-OSS 20B returns structured suggestions. CartPool validates the number of results, ranges and presence of each amount in the source. This cannot guarantee that a minimum and a cap are interpreted correctly. Review the fields before starting an order. Provider outages and quota errors preserve parsed offers and leave unresolved lines editable.

### Limits

PostgreSQL counts attempts by account and across the deployment per UTC day. The app allows ten hosted AI requests and ten email attempts per account, with totals of 80 AI requests and 250 email attempts. These are app limits. Provider quotas, token budgets and reset times can differ. See [Groq limits](https://console.groq.com/docs/rate-limits) and [Brevo limits](https://help.brevo.com/hc/en-us/articles/208580669-FAQs-What-are-the-limits-of-the-Free-plan).

## Google and offer extraction

Password login works without Google. To enable Google, add the exact public HTTPS origin without a path to the [Google web client](https://developers.google.com/identity/gsi/web/guides/get-google-api-clientid). Set CARTPOOL_GOOGLE_CLIENT_ID in the web service environment and redeploy. The popup flow uses only the web client ID.

Common coupon phrases work on both builds. Try “Shop for 500 and get 100 off”. The Java parser extracts numbers and the pricing service uses integer paise. Only the local development build tries Ollama for unresolved pasted text. Install [Ollama](https://ollama.com/), run `ollama pull qwen3:1.7b` and keep the local Ollama service running. The backend checks numeric suggestions against the input. Review every suggestion before saving. The free web service cannot reach a developer laptop via localhost. The hosted Groq option above runs independently. Never expose an unauthenticated Ollama port publicly.

## Swiggy production application

[Apply through Builders Club](https://mcp.swiggy.com/builders/access/) after the public hostname is known. Follow the [production checklist](https://mcp.swiggy.com/builders/docs/build/ship-to-production/). Use the exact callback `https://YOUR-HOST/api/swiggy/callback` with the actual Render hostname. Include the deployed URL, repository, real contact details, expected usage and a short recording of the local OAuth flow, restaurant search, menu, coupons and checkout review. Hide addresses, phone numbers, tokens and any personal data.

Select **Apply as Developer**. Provide your security contact, architecture and hosting details. In Render, open **Connect → Outbound** and copy the [regional outbound IP ranges](https://render.com/docs/outbound-ip-addresses). Disclose that these are shared and ask whether Swiggy accepts them. If dedicated addresses are required, keep the integration disabled on the free deployment. Review the terms personally before accepting.

For the data-handling declaration, explain that saved addresses are used to search within a session, the Swiggy token stays in server memory, and the group database stores selected restaurant identifiers, menu items, prices and selected offer rules. Other members can see the restaurant, shared offer rules and totals. Describe actual retention, deletion and access controls. Confirm the permitted retention period with Swiggy and implement any required changes before enabling this integration.

Suggested use-case description

> CartPool helps residents of private communities coordinate a single food order. Each person signs in independently. We request read-only food tools to select a saved address, search restaurants, browse a menu, check coupons and review an existing cart. CartPool compares offers and estimates individual shares. The organizer completes checkout outside CartPool. We do not submit orders, collect funds or modify Swiggy carts.

Requested tools are `get_addresses`, `search_restaurants`, `get_restaurant_menu`, `fetch_food_coupons` and `get_food_cart`. The local integration uses OAuth with PKCE and keeps credentials in the server session. Confirm Swiggy permits the proposed group sharing of prices and offers before enabling. After allowlisting, confirm the OAuth client type and scopes with Swiggy. For the supported public PKCE flow set CARTPOOL_SWIGGY_ENABLED=true and CARTPOOL_SWIGGY_CALLBACK to the approved URL. If assigned a public client ID, set CARTPOOL_SWIGGY_CLIENT_ID. A different grant or secret-based client requires an implementation change. Test before inviting real users.

[Coupon cards](https://mcp.swiggy.com/builders/docs/reference/food/fetch_food_coupons/) depend on cart state and COD eligibility. When the list is empty, verify the restaurant and address in Swiggy, add an item there if desired, then refresh offers. The app never changes the external cart. A listing banner is informational. Unavailable coupons start unchecked. Verify all actual discounts at checkout.
