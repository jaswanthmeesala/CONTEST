ALTER TABLE account ADD COLUMN order_emails boolean NOT NULL DEFAULT false;

CREATE TABLE provider_usage (
    service text NOT NULL,
    usage_day date NOT NULL,
    scope text NOT NULL,
    attempts integer NOT NULL CHECK (attempts > 0),
    PRIMARY KEY (service, usage_day, scope)
);
