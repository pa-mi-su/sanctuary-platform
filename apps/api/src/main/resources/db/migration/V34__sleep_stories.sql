CREATE TABLE sleep_stories (
    id TEXT PRIMARY KEY,
    slug TEXT NOT NULL UNIQUE,
    title_en TEXT NOT NULL CHECK (btrim(title_en) <> ''),
    title_es TEXT NOT NULL DEFAULT '',
    title_pl TEXT NOT NULL DEFAULT '',
    image_url TEXT,
    audio_url TEXT,
    status TEXT NOT NULL DEFAULT 'draft' CHECK (status IN ('draft', 'published')),
    sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (image_url IS NULL OR image_url = '' OR (image_url ~ '^https://[^[:space:]]+$' AND length(image_url) <= 4096)),
    CHECK (audio_url IS NULL OR audio_url = '' OR (audio_url ~ '^https://[^[:space:]]+$' AND length(audio_url) <= 4096)),
    CHECK (status <> 'published' OR (coalesce(image_url, '') <> '' AND coalesce(audio_url, '') <> ''))
);
CREATE INDEX sleep_stories_public_order ON sleep_stories(status, sort_order, id);

-- Editorial placeholders are drafts: the public catalog cannot expose unfinished audio.
INSERT INTO sleep_stories(id, slug, title_en, title_es, title_pl, sort_order) VALUES
('sleep-peaceful-night', 'sleep-peaceful-night', 'A Peaceful Night', 'Una noche en paz', 'Spokojna noc', 0),
('sleep-rest-in-hope', 'sleep-rest-in-hope', 'Rest in Hope', 'Descansa en la esperanza', 'Odpoczynek w nadziei', 1),
('sleep-quiet-with-god', 'sleep-quiet-with-god', 'Quiet with God', 'En calma con Dios', 'Cisza z Bogiem', 2);
