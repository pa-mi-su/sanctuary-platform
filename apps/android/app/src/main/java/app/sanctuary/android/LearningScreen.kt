package app.sanctuary.android

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.sanctuary.android.data.*
import app.sanctuary.android.ui.theme.*
import coil3.compose.AsyncImage

private data class LearningPath(val id: String, val title: String, val description: String)

private val learningPaths =
    listOf(
        LearningPath(
            "family",
            "Children & family",
            "Discover the faith together, one small adventure at a time.",
        ),
        LearningPath(
            "explore",
            "Exploring Catholicism",
            "A welcoming place to ask, discover, and begin.",
        ),
        LearningPath(
            "deepen",
            "Growing in my faith",
            "Find fresh meaning in Scripture and Catholic teaching.",
        ),
    )

@Composable
internal fun LearningScreen(
    vm: LearningViewModel,
    owner: String?,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var assessing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(owner) {
        chosen = null
        assessing = false
        vm.resetOwner(owner)
    }
    DisposableEffect(vm) { onDispose { vm.cancel() } }
    val back = {
        if (vm.active) vm.leaveActivity()
        else if (vm.profile.audience == null && chosen != null) {
            chosen = null
            assessing = false
        } else onBack()
    }
    BackHandler(onBack = back)
    val asset = vm.profile.audience ?: chosen ?: "hero"
    val pageKey =
        when {
            owner == null -> "members"
            vm.run != null -> "run:${vm.run!!.id}:${vm.questionIndex}"
            vm.lesson != null -> "reading:${vm.lesson!!.id}:${vm.readingStep}"
            vm.cards != null -> "cards:${vm.cardIndex}"
            vm.profile.audience == null -> "onboarding:$chosen"
            else -> "library"
        }
    val scroll = key(pageKey) { rememberScrollState() }
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        TextButton(
            onClick = back,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = SanctuaryHomeInk),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
            Spacer(Modifier.width(8.dp))
            Text(if (vm.active) "Learning library" else "Back")
        }
        if (owner == null) {
            LearningCover(
                "Learn Your Faith",
                "A little discovery. A deeper faith. A journey that grows with you.",
                "hero",
            )
            LearningHeading("Your next discovery starts here")
            LearningText(
                "Read a little, try a challenge, and remember what matters. Sign in or create your free Sanctuary account to begin.",
            )
            LearningFeatures()
            LearningPrimary("Sign in or create an account", false, onSignIn)
            LearningText("Your progress stays with your Sanctuary account.", muted = true)
            return@Column
        }
        if (!vm.owns(owner)) {
            CircularProgressIndicator(color = SanctuaryBlue)
            return@Column
        }
        vm.error?.let {
            LearningPanel {
                LearningHeading("Let’s try that again", small = true)
                LearningText(it)
                LearningPrimary("Try again", vm.busy) { vm.retry() }
            }
        }
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = SanctuaryBlue)
        AnimatedContent(
            targetState = pageKey,
            label = "Learning page",
            transitionSpec = {
                if (ValueAnimator.areAnimatorsEnabled())
                    fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                else EnterTransition.None togetherWith ExitTransition.None
            },
        ) { _ ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                when {
                    vm.profile.audience == null -> {
                        val path = learningPaths.find { it.id == chosen }
                        if (path == null) {
                            LearningHeading("Learn Your Faith", serif = true)
                            LearningHeading("Who are you learning with?", small = true)
                            LearningText(
                                "Choose your path. We’ll keep your place as you grow.",
                                muted = true,
                            )
                            learningPaths.forEach { item ->
                                Surface(
                                    Modifier.fillMaxWidth().clickable(
                                        enabled = !vm.busy,
                                        role = Role.Button,
                                    ) {
                                        chosen = item.id
                                        assessing = false
                                    },
                                    shape = RoundedCornerShape(22.dp),
                                    color = SanctuaryCard,
                                    border = BorderStroke(1.dp, SanctuaryCardBorder),
                                ) {
                                    Column {
                                        LearningArtwork(
                                            item.id,
                                            Modifier.fillMaxWidth().height(138.dp),
                                        )
                                        Column(
                                            Modifier.padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            LearningHeading(item.title, small = true)
                                            LearningText(item.description, muted = true)
                                        }
                                    }
                                }
                            }
                        } else {
                            LearningCover(path.title, path.description, path.id)
                            LearningHeading("Where would you like to start?", small = true)
                            LearningText(
                                "Find a comfortable starting point. You can change it anytime.",
                                muted = true,
                            )
                            LearningPrimary("Start with the basics", vm.busy) {
                                vm.choose(path.id, 1)
                            }
                            LearningSecondary(
                                "Help me find my level",
                                Icons.Filled.AutoAwesome,
                                vm.busy,
                            ) {
                                assessing = true
                            }
                            if (assessing) {
                                LearningText(
                                    "Choose what feels right. This is a starting recommendation, not a test.",
                                )
                                LearningSecondary(
                                    "I’m new or learning with a child",
                                    Icons.Filled.LooksOne,
                                    vm.busy,
                                ) {
                                    vm.choose(path.id, 1)
                                }
                                LearningSecondary(
                                    "I know some foundations",
                                    Icons.Filled.LooksTwo,
                                    vm.busy,
                                ) {
                                    vm.choose(path.id, 2)
                                }
                                LearningSecondary(
                                    "I’m ready to go deeper",
                                    Icons.Filled.Looks3,
                                    vm.busy,
                                ) {
                                    vm.choose(path.id, 3)
                                }
                            }
                            TextButton(
                                onClick = {
                                    chosen = null
                                    assessing = false
                                },
                            ) {
                                Text("Choose another path", color = SanctuaryBlue)
                            }
                        }
                    }
                    vm.run != null -> LearningPractice(vm, asset)
                    vm.lesson != null -> LearningReading(vm, asset)
                    vm.cards != null -> LearningFlashcards(vm, asset)
                    else -> {
                        LearningCover(
                            "Learn Your Faith",
                            learningPaths.find { it.id == vm.profile.audience }?.title
                                ?: "Your learning journey",
                            asset,
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Your journey",
                                modifier = Modifier.weight(1f).semantics { heading() },
                                style = MaterialTheme.typography.headlineSmall,
                                color = SanctuaryHomeInk,
                                fontWeight = FontWeight.Bold,
                            )
                            TextButton(
                                onClick = {
                                    chosen = null
                                    assessing = false
                                    vm.changePath()
                                },
                                enabled = !vm.busy,
                            ) {
                                Text("Change path", color = SanctuaryBlue)
                            }
                        }
                        if (vm.profile.audience == "family")
                            LearningText(
                                "A little time together can make a lasting difference. Explore with a parent or trusted adult.",
                                muted = true,
                            )
                        if (vm.daily?.questions?.size == 5) {
                            LearningText("Daily challenges reset at 00:00 UTC.", muted = true)
                            LearningPanel {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        LearningHeading("Daily challenge", small = true)
                                        LearningText(
                                            "Five questions. A fresh discovery.",
                                            muted = true,
                                        )
                                        LearningPrimary("Let’s begin", vm.busy) { vm.start(true) }
                                    }
                                    LearningArtwork(
                                        "explore",
                                        Modifier.width(88.dp)
                                            .height(112.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                    )
                                }
                            }
                        }
                        if (vm.library.isNotEmpty())
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.weight(1f)) {
                                    LearningSecondary(
                                        "Flashcards",
                                        Icons.Filled.Style,
                                        vm.busy,
                                    ) {
                                        vm.loadCards(false)
                                    }
                                }
                                Box(Modifier.weight(1f)) {
                                    LearningSecondary(
                                        "Review due cards",
                                        Icons.Filled.Refresh,
                                        vm.busy,
                                    ) {
                                        vm.loadCards(true)
                                    }
                                }
                            }
                        if (vm.library.isEmpty() && !vm.busy && vm.error == null)
                            LearningPanel {
                                LearningHeading("A new chapter is on its way", small = true)
                                LearningText(
                                    "We’re preparing the first lessons for this path. When they’re ready, this is where your discoveries will begin.",
                                    muted = true,
                                )
                                LearningFeatures()
                            }
                        vm.library.forEachIndexed { index, lesson ->
                            Surface(
                                Modifier.fillMaxWidth().clickable(
                                    enabled = !vm.busy,
                                    role = Role.Button,
                                ) {
                                    vm.openLesson(lesson.id)
                                },
                                shape = RoundedCornerShape(22.dp),
                                color = SanctuaryCard,
                                border = BorderStroke(1.dp, SanctuaryCardBorder),
                            ) {
                                Row(
                                    Modifier.padding(20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Icon(
                                        if (lesson.completed) Icons.Filled.Check
                                        else Icons.Filled.MenuBook,
                                        null,
                                        tint =
                                            if (lesson.completed) SanctuaryOnAccent
                                            else SanctuaryHomeInk,
                                        modifier =
                                            Modifier.size(48.dp)
                                                .background(
                                                    if (lesson.completed) SanctuaryBlue
                                                    else SanctuaryHomeSurfaceRaised,
                                                    CircleShape,
                                                )
                                                .padding(12.dp),
                                    )
                                    Column(
                                        Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        LearningText(
                                            "${lesson.unitTitle} · Chapter ${index+1}",
                                            muted = true,
                                        )
                                        LearningHeading(lesson.title, small = true)
                                        LearningText(lesson.summary, muted = true)
                                        Text(
                                            if (lesson.completed) "Explore again"
                                            else if (lesson.level == vm.profile.level)
                                                "A good place to start"
                                            else "Discover this lesson",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = SanctuaryBlue,
                                        )
                                    }
                                }
                            }
                        }
                        if (vm.nextCursor != null)
                            LearningSecondary("More lessons", Icons.Filled.ExpandMore, vm.busy) {
                                vm.loadLibrary(true)
                            }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LearningReading(vm: LearningViewModel, asset: String) {
    val lesson = vm.lesson ?: return
    LearningArtwork(asset, Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(22.dp)))
    LearningHeading(lesson.title, serif = true)
    LearningProgress(vm.readingStep + 1, vm.readingPages.size, "Your discovery")
    LearningPanel {
        LearningHeading(
            if (vm.readingStep == 0) "Let’s discover" else "Take a moment",
            small = true,
        )
        Text(
            vm.readingPages.getOrNull(vm.readingStep).orEmpty(),
            color = SanctuaryHomeInk,
            style = MaterialTheme.typography.titleLarge,
            fontFamily = FontFamily.Serif,
        )
    }
    if (vm.readingStep + 1 < vm.readingPages.size)
        LearningPrimary("Keep discovering", vm.busy) { vm.goToReadingPage(vm.readingStep + 1) }
    else LearningPrimary("Practice this lesson", vm.busy) { vm.start(false, lesson.id) }
    if (vm.readingStep > 0)
        LearningSecondary("Previous page", Icons.AutoMirrored.Filled.ArrowBack, vm.busy) {
            vm.goToReadingPage(vm.readingStep - 1)
        }
    LearningSources(lesson.sources)
}

