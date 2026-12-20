# Working on CartPool

CartPool coordinates a shared restaurant order. Checkout and reimbursements happen outside the app. Keep examples, recorded payments and live provider actions clearly distinguished in the UI.

## Project map

- `backend/src/main/java/com/cartpool` contains the Java 21 Spring Boot API. Start with `pool/PoolService.java` for lifecycle changes, `pool/Offer.java` for coupon selection and `pricing/PricingService.java` for the split.
- `frontend/src` contains the React and TypeScript app. The public `/#demo` uses read-only examples from `GET /api/demo`. Keep it usable without accounts or external providers.
- Read `docs/architecture.md`, `docs/database-design.md` and `docs/session-api.md` for the data model and API. See `README.md` for local startup and `docs/deployment.md` for Render.

## Invariants to check

- Store money in integer paise. Compare eligible offers after thresholds and caps. Apply a single winning offer. Split the discount proportionally and delivery equally. Check that shares sum to the bill, including rounding.
- Compare savings against actual or explicitly modeled solo totals. Unknown solo totals should stay unknown.
- Enforce membership and the order deadline on the server. Keep each member's dish list private. Test changes with two distinct sessions.
- Treat extracted coupons as suggestions for review. Keep provider calls optional. Use synthetic accounts and sample responses for automated tests.
- Keep credentials, private sessions, logs, local databases and submission evidence out of Git. Avoid sending mail or placing orders from tests.

## Verification

Run these from the repository root with Java 21, Maven and Node.js 22. The Playwright suite uses Chrome and starts isolated services on ports 15176 and 18083.

```sh
mvn -f backend/pom.xml test
cd frontend
npm ci
npm run build
npm test
```

For a focused public demo check, run `npm test -- preview.spec.ts` in `frontend`. Test desktop and narrow mobile layouts. For deployment changes, check the Docker smoke workflow in `.github/workflows/container.yml` and confirm the live health route after deployment.
