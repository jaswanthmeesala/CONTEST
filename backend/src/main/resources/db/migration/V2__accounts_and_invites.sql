CREATE TABLE account (
    user_id uuid PRIMARY KEY REFERENCES app_user(id),
    email varchar(254) UNIQUE NOT NULL CHECK (email = lower(btrim(email))),
    password_hash text NOT NULL
);

ALTER TABLE community_member ADD COLUMN is_owner boolean NOT NULL DEFAULT false;
CREATE UNIQUE INDEX one_community_owner ON community_member(community_id) WHERE is_owner;

CREATE TABLE community_invite (
    token_hash bytea PRIMARY KEY,
    community_id uuid NOT NULL REFERENCES community(id),
    expires_at timestamptz NOT NULL DEFAULT (clock_timestamp() + interval '24 hours')
);
CREATE INDEX invite_expiry ON community_invite(expires_at);
