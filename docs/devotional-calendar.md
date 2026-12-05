# Sanctuary devotional calendar

The dated Saints and Novenas views use U.S. Roman-calendar conventions in
English, Spanish, and Polish. Language selects content, not a country.
This is a devotional calendar, not a historical diocesan ordo.

- **Saints:** Use `/content/saints/range` for a dated view, even for one day.
  Search, share links, and the legacy month/day endpoint keep the canonical
  content unchanged. A supported transferred feast is featured on its
  observed date. Its customary date retains the devotional entry with a
  localized note giving the actual date of celebration. A reused historical
  slug alone does not identify a feast. Ordinary entries and leap-day content
  are not shifted. Home’s independently selected featured saint is not the
  dated Saints calendar.
- **Novenas:** A fixed rule means a literal civil date. Use a feast anchor
  for a movable or transferred observance. Nine days before a feast means
  feast minus nine days; the end of the displayed window is inclusive.
  The devotional duration determines whether the last day is the eve or
  the feast itself. Event-only prayers stay searchable and can be prayed
  personally; they have no automatic annual start. Among simultaneous starts,
  greater featured priority wins, then stable ID. All active novenas remain
  in the day’s list.
- **Readings:** The standalone Liturgy screens are retired. The day and range
  APIs remain available for installed clients and Daily Readings. Ascension
  defaults to Sunday; a client serving a Thursday-observing U.S. province
  can pass `ascensionThursday=true` on either endpoint. No location is
  inferred from language.
- **Coverage:** Computational tests cover 1900–4099 using the configured
  rules. The fixed ranked-observance inventory was checked against the
  USCCB's 2026, 2027, and 2028 annual calendars, and is not retrojected before
  2026. Treat future outputs as projections subject to Church revisions;
  local patronal solemnities and historical reforms are not encoded.

The Flyway V39 upgrade changes scheduling metadata, not biographies, artwork,
prayer text, reminders, commitments, or share identifiers. The legacy import
also reapplies the same schedule policy. Apply via the usual release process;
do not manually run the migration against production ahead of release.
