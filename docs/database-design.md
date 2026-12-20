# Pool persistence and checkout

Read the [first migration](../backend/src/main/resources/db/migration/V1__communities_and_pools.sql) alongside [PoolService](../backend/src/main/java/com/cartpool/pool/PoolService.java).

## What survives a restart?

[LocalApplication](../backend/src/test/java/com/cartpool/LocalApplication.java) enables the local Spring profile. A profile is a named set of configuration values. Its data directory tells [LocalDatabase](../backend/src/test/java/com/cartpool/LocalDatabase.java) where to keep PostgreSQL files after shutdown. A new database process can use a different port while reading the same files. Test runs use a blank directory setting to get an isolated temporary database.

Flyway records applied SQL migrations in the database. On restart it validates that history and applies pending migrations. PostgreSQL uses a write-ahead log to record changes before writing the corresponding data pages. Synchronous commit waits for the transaction log to reach durable storage. The [restart test](../backend/src/test/java/com/cartpool/LocalPersistenceTest.java) checks durability settings and verifies that Flyway can reopen a migrated database without recreating its tables.

Spring keeps HTTP sessions in memory. An account survives a restart even though the user must sign in again.

## Original eight tables

| Relation | Responsibility |
| --- | --- |
| app_user | One identity per person. Display names can repeat. |
| community | One private group. |
| community_member | Links people to groups. A composite primary key prevents duplicate membership. |
| order_pool | Stores the restaurant, organizer, checkout deadline, fee, optional coupon and state. |
| pool_participant | One personal checkout baseline per pool member. The two composite foreign keys require membership in the pool's own community. |
| cart_item | A participant owns ordered line items. Leaving deletes those items through a cascading foreign key. |
| pricing_quote | One final estimate per pool. The primary key prevents duplicate quotes even if a retry reaches the insert. |
| quote_share | Records each participant's allocated discount, fee, amount due and savings. |

These tables cover the checkout estimate. A real purchase, invoice and settlement have separate lifecycles and will need their own migration. Never edit a migration already applied to a shared database. Flyway stores its checksum to detect changes.

## What happens if two workers close the same pool?

1. Spring intercepts each call to the transactional service and opens a transaction. The separate scheduler bean calls through that proxy. A direct call between methods on the same object would bypass proxy interception.
2. The JPA repository takes a pessimistic write lock on one pool row. A second closer or cart edit for that pool must wait. Other pools remain independently editable.
3. The first worker reads the database clock after locking. PostgreSQL now() is fixed at transaction start, so a waiting editor could otherwise use a stale time. An edit is admitted only if this check happens before the deadline.
4. One SQL aggregation returns each member's subtotal and baseline in stable join order. Fetching each cart separately would produce an N+1 query pattern. The existing pricing service computes the split.
5. JDBC inserts the quote and shares. Hibernate detects the managed entity's status change and writes it during flush. Both use the same transaction. A runtime failure rolls back all writes.
6. The second worker acquires the lock, sees LOCKED and exits. An empty pool becomes EXPIRED. Neither case places an external order.

The partial index on deadline and id covers only OPEN pools. The worker checks up to 100 due pools every five seconds after the previous scan finishes. A delayed scan cannot extend the edit window. Recovery after a restart requires persistent PostgreSQL.

## Review exercise

In [PoolServiceTest](../backend/src/test/java/com/cartpool/pool/PoolServiceTest.java), two members each buy ₹200 of food. A 20% coupon applies at ₹400. With ₹20 in fees, the group pays ₹340. If one member leaves, the remaining member loses the coupon and owes ₹220. Tests move the stored deadline into the past to avoid depending on timer precision.
