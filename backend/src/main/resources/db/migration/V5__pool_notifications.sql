CREATE TABLE pool_notification (
    pool_id uuid NOT NULL REFERENCES order_pool(id),
    user_id uuid NOT NULL REFERENCES account(user_id),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    state varchar(12) NOT NULL CHECK (state IN ('PREVIEW','QUEUED','SENDING','SENT','FAILED','EXPIRED')),
    attempts integer NOT NULL DEFAULT 0,
    retry_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    sent_at timestamptz,
    PRIMARY KEY(pool_id,user_id)
);
CREATE INDEX notification_inbox ON pool_notification(user_id,created_at DESC);
CREATE INDEX pending_mail ON pool_notification(retry_at) WHERE state IN ('QUEUED','SENDING');