@Composable
private fun LearningPractice(vm: LearningViewModel, asset: String) {
    val run = vm.run ?: return
    LearningProgress(
        run.answers.size,
        run.questions.size,
        if (run.mode == "daily") "Daily discovery" else "Let’s put it into practice",
    )
    val q = vm.current
    if (q != null) {
        LearningArtwork(
            asset,
            Modifier.fillMaxWidth().height(115.dp).clip(RoundedCornerShape(20.dp)),
        )
        LearningHeading(q.prompt, small = true)
        LearningText("Choose the answer that feels right. Every try helps you learn.", muted = true)
        q.options.forEachIndexed { index, option ->
            OutlinedButton(
                onClick = { vm.answer(index) },
                enabled = !vm.busy && vm.feedback == null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(18.dp),
                border =
                    BorderStroke(
                        if (vm.feedback?.selected == index) 2.dp else 1.dp,
                        SanctuaryCardBorder,
                    ),
                contentPadding = PaddingValues(18.dp),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = SanctuaryHomeInk,
                        disabledContentColor = SanctuaryHomeInk,
                        containerColor = SanctuaryCard,
                        disabledContainerColor = SanctuaryCard,
                    ),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        ('A' + index).toString(),
                        modifier =
                            Modifier.background(
                                    SanctuaryHomeSurfaceRaised,
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(8.dp),
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        option,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (vm.feedback?.correctOption == index)
                        Icon(Icons.Filled.CheckCircle, "Correct answer", tint = SanctuaryBlue)
                }
            }
        }
        AnimatedVisibility(
            visible = vm.feedback != null,
            enter = fadeIn(tween(200)) + expandVertically(),
            exit = fadeOut(),
        ) {
            vm.feedback?.let { f ->
                LearningPanel {
                    LearningHeading(
                        if (f.correct) "Beautifully done!" else "Here’s something to take with you",
                        small = true,
                    )
                    LearningText(f.explanation)
                    LearningSources(f.sources)
                    LearningPrimary(if (run.completed) "See results" else "Continue", vm.busy) {
                        vm.next()
                    }
                }
            }
        }
    } else {
        LearningCover(
            "Look how far you’ve come",
            "${run.score} of ${run.questions.size} answers discovered. Keep the curiosity going—every little step counts.",
            asset,
        )
        LearningHeading("A moment worth celebrating", small = true)
        LearningText(
            "Your progress is saved. Come back whenever you’re ready for your next discovery.",
        )
        LearningPrimary("Return to your path", vm.busy) { vm.leaveActivity() }
    }
}

