package app.sanctuary.android.data

data class LearningProfile(val audience: String? = null, val level: Int? = null)

data class LearningSource(val title: String, val url: String)

data class LearningSummary(
    val id: String,
    val slug: String,
    val title: String,
    val summary: String,
    val audience: String,
    val unitKey: String,
    val unitTitle: String,
    val position: Int,
    val level: Int,
    val completed: Boolean,
)

data class LearningPrompt(val id: String, val prompt: String, val options: List<String>)

data class LearningFeedback(
    val questionId: String,
    val selected: Int,
    val correctOption: Int,
    val correct: Boolean,
    val explanation: String,
    val sources: List<LearningSource>,
)

data class LearningLesson(
    val id: String,
    val title: String,
    val reading: String,
    val sources: List<LearningSource>,
    val questions: List<LearningPrompt>,
)

data class LearningRun(
    val id: String,
    val mode: String,
    val lessonId: String?,
    val day: String?,
    val questions: List<LearningPrompt>,
    val answers: List<LearningFeedback>,
    val score: Int,
    val completed: Boolean,
)

data class LearningCard(
    val id: String,
    val prompt: String,
    val answer: String,
    val explanation: String,
    val sources: List<LearningSource>,
)

data class LearningPage<T>(val items: List<T>, val nextCursor: String?)

data class LearningDaily(val day: String, val resetsAt: String, val questions: List<LearningPrompt>)

data class LearningStart(
    val requestId: String,
    val lessonId: String?,
    val daily: Boolean,
    val audience: String,
)

data class LearningReview(val eventId: String, val questionId: String, val remembered: Boolean)

data class LearningAnswer(val selected: Int)

data class LearningReviewState(val questionId: String, val stage: Int, val dueAt: String)

data class LearningReadingUpdate(val lessonId: String, val step: Int)

data class LearningReadingProgress(
    val lessonId: String,
    val highestStep: Int,
    val totalSteps: Int,
    val lastViewedAt: String,
)
