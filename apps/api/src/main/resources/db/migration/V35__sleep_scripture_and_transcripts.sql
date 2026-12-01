-- Additive catalog metadata. Existing clients continue receiving original stories by default.
ALTER TABLE sleep_stories
    ADD COLUMN kind TEXT NOT NULL DEFAULT 'story' CHECK (kind IN ('story', 'scripture')),
    ADD COLUMN scripture_reference TEXT NOT NULL DEFAULT '',
    ADD COLUMN bible_translation TEXT NOT NULL DEFAULT '',
    ADD COLUMN transcript_en TEXT NOT NULL DEFAULT '',
    ADD COLUMN transcript_es TEXT NOT NULL DEFAULT '',
    ADD COLUMN transcript_pl TEXT NOT NULL DEFAULT '',
    ADD CONSTRAINT sleep_scripture_published_source CHECK (
        status <> 'published' OR kind <> 'scripture' OR
        (btrim(scripture_reference) <> '' AND btrim(bible_translation) <> '')
    );
CREATE INDEX sleep_stories_kind_public_order ON sleep_stories(kind, status, sort_order, id);

-- Update only the untouched editorial placeholders. Never overwrite an editor's recording.
UPDATE sleep_stories SET slug='the-garden-after-evening-prayer', title_en='The Garden After Evening Prayer', title_es='', title_pl='', transcript_en='The Garden After Evening Prayer

Welcome to Sanctuary.

Tonight, our story takes us to a small monastery garden, where the work of the day is almost finished, and the evening light is resting on the stones.

You can listen from wherever you feel comfortable. There is nothing to remember, and nothing you need to finish. If your attention wanders, the garden will still be here. If you fall asleep before the story ends, you can simply let it continue without you.

For a little while, let the next task wait.

Let us begin in the name of the Father, and of the Son, and of the Holy Spirit. Amen.

Lord Jesus, be near to us in the quiet of this evening. Receive the day we have lived, with its joys and its unfinished things. Help us rest in your care. Amen.

Beyond the last houses of the village, a narrow path rises through a hillside of olive trees.

There is no hurry on this path.

The stones beneath your feet have been worn smooth by many ordinary journeys: a baker bringing bread, a neighbor carrying a basket of figs, the brothers returning from their work in the fields.

Now the path is empty, and the heat of the afternoon has begun to leave the earth.

At the top of the hill stands a monastery of pale stone. It is a modest place, with a low roof, a small chapel, and a wooden gate that opens into a garden.

The brothers have just finished evening prayer.

From an open chapel window comes the faint movement of someone putting a book back on a shelf. Then even that small sound is gone.

For a moment, you stand beside the gate.

The wood is warm where the sun has touched it. On either side, lavender leans toward the path, and a few pale blossoms grow between the stones.

The gate is already open.

Inside, Brother Thomas is setting a watering can beside a bed of young herbs.

He is an older man, with a broad straw hat hanging down his back and a little soil caught in the folds of his sleeves. There is nothing hurried in the way he moves.

When he notices you, he smiles.

"You have come at a good time," he says. "There is still a little light."

He gestures toward the garden, as though it is a room in which a place has already been prepared for you.

You step inside.

A path of pale gravel runs between four low beds. There are rosemary bushes, a row of climbing beans, and lettuces growing under a shelter of woven reeds. Near the far wall, an old fig tree spreads its branches over a stone bench.

At the center of the garden, water slips from a narrow spout into a shallow basin.

It makes a soft, steady sound.

Not a sound that asks for your attention.

Only a little water, moving at its own pace.

Brother Thomas lifts the watering can.

"I am finishing the younger plants," he says. "You are welcome to walk with me."

There is no need to answer quickly.

You follow him along the first bed, where the basil leaves are dark and broad. He tips the can close to the soil, and a thin stream disappears into the earth.

He waters slowly, allowing the ground to receive what he gives it before moving on.

The scent of the herbs rises in the cooling air.

Basil. Rosemary. A little mint.

Beside the bed, a clay pot holds a plant with only a few small leaves. Its stem is supported by a slender piece of wood.

Brother Thomas bends to check the tie around it.

"This one was planted late," he says. "It is taking its time."

He loosens the tie with his thumb, leaving room for the stem to grow.

Then he straightens and moves on.

