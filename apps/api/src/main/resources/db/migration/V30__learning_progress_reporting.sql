CREATE TABLE learning_reading_progress (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    lesson_id UUID NOT NULL REFERENCES learning_lessons(id),
    highest_step INTEGER NOT NULL CHECK (highest_step >= 0),
    total_steps INTEGER NOT NULL CHECK (total_steps > 0 AND highest_step < total_steps),
    first_viewed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_viewed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY(user_id, lesson_id)
);
CREATE INDEX learning_reading_recent ON learning_reading_progress(last_viewed_at DESC, user_id);
CREATE INDEX learning_run_recent ON learning_runs(created_at DESC, user_id);
CREATE INDEX learning_run_completed_recent ON learning_runs(completed_at DESC, user_id) WHERE completed_at IS NOT NULL;
CREATE INDEX learning_answer_recent ON learning_answers(answered_at DESC, run_id);
CREATE INDEX learning_review_recent ON learning_review_events(created_at DESC, user_id);
CREATE INDEX learning_review_card_events ON learning_review_events(user_id, question_id, created_at DESC);
