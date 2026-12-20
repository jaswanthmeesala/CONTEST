# Community notifications

A new group order generates one notification for every account in the community at creation, including the organizer. Members who join later can still browse the group. The inbox is scoped to the logged-in account and current membership. No recipient list or other members' cart items appear in the message.

## Local demo

Open [the app](http://localhost:5176/), join the same community from a second profile, and then start an order. Open the bell from either account and click **Join now**. To test the login path, copy the link, sign out and open it again. The URL contains community and pool UUIDs, never a login token or arbitrary redirect. Sign-in returns to the pool only if the account belongs to that group. A closed pool opens in History. Opening a link never places an order or joins a cart.

## Hosted delivery

Follow [the Render setup](deployment.md#activate-optional-hosted-services) for Brevo over HTTPS. Only Google-linked members who opt in before the order is created enter the hosted email queue. The worker rechecks that preference before sending. Each message has one recipient. A provider acceptance records SENT and does not prove inbox delivery. Permanent HTTP rejections fail immediately. Transient failures retry within the daily limit. The production API key lives only on Render.

## Enable external email locally

For Gmail on this Windows machine, select **CartPool backend (live Gmail)** in VS Code and press F5. It uses the same port as the regular preview. Both launches reuse the same local data. Stop the current backend before switching modes. The default **CartPool backend** launch keeps delivery off.

Enter a [Google app password](https://myaccount.google.com/apppasswords) without spaces in the masked VS Code prompt. Google requires [2-Step Verification](https://support.google.com/accounts/answer/185833) for app passwords. The live launch checks the SMTP connection at startup. New pools then send real messages to all registered community members. Use only addresses you intend to notify.

The machine-local file `backend/.cartpool/gmail.properties` is ignored by Git. To change Gmail accounts, update only `spring.mail.username` there and use the new account's app password on the next live launch. The From address follows the username. On a fresh clone, create the file with the following settings.

```properties
spring.mail.host=smtp.gmail.com
spring.mail.port=587
spring.mail.username=your-sender@example.com
spring.mail.properties.mail.smtp.auth=true
spring.mail.test-connection=true
cartpool.mail.from=${spring.mail.username}
```

### Other launch environments

The demo has email off by default. For actual delivery, supply the following environment variables to the backend process and restart it. Use a dedicated sender account and keep credentials outside Git. Use the provider's SMTP submission host and a STARTTLS port. Credentials can be set in a local secret manager or your hosting provider's environment settings.

| Variable | Value |
| --- | --- |
| CARTPOOL_MAIL_ENABLED | true |
| CARTPOOL_MAIL_FROM | Sender address approved by the SMTP provider |
| CARTPOOL_WEB_URL | Public HTTPS origin serving CartPool and /api, without a trailing slash |
| SPRING_MAIL_HOST | SMTP submission host |
| SPRING_MAIL_PORT | 587 or the provider's STARTTLS port |
| SPRING_MAIL_USERNAME | SMTP account |
| SPRING_MAIL_PASSWORD | SMTP credential |
| SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH | true |

Keep the scheduler enabled. The preview saves notifications in local PostgreSQL across restarts. Pending live emails can resume on the next live launch if the order is still open. When testing with Gmail, use a community containing only intended recipients. Do not enable external delivery on an untrusted public signup form before adding email verification and sending limits. Never paste SMTP credentials into chat.

A localhost link only works on the machine serving the preview. The web URL must point to a site recipients can reach. Old preview notifications are never delivered retroactively. Test accounts should stay in preview mode. The automated email test uses a loopback-only SMTP sink.

## Why a transaction outbox?

Saving the pool and recipient rows in one transaction prevents an email for a rolled-back pool. The delivery job claims one message at a time using a short PostgreSQL lease and sends outside the transaction. Failed deliveries retry with exponential delays up to five attempts. A lease expires after two minutes so another worker can recover an interrupted send. A closed pool or revoked membership prevents a pending send. PREVIEW means SMTP is off. SENT means an SMTP server accepted the message, which cannot guarantee inbox delivery. A crash after SMTP acceptance but before recording SENT can cause a duplicate on retry.

See [PoolMailer](../backend/src/main/java/com/cartpool/notification/PoolMailer.java), [PoolNotifications](../backend/src/main/java/com/cartpool/notification/PoolNotifications.java) and [the SMTP integration test](../backend/src/test/java/com/cartpool/notification/PoolMailTest.java).