He does not pull at the little plant. He does not compare it with the stronger ones beside it. He gives it water, makes a little space, and leaves it in the light that remains.

You stay there for another moment.

The small leaves move in the breeze.

Then you follow him.

Along the eastern wall, climbing roses have reached the top of a wooden frame. Most of the flowers have closed, but one pale rose is still open, its petals holding a little of the day''s warmth.

Beneath it sits a shallow basket.

Inside are a pair of gloves, some garden string, and a folded cloth.

Brother Thomas places his gloves in the basket and brushes a little soil from his hands.

"There will be more to do tomorrow," he says.

His voice is matter-of-fact, without disappointment.

Beyond the roses, a narrow strip of earth is waiting to be planted. A few weeds remain beside the wall. One of the wooden supports will need mending.

He has seen these things.

Still, he sets the basket down.

The garden is cared for, even with work left unfinished.

For a while, the two of you walk without speaking.

The path curves around the fig tree. Its leaves are large enough to shelter a bird, and the last light catches their edges, turning them briefly silver.

From here, you can see the monastery kitchen through an open door.

A loaf of bread rests beneath a linen cloth. Someone has left a bowl of pears on the table. A copper pot hangs from a hook beside the hearth.

Everything is simple, and everything has its place.

Brother Thomas pauses near a low stone wall.

On the other side, the hillside falls gently toward the village. Small houses gather around the church, and the fields beyond them are becoming the same soft color as the evening sky.

One window is lit.

Then another.

You cannot hear the people inside, but you can imagine their ordinary evenings: a cup being washed, a child being tucked into bed, a chair drawn close to an open window.

Many lives, held together in a place that looks so small from here.

Brother Thomas rests a hand on the wall.

"We remember the village at prayer," he says.

He looks toward the houses for a little while.

"We do not know everything each person carries. But we can ask God to be near to them."

The breeze moves through the olive trees below.

You think of someone you love.

Perhaps a face comes to mind easily. Perhaps there is only the quiet knowledge of someone far away.

There is no need to find a long prayer.

Lord, be near to them tonight.

The words are enough for this moment.

Brother Thomas lowers his hand from the wall, and the two of you return to the path.

Near the fountain, a small bird has come to drink.

You stop at a distance.

The bird stands on the edge of the basin, tilts its head, and takes a little water. Then it settles its feathers and drinks again.

No one disturbs it.

The garden seems to have room for this small pause, too.

At last, the bird lifts into the fig tree, where the leaves close around it.

The fountain goes on.

Water touches stone.

A few ripples widen across the basin.

They reach the edge and disappear.

Brother Thomas fills a shallow dish from the fountain and carries it to a sheltered place beneath the wall.

"For the creatures who come later," he says.

Then he puts the empty watering can beside the garden shed.

The shed is no more than a little wooden room with a roof of old tiles. Inside, a rake hangs beside a spade. Several clay pots stand upside down on a shelf.

He wipes the handle of the spade with the folded cloth.

It is a small act, done with care.

When he finishes, he hangs the cloth on its hook and draws the door almost closed.

Nothing is locked away with a heavy sound.

Nothing needs to be announced.

The tools are simply resting where they will be found tomorrow.

The light is softer now.

The gravel no longer shines. The roses have become pale shapes against the wall. Over the chapel roof, the sky is a quiet blue, and one early star is beginning to show.

Brother Thomas leads you to the bench beneath the fig tree.

"You may sit here," he says. "I will bring a little water."

The bench is smooth and broad. The stone holds a trace of warmth, though the air around you has begun to cool.

You sit beneath the leaves.

From this place, you can see almost the whole garden: the young herbs, the roses, the fountain, and the narrow bed waiting for another day.

Nothing about the garden has become perfect while you have been walking.

The late plant is still small.

The wooden support still needs mending.

There are still a few weeds beside the wall.

Yet there is beauty here, and room to rest.

Brother Thomas returns with a small pitcher and two cups. He sets them on the flat stone beside the bench and sits at the other end.

For a time, neither of you says anything.

The water in your cup is cool.

Above you, a fig leaf brushes another leaf.

From somewhere inside the monastery comes the quiet sound of a door being closed for the evening.

Brother Thomas looks toward the little bed of herbs.

