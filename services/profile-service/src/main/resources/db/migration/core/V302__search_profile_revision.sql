CREATE TABLE "profile_search_profile_revision"(
    "user_id" UUID NOT NULL,
    "revision" BIGINT NOT NULL CHECK ("revision" > 0)
);

ALTER TABLE "profile_search_profile_revision" ADD PRIMARY KEY("user_id");

CREATE TABLE "profile_search_export_session"(
    "snapshot_id" UUID PRIMARY KEY,
    "expires_at" TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE TABLE "profile_search_export_item"(
    "id" UUID PRIMARY KEY,
    "snapshot_id" UUID NOT NULL REFERENCES "profile_search_export_session"("snapshot_id"),
    "ordinal" INTEGER NOT NULL,
    "user_id" UUID NOT NULL,
    "revision" BIGINT NOT NULL CHECK ("revision" > 0),
    "snapshot_json" TEXT NOT NULL,
    CONSTRAINT "profile_search_export_item_unique" UNIQUE("snapshot_id", "ordinal")
);

CREATE INDEX "profile_search_export_item_page_index"
    ON "profile_search_export_item"("snapshot_id", "ordinal");
