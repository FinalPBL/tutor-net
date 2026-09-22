-- Local/test fixture only. Not an authoritative administrative location dataset.
INSERT INTO locations(id,country,province,district,created_at,updated_at)
VALUES ('44444444-4444-4444-8444-444444444444',NULL,'Fixture City','Fixture District',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
ON CONFLICT(id) DO NOTHING;