"When I first began working here," he says, "I thought I should finish everything before I stopped."

He smiles a little at the memory.

"There was always one more thing."

He turns the cup slowly in his hands.

"I still try to do the work well. But at evening, I put down the tools. I thank God for what has grown. I ask forgiveness for what I have neglected. And I leave the garden in his care."

He says it simply.

Not as someone who has solved every difficulty, but as someone who has practiced a small kindness toward the end of each day.

The fountain continues its quiet work.

You notice how much of the garden is happening without anyone directing it.

The roots are reaching through the soil.

The earth is holding the water it has received.

The leaves are folding into shadow.

You do not have to watch each of these things for them to continue.

Above the far wall, the first star is clearer now.

Brother Thomas gathers the cups.

"I will leave you a little longer," he says.

He takes the pitcher and walks toward the kitchen door. At the threshold, he turns and gives a small nod.

Then he is inside.

You remain beneath the fig tree.

The bench is steady beneath you. The evening air moves gently through the branches. The garden has become a collection of quiet shapes, familiar enough now that you do not need to look closely to know what is there.

The lavender by the gate.

The young plant beside its slender support.

The basket beneath the roses.

The water waiting under the wall.

Each small thing has received a little care.

You can let your own day come to mind without searching through every part of it.

Perhaps there was a moment of kindness.

Perhaps there was something difficult.

Perhaps the day was ordinary, and you are simply tired.

You do not need to arrange it into a better story before bringing it to God.

Lord, this was my day.

Thank you for the good within it.

Forgive what needs your mercy.

Help me with what remains.

And stay with those I love.

There is no need to add anything else.

The prayer can rest where you have placed it.

Beyond the wall, another window in the village grows dark. A family has finished its evening. Somewhere, a lamp has been turned low.

The monastery garden is nearly still.

Even the breeze has become gentler.

The fig leaves move only now and then, and the fountain sounds a little farther away, though it has not changed its place.

You do not have to follow the sound.

You can let it be part of the quiet.

After a while, the kitchen door opens once more.

Brother Thomas steps into the garden with a small lantern. Its light is low and warm.

He sets it near the gate, where it makes a little circle on the path.

A way can be seen, without the whole garden needing to be bright.

He does not call to you.

There is no hurry to leave this place.

You may stay on the bench in the shelter of the tree. Or you may imagine following the lantern''s light through the open gate, toward a quiet room prepared for the night.

The garden will remain behind you, resting beneath the stars.

The tools are on their hooks.

The water has reached the roots.

The late little plant is held upright beside its support.

For tonight, the work can wait.

Let us pray.

Heavenly Father, thank you for the gift of this day.

Thank you for the care we received, including the care we did not notice.

Receive our unfinished work, our concerns, and the people we cannot hold close tonight.

Forgive us where we have fallen short, and teach us to begin again with love.

Be near to those who are lonely, those who are ill, and those who will keep watch while others sleep.

Give us rest, and help us trust you with the hours ahead.

Through Jesus Christ, our Lord. Amen.

The lantern rests beside the gate.

The fountain moves gently in the dark.

Above the little monastery, the stars are gathering.

And the garden is quiet.
', updated_at=now() WHERE id='sleep-peaceful-night' AND status='draft' AND coalesce(audio_url,'')='' AND coalesce(image_url,'')='';
UPDATE sleep_stories SET slug='the-lantern-keeper-of-galilee', title_en='The Lantern Keeper of Galilee', title_es='', title_pl='', transcript_en='The Lantern Keeper of Galilee

Welcome to Sanctuary.

Tonight, our story takes us to an imagined village beside the Sea of Galilee. It is a quiet story about a fisherman, an evening walk, and the small lamps that help people find their way home.

You can listen without trying to remember the path. There is nothing you need to solve, and no part of the story you must stay awake to hear.

Let yourself settle wherever you are comfortable.

The day has asked many things of you. For these next few moments, you can simply listen.

Let us begin in the name of the Father, and of the Son, and of the Holy Spirit. Amen.

Lord Jesus, you knew the shores of Galilee, the work of fishermen, and the quiet of prayer. Be near to us tonight. Help us place this day in your hands and receive the rest we need. Amen.

The last light of the afternoon lies across the water.

Near the shore, it is pale gold. Farther out, where the lake reaches toward the hills, it deepens into a soft blue.

