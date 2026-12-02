-- The description becomes optional (FE/BE contract). Teaching modes stay ONLINE, OFFLINE, BOTH.
ALTER TABLE tutoring_opportunities ALTER COLUMN description DROP NOT NULL;
