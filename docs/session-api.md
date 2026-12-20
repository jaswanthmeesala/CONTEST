# CartPool session API

Use one cookie jar per browser. All paths start with /api. Use JSON except for the login form. Amounts are integer paise. Deadlines are ISO 8601 timestamps with an offset.

## Sign in

1. GET /auth/csrf returns token and headerName. Send that header with the token value on all writes, including registration and login. Keep the session cookie with each request.
2. POST /auth/register with `{"displayName":"Jaswanth","email":"j@example.com","password":"a-long-demo-password"}` returns 201. Passwords must be 12–128 characters. Registration does not sign you in.
3. POST /auth/login with Content-Type application/x-www-form-urlencoded and URL-encoded email and password fields returns 204 on success. Retain the updated cookie and fetch a fresh CSRF token.
4. GET /auth/me returns id, displayName and email. POST /auth/logout returns 204. Refresh CSRF before signing in again.

## Optional Google login

GET /auth/google returns a public client ID and a single-session nonce when configured. Send the Google credential in a JSON POST to /auth/google to register or sign in, or to /auth/google/link while signed in to link the same email. These POSTs require a CSRF token. After login, fetch a fresh token before further changes.

## Coordinate a group order

The API keeps the name `pool` for a shared order. Omitting `soloTotalPaise` or sending null in a cart or preview skips the savings comparison. A value of zero means a real ₹0 checkout. The standalone /quotes endpoint still requires a solo price.


| Method | Path | Request or response |
| --- | --- | --- |
| POST | /communities | Send `{"name":"Green Valley"}`. Returns id, name and owner. |
| GET | /communities | Lists your memberships only. |
| POST | /communities/{id}/invites | Owner creates one code valid for 24 hours. Share it privately. |
| POST | /communities/join | Send `{"code":"..."}` once from a second account. |
| GET | /communities/{id}/members | Returns name, owner and me for each member. Outsiders receive 404. |
| POST | /swiggy/coupons | With a connected session send addressId, restaurantId and page 1. Returns label, terms and a nullable pricing rule per card. |
| POST | /communities/{id}/pools | Send restaurant, deadline, feePaise and optionally swiggyId and up to 20 offers. Each offer has code, percent (null for flat), minimumPaise and capPaise. Returns the pool id. |
| GET | /communities/{id}/pools | Lists aggregate totals, joined status and your own final share. |
| PUT | /pools/{id}/cart | Replace your cart with `{"soloTotalPaise":15000,"items":[{"name":"Dosa","quantity":2,"unitPaise":6000}]}`. |
| GET | /pools/{id}/cart | Returns only your cart. An absent cart returns 404. |
| DELETE | /pools/{id}/cart | Leave an open pool. |

POST /quotes remains a public stateless calculator. It uses no account information and makes no database changes. This is the only CSRF exception.

## Design review

Authentication answers who is signed in. Spring Security verifies the email and password and associates the account ID with the server session. A browser sends an HttpOnly cookie, so frontend code never needs to read that cookie. The 30-minute idle timeout and logout invalidate the session. In-memory sessions are lost when the backend restarts.

Authorization answers what that person can do in this group. The same person can own one group and be an ordinary member of another. A single global owner role would grant too much access. Every membership check uses the authenticated ID. Inaccessible groups and invalid invites return 404. Missing sessions on protected reads return 401, invalid CSRF returns 403, and duplicates or closed carts return 409.

The CSRF token lets the server check that a state-changing request carries an explicit value obtained by the client alongside the automatically sent cookie. Spring clears the previous token on login and logout. See [Spring Security's CSRF guide](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html).

Passwords use salted PBKDF2. Invitation codes contain 32 random bytes. The database stores only their SHA-256 digest. The join transaction deletes the matching unexpired row with RETURNING and inserts membership. If the membership insert fails, PostgreSQL rolls back the deletion. Concurrent redemptions cannot both consume the same code.

Before public rollout, plan for TLS and Secure cookies, rate limits, email ownership checks, account recovery and cleanup of expired invitations. Use synthetic data for local testing.