A few fishing boats rest on the stones above the waterline. Their wooden sides are still warm from the sun. Ropes lie in loose coils, and a sail has been folded carefully beneath a bench.

The village is finishing its work.

Someone carries an empty basket toward a doorway. A woman shakes a cloth outside her house and folds it over her arm. Near the well, two neighbors exchange a few quiet words before going their separate ways.

You stand beside a narrow boat, listening to water move between the stones.

An older fisherman is sitting nearby, working a length of cord through the edge of a net.

His name is Nathan.

The net rests across his knees. His fingers move slowly and surely, finding a loose place and bringing it together.

He notices you and lifts his head.

"There will be enough light for another walk," he says.

Beside him sits a small wooden tray. On it are a clay oil lamp, a narrow flask, and a little bundle of clean wicks.

Nathan follows your glance.

"Some of the lamps along the lane need tending," he explains. "I look after them in the evening."

He draws the cord through one final loop and lays the net on the boat.

A small section remains unmended.

He touches it once, as though making a quiet note for tomorrow, and stands.

You walk beside him toward the first houses.

The lane is narrow enough that you could touch the walls on either side if you stretched out your arms. The stones hold the warmth of the day. Here and there, the plaster has been repaired in a lighter shade, leaving soft patches on the walls.

At the first doorway, a little shelf has been built into the stone.

On the shelf sits an unlit lamp.

Nathan places his tray on a low wall and lifts the lamp carefully. He checks the oil, adds a little from his flask, and adjusts the wick.

He lights it from the lamp he carries.

For a moment, his hand shelters the flame.

Then he steps back.

The light reaches the threshold, a wooden door, and three worn steps leading down to the lane.

It does not light the whole village.

It makes this small place easier to see.

Nathan replaces the lamp on its shelf.

"That is enough for these steps," he says.

You move on together.

Through an open doorway comes the smell of bread. Inside, a woman is taking flat loaves from a warm stone surface and stacking them beneath a cloth.

She looks up when Nathan passes.

"A peaceful evening to you," she says.

"And to your house," he answers.

She places a small piece of bread in his hand. He thanks her, breaks it, and offers you half.

You eat as you walk.

The bread is simple and still a little warm.

Beyond the houses, the lane opens into a small courtyard. A fig tree grows at its center, surrounded by a low circle of stones.

Under the tree, a child is gathering wooden pieces into a basket. A small figure with crooked legs has been left on the ground.

The child notices it, picks it up, and settles it beside the others.

An older woman waits at the doorway.

There is no calling across the courtyard, no hurried search for something lost. The basket is gathered, the child takes her hand, and the two of them go inside.

Nathan tends the lamp beside their door.

The clay is darkened around the wick. He wipes the edge with a cloth and sets it straight.

The flame steadies.

For a while, you watch the leaves above it.

A little of the lamplight reaches the lowest branch. The rest of the tree belongs to the evening.

At the far side of the courtyard, a passage leads back toward the shore.

Nathan takes that way.

The sound of the village softens behind you, and the water becomes clearer. Little waves reach the stones, withdraw, and return.

The same movement, again and again.

Near the landing place, an overturned boat rests on two wooden supports. Beneath it, protected from the weather, are a few spare planks and a folded length of cloth.

Nathan pauses to draw the cloth more securely over the wood.

"A neighbor will use these tomorrow," he says.

He places a smooth stone on the corner to hold it in place.

It is a small thing, finished in a few moments.

Then he stands beside you, facing the lake.

The hills across the water have become quiet shapes. Their edges are still visible, but the paths that cross them can no longer be seen.

A bird moves low above the surface and disappears into the reeds.

Nathan says nothing for a little while.

There is room here to look without naming everything you see.

The lake is wide.

The shore beneath your feet is steady.

Beside you, the lamp gives a small, warm light.

When Nathan speaks, his voice is gentle.

"I have spent many mornings on this water," he says. "Sometimes I have come home with enough to share. Sometimes with very little."

He turns the handle of the tray in his hand.

"At evening, the nets are brought ashore either way."

He looks toward the boats.

You think of the work you have carried through your own day.

Some things may have gone well. Some may have asked more of you than you expected. There may be questions for which you do not yet have an answer.

For now, you do not have to follow each one.

