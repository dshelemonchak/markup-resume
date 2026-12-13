-- The Node app's OAuth server, replaced by Spring Authorization Server (V2): its clients, codes, token families and
-- tokens. One statement, so the foreign keys between them need no order.
DROP TABLE oauth_access_tokens, oauth_refresh_tokens, oauth_token_families, oauth_authorization_codes, oauth_clients;
