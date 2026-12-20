# CartPool contest architecture

Decision date — 13 December 2026. Target submission — 21 December 2026.

## Product boundary

Start with an invite-only group ordering from one restaurant for a shared pickup point. A slot is a checkout deadline. It does not guarantee a delivery time. At the deadline, freeze the cart and ask the organizer to review the quote and check out externally. Participants settle directly with the organizer. CartPool records settlement status and never holds funds.

## Contest scope

Budget 16–24 hours across eight days at ₹0. Build a mobile-first demo for one invited group. Prioritize two live browser sessions, manual item entry, one percentage coupon with a minimum and cap, shared fees, a deadline and an itemized quote. Codex implements and tests each feature, then reviews the business rules and engineering trade-offs with Jaswanth. Keep the last day for tests, styling and a recorded walkthrough.

## Stack

| Area | Decision |
| --- | --- |
| Application | Java 21, Spring Boot 4.2, Maven Wrapper, Spring MVC |
| Persistence | PostgreSQL, Flyway, Spring Data JPA, explicit SQL for conditional updates |
| Identity | Spring Security, server sessions, CSRF protection, invite-based group access |
| UI | React, TypeScript, Vite, Tailwind CSS, TanStack Query |
| Updates | REST and periodic refetch while the pool is open |
| AI | Optional local Ollama qwen3:1.7b for pasted coupon text, called from Spring via HTTP |
| Quality | JUnit pricing tests, PostgreSQL deadline tests and a manual two-browser walkthrough |
| Delivery | Local Spring Boot demo with Neon Free PostgreSQL. Record the walkthrough for reviewers |

Develop with the Vite proxy and a dedicated development PostgreSQL database. CI can run PostgreSQL as a service. Local Docker is optional. Run one application instance for the contest. Package by feature within one Spring Boot application.

## Correctness

- Serialize participant edits and closing against the same pool row. Check the database clock after acquiring the lock. Reject late edits even if the scheduler has not run yet.
- Use a Spring scheduled task to scan persistent deadlines. A conditional transition from OPEN to LOCKED and a unique quote per pool revision make retries safe. Recover overdue pools after a restart. Expire empty pools.
- Authorize each read. Return other members' aggregate totals without item details.
- Compute in integer paise. Allocate eligible discounts proportionally, then distribute rounding remainders deterministically. Split common fees equally. Assert that shares sum to the final bill.
- Compare participant-provided solo totals against one pooled checkout under eligible offers. Label unknown costs explicitly. Flag anyone who would pay more. Require renewed approval for increases. Distinguish estimates from the final invoice.
- AI proposes editable fields from text. Require review before saving. Allow manual entry if offline or slow. Never expose Ollama to the public internet.

## Demo acceptance tests

Two browsers join a private pool. An edit updates both views. A withdrawal changes coupon eligibility. Restarting across the deadline produces one locked quote. A late edit fails. The final invoice reconciles to the paise. An outsider cannot read the pool. Manual entry works with AI disabled.

Defer screenshot extraction, live platform checkout, wallets, multi-order partitioning, SSE, Redis, messaging infrastructure and a separate Python service until the core flow is verified.
