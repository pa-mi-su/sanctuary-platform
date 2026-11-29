package app.sanctuary.android

import app.sanctuary.android.data.*
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LearningContractTest {
    @Test fun productionModelsDecodeSharedApiExamples(){
        val examples=JsonParser.parseString(File(System.getProperty("sanctuary.contracts"),"learning/v1/examples.json").readText()).asJsonObject
        val gson=Gson()
        assertEquals(16,examples.size())
        for((key,body)in examples.entrySet()){
            when{
                key.startsWith("library-")->assertTrue(gson.fromJson<LearningPage<LearningSummary>>(body,object:TypeToken<LearningPage<LearningSummary>>(){}.type).items.isNotEmpty())
                key.startsWith("lesson-")->assertEquals(5,gson.fromJson(body,LearningLesson::class.java).questions.size)
                key.startsWith("cards-")->assertEquals(5,gson.fromJson<LearningPage<LearningCard>>(body,object:TypeToken<LearningPage<LearningCard>>(){}.type).items.size)
                key.startsWith("daily-")->assertEquals(5,gson.fromJson(body,LearningDaily::class.java).questions.size)
                key.startsWith("run-")->assertTrue(gson.fromJson(body,LearningRun::class.java).answers.isEmpty())
                else->assertEquals(0,gson.fromJson(body,LearningReviewState::class.java).stage)
            }
        }
    }
}
