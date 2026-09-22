CREATE TABLE "locations"(
    "id" UUID NOT NULL,
    "country" VARCHAR(100) NULL,
    "province" VARCHAR(100) NULL,
    "district" VARCHAR(100) NULL,
    "created_at" TIMESTAMP(0) WITH
        TIME zone NOT NULL,
        "updated_at" TIMESTAMP(0)
    WITH
        TIME zone NOT NULL
);
CREATE INDEX "locations_province_district_index" ON
    "locations"("province", "district");
COMMENT
ON TABLE
    "locations" IS 'General/public location data.

Exact private learner/parent address is not modeled
as public profile information.';
ALTER TABLE
    "locations" ADD PRIMARY KEY("id");
CREATE TABLE "user_profiles"(
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "full_name" VARCHAR(150) NOT NULL,
    "avatar_object_key" VARCHAR(512) NULL,
    "bio" TEXT NULL,
    "location_id" UUID NULL,
    "created_at" TIMESTAMP(0) WITH
        TIME zone NOT NULL,
        "updated_at" TIMESTAMP(0)
    WITH
        TIME zone NOT NULL
);
CREATE INDEX "user_profiles_location_id_index" ON
    "user_profiles"("location_id");
COMMENT
ON TABLE
    "user_profiles" IS 'Common TutorNET profile.

user_id is a logical reference to:
Identity Service users.id

NO cross-service database FK.

Avatar binary object is stored in MinIO.';
ALTER TABLE
    "user_profiles" ADD PRIMARY KEY("id");
ALTER TABLE
    "user_profiles" ADD CONSTRAINT "user_profiles_user_id_unique" UNIQUE("user_id");
CREATE TABLE "learner_profiles"(
    "id" UUID NOT NULL,
    "user_profile_id" UUID NOT NULL,
    "current_grade" VARCHAR(50) NULL,
    "created_at" TIMESTAMP(0) WITH
        TIME zone NOT NULL,
        "updated_at" TIMESTAMP(0)
    WITH
        TIME zone NOT NULL
);
COMMENT
ON TABLE
    "learner_profiles" IS 'Learner-specific profile extension.';
ALTER TABLE
    "learner_profiles" ADD PRIMARY KEY("id");
ALTER TABLE
    "learner_profiles" ADD CONSTRAINT "learner_profiles_user_profile_id_unique" UNIQUE("user_profile_id");
CREATE TABLE "tutor_profiles"(
    "id" UUID NOT NULL,
    "user_profile_id" UUID NOT NULL,
    "teaching_mode" VARCHAR(32) NOT NULL,
    "experience_years" INTEGER NULL,
    "verification_status" VARCHAR(32) NOT NULL,
    "created_at" TIMESTAMP(0) WITH
        TIME zone NOT NULL,
        "updated_at" TIMESTAMP(0)
    WITH
        TIME zone NOT NULL
);
CREATE INDEX "tutor_profiles_teaching_mode_index" ON
    "tutor_profiles"("teaching_mode");
CREATE INDEX "tutor_profiles_verification_status_index" ON
    "tutor_profiles"("verification_status");
COMMENT
ON TABLE
    "tutor_profiles" IS 'Professional Tutor profile extension.

Teaching mode:
ONLINE
OFFLINE
BOTH

Verification status is managed as Tutor profile state.';
ALTER TABLE
    "tutor_profiles" ADD PRIMARY KEY("id");
ALTER TABLE
    "tutor_profiles" ADD CONSTRAINT "tutor_profiles_user_profile_id_unique" UNIQUE("user_profile_id");
CREATE TABLE "educations"(
    "id" UUID NOT NULL,
    "user_profile_id" UUID NOT NULL,
    "institution_name" VARCHAR(255) NOT NULL,
    "degree" VARCHAR(150) NULL,
    "field_of_study" VARCHAR(255) NULL,
    "start_year" INTEGER NULL,
    "end_year" INTEGER NULL,
    "description" TEXT NULL,
    "created_at" TIMESTAMP(0) WITH
        TIME zone NOT NULL,
        "updated_at" TIMESTAMP(0)
    WITH
        TIME zone NOT NULL
);
CREATE INDEX "educations_user_profile_id_index" ON
    "educations"("user_profile_id");
ALTER TABLE
    "educations" ADD PRIMARY KEY("id");
CREATE TABLE "tutor_experiences"(
    "id" UUID NOT NULL,
    "tutor_profile_id" UUID NOT NULL,
    "title" VARCHAR(255) NULL,
    "organization" VARCHAR(255) NULL,
    "description" TEXT NULL,
    "start_date" DATE NULL,
    "end_date" DATE NULL,
    "created_at" TIMESTAMP(0) WITH
        TIME zone NOT NULL,
        "updated_at" TIMESTAMP(0)
    WITH
        TIME zone NOT NULL
);
CREATE INDEX "tutor_experiences_tutor_profile_id_index" ON
    "tutor_experiences"("tutor_profile_id");
ALTER TABLE
    "tutor_experiences" ADD PRIMARY KEY("id");
