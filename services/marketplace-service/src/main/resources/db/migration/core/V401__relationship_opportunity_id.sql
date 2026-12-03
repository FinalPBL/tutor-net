-- A learning relationship now stores its opportunity directly (before, only via accepted_offer_id).
-- Existing rows are filled from their accepted offer, then the column becomes required.
ALTER TABLE learning_relationships ADD COLUMN opportunity_id UUID;

UPDATE learning_relationships r
SET opportunity_id = o.opportunity_id
FROM tutor_offers o
WHERE o.id = r.accepted_offer_id;

ALTER TABLE learning_relationships ALTER COLUMN opportunity_id SET NOT NULL;
ALTER TABLE learning_relationships
    ADD CONSTRAINT fk_relationship_opportunity FOREIGN KEY (opportunity_id) REFERENCES tutoring_opportunities (id);
