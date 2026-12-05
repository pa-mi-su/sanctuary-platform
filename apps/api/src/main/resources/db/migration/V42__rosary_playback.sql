-- NULL leaves an attached recording private. Publication is per asset and language.
ALTER TABLE prayers ADD COLUMN playback_en text, ADD COLUMN playback_es text, ADD COLUMN playback_pl text;
