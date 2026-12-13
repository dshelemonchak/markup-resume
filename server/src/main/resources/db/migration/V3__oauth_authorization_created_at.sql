-- When an authorization began. A request left on the consent page has no token and so no other time; this is what
-- lets it be deleted once it is old (EndedAuthorizations). SAS names its columns, so it leaves this one to the default.
ALTER TABLE oauth2_authorization ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();
