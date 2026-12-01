-- Private media and member-visible previews. No external public audio URLs are published.
CREATE TABLE sleep_media_assets (
 id UUID PRIMARY KEY, kind TEXT NOT NULL CHECK(kind IN ('cover','audio')),
 content_type TEXT NOT NULL, data BYTEA NOT NULL,
 created_by TEXT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 CHECK(octet_length(data)>0 AND octet_length(data)<=67108864)
);
CREATE TABLE sleep_media_tickets (
 token_hash TEXT PRIMARY KEY, media_key TEXT NOT NULL, subject TEXT NOT NULL,
 expires_at TIMESTAMPTZ NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX sleep_media_tickets_expiry ON sleep_media_tickets(expires_at);
ALTER TABLE sleep_stories
 ADD COLUMN cover_key TEXT NOT NULL DEFAULT '',
 ADD COLUMN audio_media_id UUID REFERENCES sleep_media_assets(id),
 ADD COLUMN description_en TEXT NOT NULL DEFAULT '',
 ADD COLUMN description_es TEXT NOT NULL DEFAULT '',
 ADD COLUMN description_pl TEXT NOT NULL DEFAULT '',
 ADD CONSTRAINT sleep_cover_key_valid CHECK(cover_key='' OR cover_key IN ('garden-v1','galilee-v1','bethlehem-v1','shepherd-v1','evening-trust-v1','rest-christ-v1') OR cover_key ~ '^asset:[0-9a-f-]{36}$');
ALTER TABLE sleep_stories DROP CONSTRAINT sleep_stories_status_check;
ALTER TABLE sleep_stories ADD CONSTRAINT sleep_stories_status_check CHECK(status IN ('draft','coming_soon','published','archived'));
ALTER TABLE sleep_stories DROP CONSTRAINT sleep_stories_check;
ALTER TABLE sleep_stories DROP CONSTRAINT sleep_scripture_published_source;
ALTER TABLE sleep_stories ADD CONSTRAINT sleep_scripture_published_source CHECK(status NOT IN ('coming_soon','published') OR kind<>'scripture' OR (btrim(scripture_reference)<>'' AND btrim(bible_translation)<>''));
ALTER TABLE sleep_stories ADD CONSTRAINT sleep_visible_cover_transcript CHECK(status NOT IN ('coming_soon','published') OR (cover_key<>'' AND btrim(transcript_en)<>''));
ALTER TABLE sleep_stories ADD CONSTRAINT sleep_published_private_media CHECK(status<>'published' OR (cover_key<>'' AND audio_media_id IS NOT NULL));
UPDATE sleep_stories SET cover_key='garden-v1', description_en='A peaceful walk through a monastery garden, ending with a prayer of trust.' WHERE id='sleep-peaceful-night' AND cover_key='' AND coalesce(image_url,'')='';
UPDATE sleep_stories SET cover_key='galilee-v1', description_en='Follow a fisherman tending the evening lamps beside the quiet Sea of Galilee.' WHERE id='sleep-rest-in-hope' AND cover_key='' AND coalesce(image_url,'')='';
UPDATE sleep_stories SET cover_key='bethlehem-v1', description_en='An original story of hospitality, lamplight, and a simple room prepared for travelers.' WHERE id='sleep-quiet-with-god' AND cover_key='' AND coalesce(image_url,'')='';
UPDATE sleep_stories SET cover_key='shepherd-v1', description_en='The psalm of the Good Shepherd, with a brief opening and closing prayer.' WHERE id='scripture-good-shepherd' AND cover_key='' AND coalesce(image_url,'')='';
UPDATE sleep_stories SET cover_key='evening-trust-v1', description_en='An evening psalm that brings distress before God and ends in hope and rest.' WHERE id='scripture-evening-peace' AND cover_key='' AND coalesce(image_url,'')='';
UPDATE sleep_stories SET cover_key='rest-christ-v1', description_en='Hear the invitation of Jesus to those who labour and are burdened.' WHERE id='scripture-rest-in-christ' AND cover_key='' AND coalesce(image_url,'')='';
UPDATE sleep_stories SET transcript_en='The Good Shepherd

Welcome to Sanctuary.

Tonight, we are listening to the psalm of the Good Shepherd. In the Douay–Rheims Bible, this is Psalm twenty-two, known as Psalm twenty-three in many modern editions.

This reading is from the Douay–Rheims Bible, Challoner revision.


In the name of the Father, and of the Son, and of the Holy Spirit. Amen.

Lord Jesus, our Good Shepherd, help us listen to your word. Receive the concerns we bring to this evening, and lead us in your peace. Amen.


The Lord ruleth me: and I shall want nothing.


He hath set me in a place of pasture. He hath brought me up, on the water of refreshment:


He hath converted my soul. He hath led me on the paths of justice, for his own name''s sake.


For though I should walk in the midst of the shadow of death, I will fear no evils, for thou art with me. Thy rod and thy staff, they have comforted me.


Thou hast prepared a table before me against them that afflict me. Thou hast anointed my head with oil; and my chalice which inebriateth me, how goodly is it!


And thy mercy will follow me all the days of my life. And that I may dwell in the house of the Lord unto length of days.


Let us pray.

Lord Jesus, thank you for the care you give us. Be near to those who are afraid, those who are alone, and those who need comfort tonight. Help us trust you with the hours ahead. You who live and reign forever and ever. Amen.
', bible_translation='Douay–Rheims, Challoner revision', scripture_reference='Psalm 22:1–6 (23 in modern numbering)' WHERE id='scripture-good-shepherd' AND transcript_en='' AND status='draft';
UPDATE sleep_stories SET transcript_en='An Evening Prayer of Trust

Welcome to Sanctuary.

Tonight, we are listening to Psalm four, beginning at verse two in the Douay–Rheims Bible. It is a prayer that brings distress before God and ends in trust.

This reading is from the Douay–Rheims Bible, Challoner revision.


In the name of the Father, and of the Son, and of the Holy Spirit. Amen.

Heavenly Father, receive the day we have lived. As we listen to your word, help us turn toward you with honesty and hope. Through Christ our Lord. Amen.


When I called upon him, the God of my justice heard me: when I was in distress, thou hast enlarged me. Have mercy on me: and hear my prayer.


O ye sons of men, how long will you be dull of heart? why do you love vanity, and seek after lying?


Know ye also that the Lord hath made his holy one wonderful: the Lord will hear me when I shall cry unto him.


Be angry, and sin not: the things you say in your hearts, be sorry for them upon your beds.


Offer up the sacrifice of justice, and trust in the Lord: many say, Who sheweth us good things?


The light of thy countenance O Lord, is signed upon us: thou hast given gladness in my heart.


By the fruit of their corn, their wine and oil, they are multiplied.


In peace in the selfsame I will sleep, and I will rest:


For thou, O Lord, singularly hast settled me in hope.


Let us pray.

Heavenly Father, thank you for hearing us. Forgive our sins, care for the people we love, and sustain those who will keep watch through the night. Grant us peaceful rest, and help us begin tomorrow with love. Through Christ our Lord. Amen.
', bible_translation='Douay–Rheims, Challoner revision', scripture_reference='Psalm 4:2–10 (Douay–Rheims numbering)' WHERE id='scripture-evening-peace' AND transcript_en='' AND status='draft';
UPDATE sleep_stories SET transcript_en='Rest in Christ

Welcome to Sanctuary.

Tonight, we are listening to the Gospel according to Saint Matthew, chapter eleven, verses twenty-eight through thirty. We will hear the invitation of Jesus to those who labour and are burdened.

This reading is from the Douay–Rheims Bible, Challoner revision.


In the name of the Father, and of the Son, and of the Holy Spirit. Amen.

Lord Jesus, we bring you our weariness and the things we cannot put right on our own. Help us listen to your word and receive your gentle care. Amen.


Come to me, all you that labour, and are burdened, and I will refresh you.


Take up my yoke upon you, and learn of me, because I am meek, and humble of heart: and you shall find rest to your souls.


For my yoke is sweet and my burden light.


Let us pray.

Lord Jesus, thank you for inviting us to come to you. Teach us your gentleness. Help us carry what is ours to carry, and entrust to you what is beyond us. Be near to everyone who needs comfort tonight. You who live and reign forever and ever. Amen.
', bible_translation='Douay–Rheims, Challoner revision', scripture_reference='Matthew 11:28–30' WHERE id='scripture-rest-in-christ' AND transcript_en='' AND status='draft';
UPDATE sleep_stories SET status='coming_soon', updated_at=now() WHERE id IN ('sleep-peaceful-night','sleep-rest-in-hope','sleep-quiet-with-god','scripture-good-shepherd','scripture-evening-peace','scripture-rest-in-christ') AND status='draft' AND coalesce(audio_url,'')='' AND audio_media_id IS NULL AND cover_key<>'' AND transcript_en<>'';