You are standing at the edge of the water, and the evening is moving gently around you.

Nathan walks toward a small shelter near the landing place.

A lamp hangs inside, where a traveler arriving after dark could see the rope tied to the post and the dry path leading toward the houses.

He reaches up and lowers it.

There is a little oil left. He adds enough for the evening, then checks that the wick is clean.

You watch the familiar movements of his hands.

Lift the lamp.

Set it down.

Pour a little oil.

Make room for the flame.

Nothing happens quickly, but nothing is delayed.

When he returns the lamp to its hook, the shelter takes on a gentle shape: the beam above, the post beside the water, the folded mat on a bench.

You can imagine someone arriving here after a long journey and recognizing a place to sit.

Nathan steps away.

The lamp remains.

The next stretch of the lane follows the shore beneath a line of tamarisk trees. Their fine branches stir in the breeze, making a soft sound above your head.

A few reeds lean over the water.

Among them, a pale feather has caught on a stem. It moves a little with each ripple, then settles back.

You find your steps becoming easier.

There is no need to reach the end of the lane before the light changes.

The lamps are carried one at a time.

The houses are visited one at a time.

And the lake does not ask you to walk any faster.

At a low wall beside the path, Nathan stops to rest.

He sets the tray on the stone and sits, leaving room beside him.

Across the water, the first evening star is visible.

For a while, the two of you watch it.

Then Nathan looks down the shore toward the lights of the village.

"My father used to bring me here," he says. "When I was small, I wanted him to tell me how far the water went."

A smile touches his face.

"He would point out the next hill. Then the hill beyond it. I always wanted one more answer."

He rests his hands on his knees.

"Now I am content to sit here for a little while."

The breeze passes through the trees.

The lamp between you burns quietly.

You do not have to decide what the whole night will hold. There is only this part of it: a place beside the shore, the warmth of a small light, and the sound of water finding the stones.

Perhaps someone you love comes to mind.

Someone close by, or someone you cannot reach tonight.

You can remember them here, without finding all the right words.

Lord Jesus, be near to them.

Stay with them in their joy, their weariness, and their need.

Help me love them in the ways that are mine to give.

The prayer is quiet enough to belong beside the water.

Nathan rises after a time.

There are only two lamps left to tend.

You walk back toward the village by a path that climbs a little above the shore. From here, you can see the lamps already burning along the lane.

They are far enough apart that darkness rests between them.

Yet each shows a doorway, a turning, or a place where the stones are uneven.

Together, they make a familiar way home.

At the next house, Nathan finds a lamp already lit.

A neighbor has tended it before him.

He pauses, smiles, and continues.

He does not need to be the one who has cared for every light.

At the last turning, an elderly man sits near his doorway with a small cup in his hands. A woolen cloth is folded over his shoulders.

Nathan greets him quietly.

They speak for a few moments about an ordinary thing: a repaired basket, a visitor expected tomorrow, the mildness of the evening.

You wait near the wall, where a little rosemary grows in a clay pot.

Its scent rises when the breeze moves through it.

The old man lifts his cup in farewell, and Nathan gives a small nod.

The final lamp is on a shelf beside a gate.

Nathan fills it carefully.

This time, you watch from a little farther away.

The light falls across his hands, the narrow flask, and the worn surface of the clay. Beyond that circle, the lane is soft and dark.

He sets the wick and shelters the flame.

Then his hands fall away.

The work is finished for tonight.

You return to the shore together.

The boats are where you left them. The folded sail lies beneath the bench. The unfinished net is resting in the boat.

Nathan puts the oil flask and spare wicks into a wooden box.

He folds the cleaning cloth and lays it on top.

Then he closes the lid.

The lamp he has carried remains on the tray, a small light beside the water.

"You may rest here awhile," he says.

He gestures toward a bench against the wall of his house. A cushion has been placed at one end, and the stone behind it still holds a little warmth.

You sit.

From here, the village seems quieter than before. A few windows are dark. A doorway closes gently. Farther up the lane, a lamp shines beneath the fig tree.

Nathan carries his tray inside.

Before closing his door, he looks back toward you and the lake.

"May God give you a peaceful night," he says.

Then he is gone, and the shore is still.

The water reaches the stones.

It withdraws.

It returns.

