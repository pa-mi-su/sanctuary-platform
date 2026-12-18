-- Editorial only. Public prayer reads never consult this table.
CREATE TABLE admin_rosary_card_drafts (
    prayer_id text PRIMARY KEY REFERENCES prayers(id) ON DELETE CASCADE,
    version uuid NOT NULL,
    patch jsonb NOT NULL
);