@Composable
private fun LearningFlashcards(vm: LearningViewModel, asset: String) {
    LearningHeading("A little practice, a lasting memory", serif = true)
    val card = vm.card
    if (card != null) {
        LearningProgress(vm.cardIndex + 1, vm.cards?.size ?: 0, "Flashcards")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SanctuaryCard,
            border = BorderStroke(1.dp, SanctuaryCardBorder),
        ) {
            Column {
                LearningArtwork(asset, Modifier.fillMaxWidth().height(130.dp))
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    LearningText(
                        if (vm.revealed) "A discovery to remember" else "What do you think?",
                        muted = true,
                    )
                    AnimatedContent(
                        targetState = vm.revealed,
                        label = "Reveal answer",
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                    ) { revealed ->
                        LearningHeading(if (revealed) card.answer else card.prompt, serif = true)
                    }
                    if (vm.revealed) LearningText(card.explanation)
                    LearningSecondary(
                        if (vm.revealed) "Hide answer" else "Reveal answer",
                        Icons.Filled.Sync,
                        vm.busy,
                    ) {
                        vm.revealed = !vm.revealed
                    }
                }
            }
        }
        if (vm.revealed) {
            LearningHeading("How did that feel?", small = true)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) {
                    LearningSecondary(
                        "Review again",
                        Icons.Filled.Refresh,
                        vm.busy || vm.reviewPending,
                    ) {
                        vm.review(false)
                    }
                }
                Box(Modifier.weight(1f)) {
                    LearningPrimary("Got it", vm.busy || vm.reviewPending) { vm.review(true) }
                }
            }
            LearningSources(card.sources)
        }
    } else {
        LearningCover(
            "You’re all caught up",
            "A little rest is part of learning, too. Return to your path or come back for another discovery.",
            asset,
        )
        LearningPrimary("Return to your path", vm.busy) { vm.leaveActivity() }
    }
}

