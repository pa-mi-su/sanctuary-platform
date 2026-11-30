-- A resume request can resolve to a run created on another device. Keep that
-- resolution durable even after completion, retirement or a UTC day boundary.
CREATE TABLE learning_start_requests (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    request_id UUID NOT NULL,
    run_id UUID NOT NULL REFERENCES learning_runs(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY(user_id, request_id)
);
CREATE INDEX learning_start_requests_run ON learning_start_requests(run_id);