You do not need to count the waves or follow their rhythm.

You can let them come and go without your help.

The work of this day is behind you now.

What needs your attention tomorrow can wait for tomorrow''s light.

For this moment, you can bring the day to God as simply as Nathan placed the tools in their box.

The work you finished.

The work you could not finish.

The words you are grateful for, and the words you wish you could begin again.

All of it can be held in prayer.

Let us pray.

Lord Jesus Christ, thank you for staying near to us through the ordinary hours of our lives.

Thank you for the people whose quiet care has helped us find our way.

Receive the work of this day. Forgive our failures, and help us repair what we can when morning comes.

Be with those who are traveling, those who are alone, and those whose work continues through the night.

Watch over the people we love, especially those we cannot be beside.

Give us rest in your care.

You who live and reign forever and ever. Amen.

The lamps are burning along the lane.

The net is resting in the boat.

Above the hills, the sky is deep and full of stars.

And beside the quiet shore, the water comes and goes.
', updated_at=now() WHERE id='sleep-rest-in-hope' AND status='draft' AND coalesce(audio_url,'')='' AND coalesce(image_url,'')='';
UPDATE sleep_stories SET slug='a-room-in-bethlehem', title_en='A Room in Bethlehem', title_es='', title_pl='', transcript_en='A Room in Bethlehem

Welcome to Sanctuary.

Tonight, our story takes us to an imagined household in Bethlehem, where a simple room is being prepared for travelers.

The people and events in this story are fictional. It is a quiet reflection on hospitality, inspired by the Christian invitation to welcome others and make room for Christ.

There is nothing you need to remember as you listen. You can let the details come and go, like the light from a lamp moving gently across a wall.

Settle wherever you are comfortable.

For a little while, the next thing can wait.

Let us begin in the name of the Father, and of the Son, and of the Holy Spirit. Amen.

Heavenly Father, thank you for the shelter and care we have received today. Be near to those who need a place of welcome tonight. Quiet our hearts, and help us rest in your love. Through Christ our Lord. Amen.

On a small hillside in Bethlehem, evening is gathering around a stone house.

The house stands a little apart from the busiest lane. A low wall surrounds its courtyard, and an old olive tree grows beside the gate.

Its branches reach over the wall, casting soft shadows across the entrance.

From the courtyard, you can see the roofs of neighboring houses descending along the hillside. Beyond them are fields, paths, and the dim outlines of more distant hills.

The day''s warmth is still in the stones.

Inside the house, someone is making bread.

You hear the soft movement of hands against a wooden board, followed by the quiet brush of flour being gathered from its edges.

A woman named Miriam comes to the doorway.

A little flour rests on one sleeve. Her hair is covered with a plain linen cloth, and she dries her hands before greeting you.

"Come in," she says. "We are preparing the room before the light goes."

There is no urgency in her voice.

The door is already open, and she steps aside to give you room.

You enter a broad, simple room where a low table stands near the hearth. A bowl of dough is covered with a cloth. A shelf holds a few cups, a pitcher, and a small jar of oil.

Nothing here is arranged for display.

The things in the room have been used, washed, repaired, and used again.

Beside the doorway stands a pair of sandals with carefully mended straps. On a peg above them hangs a woven bag, softened by many journeys.

Miriam notices you looking around.

"The guest room is just beyond the courtyard," she says.

She lifts a small basket from the table. Inside are folded linens, a clean cloth, and a lamp.

You follow her outside.

The courtyard is sheltered from the breeze. Along one wall, rosemary grows beside a few clay pots. A narrow shelf holds a shallow bowl where birds have been drinking during the day.

At the far side is a little room with a wooden door.

Miriam opens it, then waits for your eyes to adjust.

The room is plain and cool.

There is a low sleeping place against the wall, a wooden stool, and a small alcove where a lamp can stand. A narrow window looks toward the olive tree.

On the floor, a woven mat has been rolled neatly to one side.

A square of evening light rests on the wall.

Miriam sets down the basket.

"First, a little fresh air," she says.

She opens the window wider.

The scent of the olive tree comes into the room, faint and green, carrying the last warmth of the hillside.

You stand quietly while she lifts the mat and shakes it outside the doorway.

A few grains of dust fall into the courtyard.

She brings it back and lays it flat, smoothing one corner with her hand.

