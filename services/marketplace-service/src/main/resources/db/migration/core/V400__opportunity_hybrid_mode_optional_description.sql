-- Teaching mode BOTH is renamed HYBRID, and the description becomes optional (FE/BE contract).
ALTER TABLE tutoring_opportunities DROP CONSTRAINT ck_opportunity_teaching_mode;
UPDATE tutoring_opportunities SET teaching_mode = 'HYBRID' WHERE teaching_mode = 'BOTH';
ALTER TABLE tutoring_opportunities
    ADD CONSTRAINT ck_opportunity_teaching_mode CHECK (teaching_mode IN ('ONLINE', 'OFFLINE', 'HYBRID'));
ALTER TABLE tutoring_opportunities ALTER COLUMN description DROP NOT NULL;
