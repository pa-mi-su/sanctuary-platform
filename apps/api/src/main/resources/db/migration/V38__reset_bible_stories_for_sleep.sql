-- User-requested one-time reset: replace the former two-category sleep collection.
-- The shared S3 catalog is reset separately by the guarded operator procedure.
-- Preserve users, progress, other content, admin identities and audit history.
-- Clear legacy release packages too, so they cannot restore the retired recordings.
DELETE FROM admin_release_media;
DELETE FROM admin_content_releases;
DELETE FROM sleep_media_tickets;
DELETE FROM sleep_stories;
DELETE FROM sleep_media_assets;
