CREATE TABLE learning_lessons (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug TEXT NOT NULL CHECK (length(slug) BETWEEN 1 AND 100),
    revision INTEGER NOT NULL CHECK (revision > 0),
    audience TEXT NOT NULL CHECK (audience IN ('family','explore','deepen')),
    unit_key TEXT NOT NULL,
    position INTEGER NOT NULL CHECK (position BETWEEN 1 AND 10000),
    level INTEGER NOT NULL CHECK (level BETWEEN 1 AND 3),
    state TEXT NOT NULL DEFAULT 'draft' CHECK (state IN ('draft','published','superseded','retired')),
    body JSONB NOT NULL,
    edit_version INTEGER NOT NULL DEFAULT 1,
    reviewed_by TEXT,
    published_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(slug, revision)
);
CREATE UNIQUE INDEX learning_one_draft_revision ON learning_lessons(slug) WHERE state = 'draft';
CREATE UNIQUE INDEX learning_one_published_revision ON learning_lessons(slug) WHERE state = 'published';
CREATE INDEX learning_library_page ON learning_lessons(audience, position, id) WHERE state = 'published';
CREATE TABLE learning_questions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id UUID NOT NULL REFERENCES learning_lessons(id),
    question_key TEXT NOT NULL,
    ordinal INTEGER NOT NULL,
    body JSONB NOT NULL,
    UNIQUE(lesson_id, question_key), UNIQUE(lesson_id, ordinal)
);
CREATE INDEX learning_questions_lesson ON learning_questions(lesson_id, ordinal);
CREATE TABLE learning_daily_sets (
    day DATE NOT NULL,
    question_ids UUID[] NOT NULL CHECK (cardinality(question_ids) = 5),
    audience TEXT NOT NULL CHECK (audience IN ('family','explore','deepen')),
    published_by TEXT NOT NULL,
    published_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY(day, audience)
);
CREATE TABLE learning_profiles (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    audience TEXT NOT NULL CHECK (audience IN ('family','explore','deepen')),
    level INTEGER NOT NULL DEFAULT 1 CHECK (level BETWEEN 1 AND 3),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE learning_runs (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    mode TEXT NOT NULL CHECK (mode IN ('lesson','daily')),
    lesson_id UUID REFERENCES learning_lessons(id),
    day DATE,
    audience TEXT NOT NULL CHECK (audience IN ('family','explore','deepen')),
    question_ids UUID[] NOT NULL CHECK (cardinality(question_ids) BETWEEN 1 AND 10),
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((mode = 'lesson' AND lesson_id IS NOT NULL AND day IS NULL) OR
           (mode = 'daily' AND lesson_id IS NULL AND day IS NOT NULL))
);
CREATE UNIQUE INDEX learning_one_daily_run ON learning_runs(user_id, day, audience) WHERE mode = 'daily';
CREATE INDEX learning_runs_user ON learning_runs(user_id, created_at DESC);
CREATE INDEX learning_completion ON learning_runs(user_id, lesson_id) WHERE completed_at IS NOT NULL;
CREATE TABLE learning_answers (
    run_id UUID NOT NULL REFERENCES learning_runs(id) ON DELETE CASCADE,
    question_id UUID NOT NULL REFERENCES learning_questions(id),
    selected INTEGER NOT NULL CHECK (selected BETWEEN 0 AND 3),
    correct BOOLEAN NOT NULL,
    answered_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY(run_id, question_id)
);
CREATE TABLE learning_review_cards (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    question_id UUID NOT NULL REFERENCES learning_questions(id),
    stage INTEGER NOT NULL DEFAULT 0 CHECK (stage BETWEEN 0 AND 4),
    due_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY(user_id, question_id)
);
CREATE INDEX learning_review_due ON learning_review_cards(user_id, due_at, question_id);
CREATE TABLE learning_review_events (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_id UUID NOT NULL,
    question_id UUID NOT NULL REFERENCES learning_questions(id),
    remembered BOOLEAN NOT NULL,
    resulting_stage INTEGER NOT NULL,
    resulting_due_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY(user_id, event_id)
);
