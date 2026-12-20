CREATE TABLE app_user (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    display_name varchar(80) NOT NULL CHECK (btrim(display_name) <> ''),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE community (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(100) NOT NULL CHECK (btrim(name) <> '')
);

CREATE TABLE community_member (
    community_id uuid NOT NULL REFERENCES community(id),
    user_id uuid NOT NULL REFERENCES app_user(id),
    joined_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (community_id, user_id)
);
CREATE INDEX membership_by_user ON community_member(user_id, community_id);

CREATE TABLE order_pool (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    community_id uuid NOT NULL,
    organizer_id uuid NOT NULL,
    restaurant varchar(120) NOT NULL CHECK (btrim(restaurant) <> ''),
    deadline timestamptz NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','LOCKED','EXPIRED')),
    fee_paise bigint NOT NULL CHECK (fee_paise BETWEEN 0 AND 100000000),
    coupon_percent integer CHECK (coupon_percent BETWEEN 1 AND 100),
    minimum_paise bigint CHECK (minimum_paise BETWEEN 0 AND 100000000),
    cap_paise bigint CHECK (cap_paise BETWEEN 1 AND 100000000),
    CHECK (num_nonnulls(coupon_percent, minimum_paise, cap_paise) IN (0,3)),
    FOREIGN KEY (community_id, organizer_id) REFERENCES community_member(community_id, user_id),
    UNIQUE (id, community_id)
);
CREATE INDEX open_deadlines ON order_pool(deadline, id) WHERE status = 'OPEN';
CREATE INDEX community_pools ON order_pool(community_id, deadline);

CREATE TABLE pool_participant (
    pool_id uuid NOT NULL,
    community_id uuid NOT NULL,
    user_id uuid NOT NULL,
    solo_total_paise bigint NOT NULL CHECK (solo_total_paise BETWEEN 0 AND 100000000),
    joined_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (pool_id, user_id),
    FOREIGN KEY (pool_id, community_id) REFERENCES order_pool(id, community_id),
    FOREIGN KEY (community_id, user_id) REFERENCES community_member(community_id, user_id)
);

CREATE TABLE cart_item (
    pool_id uuid NOT NULL,
    user_id uuid NOT NULL,
    position integer NOT NULL CHECK (position BETWEEN 0 AND 49),
    name varchar(120) NOT NULL CHECK (btrim(name) <> ''),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 100),
    unit_paise bigint NOT NULL CHECK (unit_paise BETWEEN 1 AND 100000000),
    PRIMARY KEY (pool_id, user_id, position),
    FOREIGN KEY (pool_id, user_id) REFERENCES pool_participant(pool_id, user_id) ON DELETE CASCADE
);

CREATE TABLE pricing_quote (
    pool_id uuid PRIMARY KEY REFERENCES order_pool(id),
    total_paise bigint NOT NULL CHECK (total_paise >= 0),
    discount_paise bigint NOT NULL CHECK (discount_paise >= 0),
    quoted_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE TABLE quote_share (
    pool_id uuid NOT NULL REFERENCES pricing_quote(pool_id),
    user_id uuid NOT NULL,
    due_paise bigint NOT NULL CHECK (due_paise >= 0),
    discount_paise bigint NOT NULL CHECK (discount_paise >= 0),
    fee_paise bigint NOT NULL CHECK (fee_paise >= 0),
    savings_paise bigint NOT NULL,
    PRIMARY KEY (pool_id, user_id),
    FOREIGN KEY (pool_id, user_id) REFERENCES pool_participant(pool_id, user_id)
);