The movement is familiar to her. She does not need to think about each part of it.

Next, she takes a folded sheet from the basket.

You hold one end while she opens the other.

For a moment, the linen hangs between you, pale in the dim room. Then it settles across the sleeping place.

Together, you smooth it toward the edges.

There is a small repair near one corner: a careful line of stitches, close and even.

Miriam touches the place lightly as she folds it under.

"This cloth has welcomed many people," she says.

She adjusts the edge, and the stitches disappear from view.

Over the sheet, she lays a light covering. A heavier woolen blanket goes at the foot, folded so it can be reached during the night.

She does not know whether the travelers will be warm or cold.

She leaves them a choice.

The pillow is last.

She shakes it once, settles it near the wall, and steps back.

The room already feels different.

It is still a small room, with worn plaster and a narrow window. But someone has thought about the person who will sleep here.

Someone has made space for their weariness.

Outside, a man is crossing the courtyard with a pitcher.

His name is Eli. He sets the pitcher near the door and carries a small basin into the room.

"Fresh water," he says.

He places it on the stool and checks that the stool stands level on the stone floor.

One leg shifts slightly.

He bends, finds a flat piece of wood, and slides it beneath the edge.

The stool becomes steady.

He tests it once more, then leaves it alone.

Beside the basin, Miriam places the clean cloth from the basket.

You imagine someone arriving with dusty hands, finding water ready without having to ask.

It is an ordinary kindness.

The room seems to hold it quietly.

Eli carries the pitcher back into the courtyard, and Miriam gathers the empty basket.

"The bread will be ready soon," she says.

You follow her toward the house.

Above the courtyard, the sky has softened. The blue is fading near the horizon, and the olive leaves are darker now, their silvery undersides appearing whenever the breeze turns them.

Near the gate, a neighbor pauses to greet Eli.

They speak in low voices about a stretch of road beyond the village. One has been that way recently. The other is glad to hear the path is clear.

Their conversation has the ease of people who have known each other for a long time.

They do not need to fill every silence.

Miriam returns to the hearth.

She lifts the cloth from the dough, places a little flour on the board, and begins shaping the last small loaf.

You sit on a bench near the wall.

The room is warm enough to be comfortable, and the open doorway lets in a gentle breath of evening air.

Beside the hearth, bread is cooling beneath another cloth.

You can smell it now: warm grain, a little smoke, the simple sweetness of a finished loaf.

Miriam places two pieces on a small plate and brings them to the bench.

"There is enough," she says.

She offers you one, then sits nearby.

For a while, you eat in silence.

There is nothing elaborate about the meal. Bread, a few olives, and water poured into a plain cup.

Yet you notice how easy it is to receive what has been offered without needing to improve it.

The cup fits into your hand.

The bench holds you steadily.

The evening is here, whether or not every task is finished.

From the courtyard comes the soft sound of Eli brushing the entrance with a short broom.

He makes a few slow passes across the stone, gathering the day''s dust into a small pile.

Then he puts the broom beside the wall.

Miriam watches him through the doorway.

"Travelers do not usually need very much at first," she says.

She folds her hands in her lap.

"Water. Somewhere to set down what they are carrying. A little food. Time to sit before anyone asks them to tell their whole journey."

Her words linger without needing an answer.

You think about the different ways people arrive at the end of a day.

Some arrive tired from work.

Some arrive with good news they have not yet found the words to share.

Some carry a disappointment quietly, hoping for a familiar place where they do not need to explain it straight away.

And sometimes you are the one who needs that place.

For a few moments, you can imagine being welcomed as simply as this.

A door opened.

A cup of water.

A place to rest.

No need to have the right words before you are allowed to sit down.

Miriam rises and takes the small plate back to the table.

The bread for the guests is ready now.

She wraps it in a clean cloth and places it in the basket, beside a little bowl of olives.

Eli returns with a lamp that has been filled and trimmed.

He sets it on the table while Miriam checks the basket.

For a moment, the three of you stand in the warm room, looking at these few things.

Bread.

Water.

A lamp.

The simple belongings of an ordinary evening.

Then Eli lifts the lamp, and you walk together across the courtyard.

The light moves over the stone as he walks. It reaches the rosemary, the edge of the basin, and the lower branches of the olive tree.