CREATE TABLE "tutor_certificates"(
    "id" UUID NOT NULL,
    "tutor_profile_id" UUID NOT NULL,
    "certificate_name" VARCHAR(255) NOT NULL,
    "issuer" VARCHAR(255) NULL,
    "object_key" VARCHAR(512) NOT NULL,
    "verification_status" VARCHAR(32) NOT NULL,
    "verified_by_user_id" UUID NULL,
    "verified_at" TIMESTAMP(0) WITH
        TIME zone NULL,
        "created_at" TIMESTAMP(0)
    WITH
        TIME zone NOT NULL,
        "updated_at" TIMESTAMP(0)
    WITH
        TIME zone NOT NULL
);
CREATE INDEX "tutor_certificates_tutor_profile_id_index" ON
    "tutor_certificates"("tutor_profile_id");
CREATE INDEX "tutor_certificates_verification_status_index" ON
    "tutor_certificates"("verification_status");
COMMENT
ON TABLE
    "tutor_certificates" IS 'Certificate binary is stored in MinIO.

object_key references MinIO object.

verified_by_user_id is a logical reference to
Identity Service users.id.

NO cross-service FK.';
ALTER TABLE
    "tutor_certificates" ADD PRIMARY KEY("id");
CREATE TABLE "tutor_teaching_areas"(
    "tutor_profile_id" UUID NOT NULL,
    "location_id" UUID NOT NULL,
    "created_at" TIMESTAMP(0) WITH
        TIME zone NOT NULL
);
ALTER TABLE
    "tutor_teaching_areas" ADD PRIMARY KEY("tutor_profile_id", "location_id");
CREATE INDEX "tutor_teaching_areas_location_id_index" ON
    "tutor_teaching_areas"("location_id");
CREATE TABLE "tutor_rates"(
    "id" UUID NOT NULL,
    "tutor_profile_id" UUID NOT NULL,
    "billing_unit" VARCHAR(32) NOT NULL,
    "amount" DECIMAL(12, 2) NOT NULL,
    "created_at" TIMESTAMP(0) WITH
        TIME zone NOT NULL,
        "updated_at" TIMESTAMP(0)
    WITH
        TIME zone NOT NULL
);
CREATE INDEX "tutor_rates_tutor_profile_id_index" ON
    "tutor_rates"("tutor_profile_id");
ALTER TABLE
    "tutor_rates" ADD CONSTRAINT "tutor_rates_tutor_profile_id_billing_unit_unique" UNIQUE("tutor_profile_id", "billing_unit");
CREATE INDEX "tutor_rates_billing_unit_amount_index" ON
    "tutor_rates"("billing_unit", "amount");
COMMENT
ON TABLE
    "tutor_rates" IS 'Current requirement allows advertised fee by:

HOUR
SESSION
MONTH

Subject-specific pricing is NOT modeled until
business requirement requires it.';
ALTER TABLE
    "tutor_rates" ADD PRIMARY KEY("id");
CREATE TABLE "outbox_events"(
    "id" UUID NOT NULL,
    "aggregate_type" VARCHAR(100) NOT NULL,
    "aggregate_id" VARCHAR(255) NOT NULL,
    "event_type" VARCHAR(150) NOT NULL,
    "event_version" INTEGER NOT NULL DEFAULT 1,
    "payload" jsonb NOT NULL,
    "correlation_id" UUID NULL,
    "causation_id" UUID NULL,
    "occurred_at" TIMESTAMP(0) WITH
        TIME zone NOT NULL,
        "published_at" TIMESTAMP(0)
    WITH
        TIME zone NULL
);
CREATE INDEX "outbox_events_occurred_at_index" ON
    "outbox_events"("occurred_at");
COMMENT
ON TABLE
    "outbox_events" IS 'REAL PostgreSQL infrastructure table.

Transactional Outbox.

Used for reliable Profile Service integration events.';
ALTER TABLE
    "outbox_events" ADD PRIMARY KEY("id");
ALTER TABLE
    "tutor_rates" ADD CONSTRAINT "tutor_rates_tutor_profile_id_foreign" FOREIGN KEY("tutor_profile_id") REFERENCES "tutor_profiles"("id");
ALTER TABLE
    "tutor_certificates" ADD CONSTRAINT "tutor_certificates_tutor_profile_id_foreign" FOREIGN KEY("tutor_profile_id") REFERENCES "tutor_profiles"("id");
ALTER TABLE
    "tutor_profiles" ADD CONSTRAINT "tutor_profiles_user_profile_id_foreign" FOREIGN KEY("user_profile_id") REFERENCES "user_profiles"("id");
ALTER TABLE
    "educations" ADD CONSTRAINT "educations_user_profile_id_foreign" FOREIGN KEY("user_profile_id") REFERENCES "user_profiles"("id");
ALTER TABLE
    "user_profiles" ADD CONSTRAINT "user_profiles_location_id_foreign" FOREIGN KEY("location_id") REFERENCES "locations"("id");
ALTER TABLE
    "tutor_teaching_areas" ADD CONSTRAINT "tutor_teaching_areas_location_id_foreign" FOREIGN KEY("location_id") REFERENCES "locations"("id");
ALTER TABLE
    "tutor_teaching_areas" ADD CONSTRAINT "tutor_teaching_areas_tutor_profile_id_foreign" FOREIGN KEY("tutor_profile_id") REFERENCES "tutor_profiles"("id");
ALTER TABLE
    "tutor_experiences" ADD CONSTRAINT "tutor_experiences_tutor_profile_id_foreign" FOREIGN KEY("tutor_profile_id") REFERENCES "tutor_profiles"("id");
ALTER TABLE
    "learner_profiles" ADD CONSTRAINT "learner_profiles_user_profile_id_foreign" FOREIGN KEY("user_profile_id") REFERENCES "user_profiles"("id");