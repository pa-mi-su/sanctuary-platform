-- Prefix lookups keep the admin learner directory bounded without an extension dependency.
CREATE INDEX learning_user_email_prefix ON users ((lower(coalesce(email, ''))) text_pattern_ops);
CREATE INDEX learning_user_name_prefix ON users ((lower(coalesce(display_name, ''))) text_pattern_ops);
