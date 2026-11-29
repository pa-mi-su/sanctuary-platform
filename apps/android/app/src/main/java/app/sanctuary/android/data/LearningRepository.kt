package app.sanctuary.android.data

interface LearningDataSource {
    suspend fun profile(): LearningProfile

    suspend fun saveProfile(profile: LearningProfile): LearningProfile

    suspend fun library(
        audience: String,
        after: String?,
        signedIn: Boolean,
    ): LearningPage<LearningSummary>

    suspend fun lesson(id: String): LearningLesson

    suspend fun daily(audience: String): LearningDaily

    suspend fun reading(body: LearningReadingUpdate): LearningReadingProgress

    suspend fun start(body: LearningStart): LearningRun

    suspend fun answer(run: String, question: String, selected: Int): LearningRun

    suspend fun cards(audience: String, after: String?): LearningPage<LearningCard>

    suspend fun due(audience: String): List<LearningCard>

    suspend fun review(body: LearningReview): LearningReviewState
}

class LearningRepository(private val session: SessionRepository) : LearningDataSource {
    override suspend fun profile() = session.learningCall(true) { it.learningProfile() }

    override suspend fun saveProfile(profile: LearningProfile) =
        session.learningCall(true) { it.saveLearningProfile(profile) }

    override suspend fun library(audience: String, after: String?, signedIn: Boolean) =
        session.learningCall(true) {
            it.learningMyLibrary(audience, after)
        }

    override suspend fun lesson(id: String) = session.learningCall(true) { it.learningLesson(id) }

    override suspend fun daily(audience: String) =
        session.learningCall(true) { it.learningDaily(audience) }

    override suspend fun reading(body: LearningReadingUpdate) =
        session.learningCall(true) { it.learningReading(body) }

    override suspend fun start(body: LearningStart) =
        session.learningCall(true) { it.startLearning(body) }

    override suspend fun answer(run: String, question: String, selected: Int) =
        session.learningCall(true) { it.answerLearning(run, question, LearningAnswer(selected)) }

    override suspend fun cards(audience: String, after: String?) =
        session.learningCall(true) { it.learningCards(audience, after) }

    override suspend fun due(audience: String) =
        session.learningCall(true) { it.learningDue(audience) }

    override suspend fun review(body: LearningReview) =
        session.learningCall(true) { it.reviewLearning(body) }
}
