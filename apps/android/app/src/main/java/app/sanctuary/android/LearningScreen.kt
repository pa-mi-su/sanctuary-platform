package app.sanctuary.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sanctuary.android.data.*
import app.sanctuary.android.ui.theme.*

@Composable
internal fun LearningScreen(
    vm: LearningViewModel,
    owner: String?,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var assessing by rememberSaveable { mutableStateOf(false) }
    val paths =
        listOf(
            Triple("family", "Children & family", "Short lessons to explore together."),
            Triple(
                "explore",
                "Exploring Catholicism",
                "A welcoming introduction for teens and adults.",
            ),
            Triple(
                "deepen",
                "Growing in my faith",
                "Go deeper into Scripture and Catholic teaching.",
            ),
        )
    LaunchedEffect(owner) { vm.resetOwner(owner) }
    DisposableEffect(vm) { onDispose { vm.cancel() } }
    val back = { if (vm.active) vm.leaveActivity() else onBack() }
    BackHandler(onBack = back)
    val pageKey =
        when {
            vm.run != null -> "run:${vm.run!!.id}:${vm.questionIndex}"
            vm.lesson != null -> "lesson:${vm.lesson!!.id}"
            vm.cards != null -> "cards:${vm.cardIndex}"
            vm.profile.audience == null -> "onboarding"
            else -> "library"
        }
    val scroll = key(pageKey) { rememberScrollState() }
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        LearningAction(if (vm.active) "← Learning library" else "← Back", false, back)
        Text(
            "SANCTUARY · ENGLISH",
            color = SanctuaryHomeMuted,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            "Learn Your Faith",
            color = SanctuaryHomeInk,
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text("Small lessons. Lasting understanding.", color = SanctuaryHomeInk)
        vm.error?.let {
            Text(it, color = SanctuaryError)
            LearningAction("Try again", vm.busy) { vm.retry() }
        }
        if (vm.busy || !vm.owns(owner)) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!vm.owns(owner)) return@Column
        if (vm.profile.audience == null) {
            Text(
                "Who are you learning with?",
                style = MaterialTheme.typography.headlineSmall,
                color = SanctuaryHomeInk,
            )
            Text("You can change paths later without losing progress.", color = SanctuaryHomeMuted)
            paths.forEach { path ->
                LearningCardPanel {
                    LearningAction(path.second, vm.busy) {
                        chosen = path.first
                        assessing = false
                    }
                    Text(path.third, color = SanctuaryHomeInk)
                }
            }
            chosen?.let { audience ->
                Text(
                    "Where would you like to start?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = SanctuaryHomeInk,
                )
                LearningAction("Start with the basics", vm.busy) { vm.choose(audience, 1) }
                LearningAction("Help me find my level", vm.busy) { assessing = true }
                if (assessing) {
                    Text(
                        "Which feels closest? This is a starting recommendation, not a test.",
                        color = SanctuaryHomeMuted,
                    )
                    LearningAction("I’m new or learning with a child", vm.busy) {
                        vm.choose(audience, 1)
                    }
                    LearningAction("I know some foundations", vm.busy) { vm.choose(audience, 2) }
                    LearningAction("I’m ready to go deeper", vm.busy) { vm.choose(audience, 3) }
                }
            }
        } else if (vm.run != null) {
            val run = vm.run!!
            val question = vm.current
            val feedback = vm.feedback
            Text(
                "${if(run.mode=="daily")"Daily challenge" else "Lesson practice"} · ${run.answers.size} / ${run.questions.size}",
                color = SanctuaryHomeMuted,
            )
            LinearProgressIndicator(
                progress = { run.answers.size.toFloat() / run.questions.size.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (question != null) {
                Text(
                    question.prompt,
                    style = MaterialTheme.typography.headlineSmall,
                    color = SanctuaryHomeInk,
                )
                question.options.forEachIndexed { index, option ->
                    LearningAction(option, vm.busy || feedback != null) { vm.answer(index) }
                }
                feedback?.let { f ->
                    LearningCardPanel {
                        Text(
                            if (f.correct) "That’s right" else "Let’s learn this together",
                            style = MaterialTheme.typography.titleLarge,
                            color = SanctuaryHomeInk,
                        )
                        Text(
                            question.options.getOrElse(f.correctOption) { "" },
                            color = SanctuaryHomeInk,
                        )
                        Text(f.explanation, color = SanctuaryHomeInk)
                        LearningSources(f.sources)
                        LearningAction(if (run.completed) "See results" else "Continue", vm.busy) {
                            vm.next()
                        }
                    }
                }
            } else {
                Text(
                    "Well done—you finished!",
                    style = MaterialTheme.typography.headlineSmall,
                    color = SanctuaryHomeInk,
                )
                Text(
                    "${run.score} of ${run.questions.size} correct. Every answer is an opportunity to learn.",
                    color = SanctuaryHomeInk,
                )
                LearningAction("Return to your path", vm.busy) { vm.leaveActivity() }
            }
        } else if (vm.lesson != null) {
            val lesson = vm.lesson!!
            Text(
                lesson.title,
                style = MaterialTheme.typography.headlineSmall,
                color = SanctuaryHomeInk,
            )
            Text(lesson.reading, color = SanctuaryHomeInk)
            LearningSources(lesson.sources)
            LearningAction("Practice this lesson", vm.busy) {
                if (vm.signedIn) vm.start(false, lesson.id) else onSignIn()
            }
        } else if (vm.cards != null) {
            Text(
                "Flashcards",
                style = MaterialTheme.typography.headlineSmall,
                color = SanctuaryHomeInk,
            )
            val card = vm.card
            if (card != null) {
                LearningCardPanel {
                    Text("${vm.cardIndex+1} / ${vm.cards!!.size}", color = SanctuaryHomeMuted)
                    Text(
                        card.prompt,
                        style = MaterialTheme.typography.titleLarge,
                        color = SanctuaryHomeInk,
                    )
                    LearningAction(if (vm.revealed) "Hide answer" else "Reveal answer", vm.busy) {
                        vm.revealed = !vm.revealed
                    }
                    if (vm.revealed) {
                        Text(
                            card.answer,
                            style = MaterialTheme.typography.titleMedium,
                            color = SanctuaryHomeInk,
                        )
                        Text(card.explanation, color = SanctuaryHomeInk)
                        LearningSources(card.sources)
                        LearningAction("Review again", vm.busy || vm.reviewPending) {
                            vm.review(false)
                        }
                        LearningAction("Got it", vm.busy || vm.reviewPending) { vm.review(true) }
                    }
                }
            } else Text("No cards are ready here yet.", color = SanctuaryHomeInk)
            if (!vm.signedIn) {
                Text(
                    "Practice freely. Sign in to save review progress across devices.",
                    color = SanctuaryHomeMuted,
                )
                LearningAction("Sign in", vm.busy, onSignIn)
            }
        } else {
            Text(
                paths.find { it.first == vm.profile.audience }?.second ?: "Your learning path",
                style = MaterialTheme.typography.headlineSmall,
                color = SanctuaryHomeInk,
            )
            LearningAction("Change path or level", vm.busy) {
                chosen = vm.profile.audience
                vm.changePath()
                assessing = false
            }
            if (vm.profile.audience == "family")
                Text(
                    "Learn together with a parent or trusted adult. Progress belongs to this account; no child profile is needed.",
                    color = SanctuaryHomeMuted,
                )
            LearningCardPanel {
                Text(
                    "Daily challenge",
                    style = MaterialTheme.typography.titleLarge,
                    color = SanctuaryHomeInk,
                )
                Text(
                    if (vm.daily?.questions?.size == 5) "Five questions to learn together"
                    else "Today’s challenge hasn’t been published yet.",
                    color = SanctuaryHomeInk,
                )
                Text("Resets at midnight UTC", color = SanctuaryHomeMuted)
                LearningAction("Start daily challenge", vm.busy || vm.daily?.questions?.size != 5) {
                    if (vm.signedIn) vm.start(true) else onSignIn()
                }
            }
            LearningAction("Flashcards — explore and remember", vm.busy) { vm.loadCards(false) }
            LearningAction("Review due cards", vm.busy || !vm.signedIn) { vm.loadCards(true) }
            Text(
                "Your learning path",
                style = MaterialTheme.typography.headlineSmall,
                color = SanctuaryHomeInk,
            )
            Text(
                "Your selected level highlights a starting point. All lessons remain available.",
                color = SanctuaryHomeMuted,
            )
            if (vm.library.isEmpty() && !vm.busy && vm.error == null)
                Text(
                    "Reviewed lessons are being prepared for this path. Please check back soon.",
                    color = SanctuaryHomeInk,
                )
            vm.library.forEach { lesson ->
                LearningCardPanel {
                    Text(
                        "${lesson.unitTitle} · Level ${lesson.level}" +
                            if (lesson.level == vm.profile.level) " · Recommended" else "",
                        color = SanctuaryHomeMuted,
                    )
                    LearningAction((if (lesson.completed) "✓ " else "") + lesson.title, vm.busy) {
                        vm.openLesson(lesson.id)
                    }
                    Text(lesson.summary, color = SanctuaryHomeInk)
                }
            }
            if (vm.nextCursor != null)
                LearningAction("More lessons", vm.busy) { vm.loadLibrary(true) }
            if (!vm.signedIn) LearningAction("Sign in to save progress", vm.busy, onSignIn)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LearningAction(title: String, disabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = !disabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = SanctuaryHomeInk),
    ) {
        Text(title)
    }
}

@Composable
private fun LearningCardPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = SanctuaryCard) {
        Column(
            Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun LearningSources(sources: List<LearningSource>) {
    val uri = LocalUriHandler.current
    sources.forEach { source ->
        if (source.url.startsWith("https://"))
            TextButton(
                onClick = { runCatching { uri.openUri(source.url) } },
                modifier = Modifier.heightIn(min = 44.dp),
            ) {
                Text(source.title + " ↗", color = SanctuaryBlue)
            }
    }
}