In the guest room, he places it in the alcove.

Miriam sets the basket on the stool, a little apart from the water, leaving enough room for both.

You stand near the doorway.

The light is soft, but you can see everything that is needed: the folded blanket, the pillow, the clean cloth, the place where a traveler might leave a bag.

The room has no special ornament.

Its welcome is in the way things have been made ready.

Miriam notices a small unevenness in the sheet.

She begins to reach toward it, then smiles and lets her hand fall.

"That will do," she says.

Not carelessly.

With the quiet satisfaction of someone who has given what she can.

Outside, Eli draws a little bench beneath the olive tree.

He invites you to sit while the evening settles.

Miriam returns to the kitchen, where the hearth needs one last look before night. Eli goes to place a jug near the gate.

You are alone for a little while, though the house is close and the door remains open.

From the bench, you can see into the guest room.

The lamp stands in its alcove.

A corner of the covering catches the light.

The rest of the room is waiting without impatience.

You do not know the travelers who will come.

You do not know the roads behind them, what they have hoped for, or how long it has been since they slept somewhere familiar.

You can wish them peace without knowing their whole story.

Lord, bless those who are making a journey tonight.

Help them find kindness along the way.

Be near to those who have no safe place to rest, and guide us in offering the help we can.

The olive branches move above you.

A leaf turns in the lantern light, then settles back into shadow.

You think of the welcome of Christ: his patience with those who came to him, his attention to people others passed by, his invitation to bring him the burdens they carried.

Perhaps there is something in your own day you have been holding tightly.

You do not have to push it away.

For this moment, you can name it quietly before God, or let it remain a prayer without words.

There is room for it in his care.

The house has become still.

Miriam has finished at the hearth. Eli has washed the last cup. A folded cloth rests on the table, and the little broom is back beside the wall.

They come into the courtyard together.

For a few moments, no one speaks.

The first stars are visible above the roof.

Then Miriam looks toward the guest room and says, "It is ready."

Eli nods.

That is all.

They have made room, and the evening does not ask them to do the travelers'' resting for them.

A little later, there are gentle footsteps in the lane.

Eli goes to the gate.

You hear a greeting, a quiet reply, and the small sound of a bag being set down.

The travelers have arrived.

You do not need to follow them inside.

You can remain beneath the olive tree while Miriam shows them where the water is and places the bread within reach.

Their voices are low.

A cup is lifted.

Someone gives thanks.

Then the room grows quiet.

The house has received its guests.

From where you sit, the courtyard seems a little more sheltered than before. The olive tree moves softly above the wall. The lamp near the gate gives a warm circle of light.

There is no more preparation to watch.

You may imagine a resting place of your own now: a clean pillow, a soft covering, a room where the day can come to an end.

You do not have to earn that moment by finishing everything you began.

You can be tired.

You can need kindness.

You can place your unfinished day before God.

Let us pray.

Heavenly Father, thank you for the people who have made room for us.

Thank you for shelter, for food, for friendship, and for the small kindnesses that have sustained us.

Forgive the times we have failed to notice another person''s need.

Help us welcome Christ in our neighbors and offer generously what we have to give.

Be near to those without a home, those far from familiar places, and those who feel forgotten tonight.

Hold the people we love in your care.

Grant us a peaceful rest, and renew our hearts for the morning.

Through Jesus Christ, our Lord. Amen.

The bread is beneath its cloth.

The water is beside the bed.

The lamp is low in the alcove.

Beyond the little house in Bethlehem, the hillside is quiet beneath the stars.
', updated_at=now() WHERE id='sleep-quiet-with-god' AND status='draft' AND coalesce(audio_url,'')='' AND coalesce(image_url,'')='';

-- References only, with no invented Scripture, translation attribution, or recordings.
INSERT INTO sleep_stories(id, slug, title_en, kind, scripture_reference, sort_order) VALUES
('scripture-good-shepherd', 'the-good-shepherd', 'The Good Shepherd', 'scripture', 'Psalm 23', 0),
('scripture-evening-peace', 'an-evening-prayer-of-trust', 'An Evening Prayer of Trust', 'scripture', 'Psalm 4', 1),
('scripture-rest-in-christ', 'rest-in-christ', 'Rest in Christ', 'scripture', 'Matthew 11:28–30', 2);
