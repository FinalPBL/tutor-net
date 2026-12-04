CREATE TABLE "profile_search_profile_revision"(
    "user_id" UUID NOT NULL,
    "revision" BIGINT NOT NULL CHECK ("revision" > 0)
);

ALTER TABLE "profile_search_profile_revision" ADD PRIMARY KEY("user_id");
