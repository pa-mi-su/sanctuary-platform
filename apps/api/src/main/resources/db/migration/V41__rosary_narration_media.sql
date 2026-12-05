-- Media may live in shared private object storage or the local media table.
-- Store stable asset IDs, never signed preview URLs. No language fallback.
ALTER TABLE prayers
  ADD COLUMN audio_media_id_en uuid,
  ADD COLUMN audio_media_id_es uuid,
  ADD COLUMN audio_media_id_pl uuid,
  ADD CONSTRAINT prayer_narration_target CHECK (
    (audio_media_id_en IS NULL AND audio_media_id_es IS NULL AND audio_media_id_pl IS NULL)
    OR (category = 'rosary' AND slug IN ('rosary_joyful_mysteries','rosary_sorrowful_mysteries',
                                         'rosary_glorious_mysteries','rosary_luminous_mysteries'))
  );
