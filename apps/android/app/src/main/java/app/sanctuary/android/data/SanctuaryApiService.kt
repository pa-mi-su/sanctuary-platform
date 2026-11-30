package app.sanctuary.android.data

import app.sanctuary.android.BuildConfig
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

interface SanctuaryApiService {
    @GET("content/learn/library") suspend fun learningLibrary(@Query("audience") audience:String,@Query("after") after:String?=null):LearningPage<LearningSummary>
    @GET("me/learn/library") suspend fun learningMyLibrary(@Query("audience") audience:String,@Query("after") after:String?=null):LearningPage<LearningSummary>
    @GET("content/learn/lessons/{id}") suspend fun learningLesson(@Path("id") id:String):LearningLesson
    @GET("content/learn/daily") suspend fun learningDaily(@Query("audience") audience:String):LearningDaily
    @GET("content/learn/cards") suspend fun learningCards(@Query("audience") audience:String,@Query("after") after:String?=null):LearningPage<LearningCard>
    @GET("me/learn/profile") suspend fun learningProfile():LearningProfile
    @PUT("me/learn/profile") suspend fun saveLearningProfile(@Body body:LearningProfile):LearningProfile
    @POST("me/learn/reading") suspend fun learningReading(@Body body:LearningReadingUpdate):LearningReadingProgress
    @POST("me/learn/runs") suspend fun startLearning(@Body body:LearningStart):LearningRun
    @GET("me/learn/runs/{id}") suspend fun learningRun(@Path("id") id:String):LearningRun
    @POST("me/learn/runs/{id}/answers/{question}") suspend fun answerLearning(@Path("id") id:String,@Path("question") question:String,@Body body:LearningAnswer):LearningRun
    @GET("me/learn/review") suspend fun learningDue(@Query("audience") audience:String):List<LearningCard>
    @POST("me/learn/review") suspend fun reviewLearning(@Body body:LearningReview):LearningReviewState

    @GET("announcements/{id}") suspend fun announcement(@Path("id") id:String): InboxAnnouncement
    @GET("announcements") suspend fun announcements(@Query("page") page: Int = 0): AnnouncementFeed
    @POST("me/announcements/guest")
    suspend fun mergeGuestAnnouncements(@Body state: AnnouncementState): AnnouncementState

    @GET("me/announcements") suspend fun announcementState(): AnnouncementState
    @POST("me/announcements") suspend fun changeAnnouncements(@Body change: AnnouncementChange): AnnouncementState

    @POST("auth/register")
    suspend fun register(@Body request: AuthRegisterRequest): AuthRegistrationResponse

    @POST("auth/confirm")
    suspend fun confirm(@Body request: AuthConfirmRequest): AuthStatusResponse

    @POST("auth/resend-confirmation")
    suspend fun resendConfirmation(@Body request: AuthResendRequest): AuthStatusResponse

    @POST("auth/login")
    suspend fun login(@Body request: AuthLoginRequest): AuthSessionResponse

    @POST("auth/refresh")
    suspend fun refresh(@Body request: AuthRefreshRequest): AuthSessionResponse