@Composable
internal fun LearningArtwork(asset: String, modifier: Modifier = Modifier) {
    AsyncImage(
        model = "file:///android_asset/learning/$asset.jpg",
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

@Composable
private fun LearningCover(title: String, subtitle: String, asset: String) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = SanctuaryCard,
        border = BorderStroke(1.dp, SanctuaryCardBorder),
    ) {
        Column {
            LearningArtwork(asset, Modifier.fillMaxWidth().height(200.dp))
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "SANCTUARY · ENGLISH",
                    style = MaterialTheme.typography.labelMedium,
                    color = SanctuaryHomeMuted,
                )
                LearningHeading(title, serif = true)
                LearningText(subtitle, muted = true)
            }
        }
    }
}

@Composable
private fun LearningHeading(value: String, small: Boolean = false, serif: Boolean = false) {
    Text(
        value,
        style =
            if (small) MaterialTheme.typography.titleLarge
            else MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold,
        fontFamily = if (serif) FontFamily.Serif else FontFamily.Default,
        color = SanctuaryHomeInk,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun LearningText(value: String, muted: Boolean = false) {
    Text(
        value,
        color = if (muted) SanctuaryHomeMuted else SanctuaryHomeInk,
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun LearningPrimary(title: String, disabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = !disabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = SanctuaryBlue,
                contentColor = SanctuaryOnAccent,
            ),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LearningSecondary(
    title: String,
    icon: ImageVector,
    disabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = !disabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, SanctuaryCardBorder),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = SanctuaryCard,
                contentColor = SanctuaryHomeInk,
            ),
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null)
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun LearningPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = SanctuaryCard,
        border = BorderStroke(1.dp, SanctuaryCardBorder),
    ) {
        Column(
            Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
private fun LearningProgress(current: Int, total: Int, label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, modifier = Modifier.weight(1f), color = SanctuaryHomeInk)
            Text("$current / ${total.coerceAtLeast(1)}", color = SanctuaryHomeMuted)
        }
        LinearProgressIndicator(
            progress = { current.toFloat() / total.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth(),
            color = SanctuaryBlue,
            trackColor = SanctuaryHomeSurfaceRaised,
        )
    }
}

@Composable
private fun LearningFeatures() {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        listOf(
                Triple(Icons.Filled.MenuBook, "Discover", "Short, illustrated lessons"),
                Triple(Icons.Filled.AutoAwesome, "Play", "Questions that help you grow"),
                Triple(Icons.Filled.Eco, "Remember", "Practice at your own pace"),
            )
            .forEach { (icon, title, subtitle) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(icon, null, tint = SanctuaryBlue)
                    Text(title, color = SanctuaryHomeInk, fontWeight = FontWeight.Bold)
                    Text(
                        subtitle,
                        color = SanctuaryHomeMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
    }
}

@Composable
private fun LearningSources(sources: List<LearningSource>) {
    var expanded by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(if (expanded) "Hide sources" else "Explore the sources", color = SanctuaryBlue)
    }
    if (expanded)
        sources.forEach { source ->
            if (source.url.startsWith("https://"))
                TextButton(
                    onClick = { runCatching { uri.openUri(source.url) } },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(source.title + " ↗", color = SanctuaryBlue)
                }
        }
}
