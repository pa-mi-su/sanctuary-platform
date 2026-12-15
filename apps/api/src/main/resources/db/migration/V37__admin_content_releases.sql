-- Reviewed sleep-library releases contain content only, never account or user-state tables.
CREATE TABLE admin_content_releases (
 id UUID PRIMARY KEY, name TEXT NOT NULL, state TEXT NOT NULL CHECK(state IN ('preview','applied','rolled_back','discarded')),
 manifest JSONB NOT NULL, before_snapshot JSONB NOT NULL, after_versions JSONB,
 created_by TEXT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 applied_at TIMESTAMPTZ, rolled_back_at TIMESTAMPTZ
);
CREATE TABLE admin_release_media (
 release_id UUID NOT NULL REFERENCES admin_content_releases(id) ON DELETE CASCADE,
 id UUID NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('cover','audio')), content_type TEXT NOT NULL,
 sha256 TEXT NOT NULL, data BYTEA NOT NULL CHECK(octet_length(data)>0 AND octet_length(data)<=67108864),
 PRIMARY KEY(release_id,id)
);
