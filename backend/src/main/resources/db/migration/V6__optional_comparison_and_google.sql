ALTER TABLE pool_participant ALTER COLUMN solo_total_paise DROP NOT NULL;
ALTER TABLE quote_share ALTER COLUMN savings_paise DROP NOT NULL;
ALTER TABLE account ADD COLUMN google_subject varchar(255) UNIQUE;
ALTER TABLE account ALTER COLUMN password_hash DROP NOT NULL;
ALTER TABLE account ADD CONSTRAINT login_method CHECK (password_hash IS NOT NULL OR google_subject IS NOT NULL);