    @POST("auth/forgot-password")
    suspend fun forgotPassword(@Body request: AuthForgotPasswordRequest): AuthStatusResponse

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body request: AuthResetPasswordRequest): AuthSessionResponse

    @GET("calendar/novenas/{id}/window/{year}")
    suspend fun novenaWindow(@Path("id") id: String, @Path("year") year: Int): NovenaWindowResponse

    @PUT("push/installations")
    suspend fun registerAnonymousPushDevice(@Body request: PushDeviceRequest)

    @PUT("me/push-devices")
    suspend fun registerPushDevice(@Body request: PushDeviceRequest)

    @DELETE("me/push-devices/{installationId}")
    suspend fun unregisterPushDevice(@Path("installationId") installationId: String)

    @GET("me")
    suspend fun me(): UserProfileResponse

    @DELETE("me")
    suspend fun deleteMe()

    @PUT("me/preferences")
    suspend fun updateMePreferences(@Body request: UserPreferencesUpdateRequest): UserProfileResponse

    @GET("me/reminders") suspend fun contentReminders(): List<AccountContentReminder>
    @PUT("me/reminders") suspend fun saveContentReminder(@Body reminder: AccountContentReminder)
    @DELETE("me/reminders/{kind}/{slug}") suspend fun deleteContentReminder(@retrofit2.http.Path("kind") kind: String, @retrofit2.http.Path("slug") slug: String)
    @DELETE("me/reminders") suspend fun clearContentReminders()

    @GET("me/favorites")
    suspend fun listFavorites(): List<UserFavoriteResponse>

    @PUT("me/favorites/{itemType}/{itemId}")
    suspend fun saveFavorite(
        @retrofit2.http.Path("itemType") itemType: String,
        @retrofit2.http.Path("itemId") itemId: String
    )

    @DELETE("me/favorites/{itemType}/{itemId}")
    suspend fun deleteFavorite(
        @retrofit2.http.Path("itemType") itemType: String,
        @retrofit2.http.Path("itemId") itemId: String
    )

    @GET("me/novena-commitments")
    suspend fun listNovenaCommitments(): List<UserNovenaCommitmentResponse>

    @PUT("me/novena-commitments/{novenaId}")
    suspend fun saveNovenaCommitment(
        @retrofit2.http.Path("novenaId") novenaId: String,
        @Body request: UserNovenaCommitmentRequest
    ): UserNovenaCommitmentResponse

    @DELETE("me/novena-commitments/{novenaId}")
    suspend fun deleteNovenaCommitment(
        @retrofit2.http.Path("novenaId") novenaId: String
    )

    @GET("content/saints/search")
    suspend fun listSaints(
        @Query("lang") lang: String = "en",
        @Query("query") query: String = ""
    ): List<SaintSummaryResponse>

    @GET("content/saints")
    suspend fun listSaintsByDay(
        @Query("month") month: Int,
        @Query("day") day: Int,
        @Query("lang") lang: String = "en"
    ): List<SaintSummaryResponse>

    @GET("content/saints/range")
    suspend fun listSaintsInRange(
        @Query("start") start: String,
        @Query("end") end: String,
        @Query("lang") lang: String = "en"
    ): List<SaintDateGroupResponse>

    @GET("content/saints/{slug}")
    suspend fun getSaintDetail(
        @retrofit2.http.Path("slug") slug: String,
        @Query("lang") lang: String = "en"
    ): SaintDetailResponse

    @GET("content/prayers")
    suspend fun listPrayers(
        @Query("lang") lang: String = "en",
        @Query("query") query: String = "",
        @Query("category") category: String = "",
        @Query("excludeCategory") excludeCategory: String = ""
    ): List<PrayerSummaryResponse>

    @GET("content/prayers/{slug}")
    suspend fun getPrayerDetail(
        @retrofit2.http.Path("slug") slug: String,
        @Query("lang") lang: String = "en"
    ): PrayerDetailResponse

    @GET("content/novenas")
    suspend fun listNovenas(
        @Query("lang") lang: String = "en",
        @Query("query") query: String = ""
    ): List<NovenaSummaryResponse>

    @GET("content/intentions/terms")
    suspend fun searchIntentionTerms(
        @Query("lang") lang: String = "en",
        @Query("query") query: String = ""
    ): List<SearchTermResponse>

    @GET("content/intentions/terms/{key}/novenas")
    suspend fun getNovenasByIntention(
        @Path("key") key: String,
        @Query("lang") lang: String = "en"
    ): List<NovenaSummaryResponse>

    @GET("content/patronages/terms")
    suspend fun searchPatronageTerms(
        @Query("lang") lang: String = "en",
        @Query("query") query: String = ""
    ): List<SearchTermResponse>

    @GET("content/patronages/terms/{key}/saints")
    suspend fun getSaintsByPatronage(
        @Path("key") key: String,
        @Query("lang") lang: String = "en"
    ): List<SaintSummaryResponse>

    @GET("content/novenas/calendar")
    suspend fun listNovenasCalendarRange(
        @Query("start") start: String,
        @Query("end") end: String,
        @Query("lang") lang: String = "en"
    ): List<NovenaCalendarDateResponse>

    @GET("content/novenas/{slug}")
    suspend fun getNovenaDetail(
        @retrofit2.http.Path("slug") slug: String,
        @Query("lang") lang: String = "en"
    ): NovenaDetailResponse

    @GET("calendar/range")
    suspend fun listLiturgicalRange(
        @Query("start") start: String,
        @Query("end") end: String
    ): List<LiturgicalDayResponse>
}

class AuthHeaderInterceptor(
    private val tokenProvider: () -> String?
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokenProvider()
        val path = chain.request().url.encodedPath.trimStart('/')
        val requiresAuth = path == "me" || path.startsWith("me/") ||
            path == "content/learn" || path.startsWith("content/learn/")
        val request = if (!requiresAuth || token.isNullOrBlank()) {
            chain.request()
        } else {
            chain.request().newBuilder()
                .addHeader("Authorization", "Bearer $token")
                .build()
        }

        return chain.proceed(request)
    }
}

object SanctuaryApiFactory {
    fun create(tokenProvider: () -> String?): SanctuaryApiService {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.ENVIRONMENT == "prod") {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.BASIC
            }
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(AuthHeaderInterceptor(tokenProvider))
            .addInterceptor(logging)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()

        val baseUrl = BuildConfig.API_BASE_URL.trim().let {
            if (it.endsWith("/")) it else "$it/"
        }

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SanctuaryApiService::class.java)
    }
}

class SanctuaryApiException(
    message: String,
    val statusCode: Int? = null
) : IOException(message)

suspend fun <T> runApiCall(block: suspend () -> T): T {
    return try {
        block()
    } catch (exception: HttpException) {
        val message = exception.response()?.errorBody()?.string()
        val fallback = "Sanctuary could not complete that request right now."
        throw SanctuaryApiException(
            ApiJson.parseErrorMessage(message) ?: fallback,
            exception.code()
        )
    } catch (exception: IOException) {
        throw SanctuaryApiException(exception.message ?: "Sanctuary could not complete that request right now.")
    }
}

data class PushDeviceRequest(val installationId: String,val token: String,val platform: String,val appVersion: String,val enabled: Boolean, val installationSecret: String? = null, val revision: Long? = null)

data class NovenaWindowResponse(val novenaId: String, val startDate: String, val endDate: String, val feastDate: String)

data class InboxAnnouncement(val id:String,val title:String,val body:String,val destination:String,val published_at:Double)
data class AnnouncementFeed(val items:List<InboxAnnouncement>,val hasMore:Boolean)
data class AnnouncementState(val readIds:List<String> = emptyList(),val clearedIds:List<String> = emptyList(),val clearedBefore:Double = 0.0)
data class AnnouncementChange(val action:String,val ids:List<String> = emptyList(),val throughId:String? = null)
