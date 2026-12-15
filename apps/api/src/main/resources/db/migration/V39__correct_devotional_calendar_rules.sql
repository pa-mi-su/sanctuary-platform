-- Affect recommendations only. Prayer text, user progress, reminders and share IDs stay intact.
ALTER TABLE novena_serving_rules ADD COLUMN annual_schedule boolean NOT NULL DEFAULT true;
ALTER TABLE novena_serving_rules ADD COLUMN featured_priority integer NOT NULL DEFAULT 0;

-- Used after a fresh legacy-content import as well as during an in-place upgrade.
CREATE FUNCTION apply_devotional_schedule_corrections() RETURNS void LANGUAGE sql AS $calendar$
UPDATE novena_serving_rules SET annual_schedule = false
WHERE novena_id IN ('election', 'novena_for_popes_repose_and_new_pope');

-- Fixed means a literal date. Opt into the feast being observed explicitly, including
-- across civil-year boundaries (Epiphany) and when a March solemnity transfers.
UPDATE novena_serving_rules AS r
SET start_rule_type = 'before_feast', start_rule_anchor = v.anchor,
    start_rule_days_before = v.days, start_rule_month = NULL, start_rule_day = NULL,
    feast_rule_type = 'anchor', feast_rule_anchor = v.anchor,
    feast_rule_month = NULL, feast_rule_day = NULL
FROM (VALUES
  ('holy_family', 'holy_family', 9),
  ('immaculate_heart_of_mary', 'immaculate_heart', 9),
  ('mary_queen_of_the_apostles', 'pentecost', 9),
  ('corpus_christi', 'corpus_christi_sunday', 9),
  ('christ_the_king', 'christ_king', 9),
  ('epiphany_magi', 'epiphany', 9),
  ('annunciation', 'annunciation', 9),
  ('st_john_the_baptist', 'nativity_of_john', 9),
  ('st_joseph', 'st_joseph', 9),
  ('30_day_novena_to_st_joseph', 'st_joseph', 30),
  ('immaculate_conception', 'immaculate_conception', 9)
) AS v(id, anchor, days)
WHERE r.novena_id = v.id;

UPDATE novena_serving_rules SET start_rule_month = 3, start_rule_day = 9,
    feast_rule_month = 3, feast_rule_day = 18 WHERE novena_id = 'st_cyril_of_jerusalem';

-- Seasonal starts take precedence; ties after the explicit priority use the stable ID.
UPDATE novena_serving_rules SET featured_priority = CASE
    WHEN novena_id = 'divine_mercy' THEN 100
    WHEN novena_id IN ('st_andrew_christmas', 'novena_to_the_holy_spirit') THEN 90
    ELSE 50 END
WHERE novena_id IN ('divine_mercy', 'st_andrew_christmas', 'novena_to_the_holy_spirit',
    'epiphany_magi', 'corpus_christi', 'christ_the_king', 'annunciation', 'st_joseph',
    'immaculate_conception', 'holy_family', 'immaculate_heart_of_mary', 'sacred_heart');
$calendar$;

SELECT apply_devotional_schedule_corrections();
