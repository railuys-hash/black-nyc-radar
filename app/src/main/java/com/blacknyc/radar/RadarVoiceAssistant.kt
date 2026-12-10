package com.blacknyc.radar

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import kotlinx.coroutines.CancellationException
import java.util.Locale

/**
 * Local-only AI adapter. The caller supplies a freshly computed radar summary,
 * not passenger data. The ranking engine remains the source of truth.
 * Requires com.google.mlkit:genai-prompt:1.0.0 and Android API 26+.
 */
class RadarVoiceAssistant(context: Context) {
    private var ready = false
    private val tts = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
    }

    fun recognitionIntent(spanish: Boolean = false): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (spanish) "es-US" else "en-US")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Black NYC Radar")
        }

    fun transcript(result: Intent?): String? =
        result?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()

    data class Reply(val text: String, val usedLocalAi: Boolean)

    suspend fun prepareLocalModel(): Boolean {
        return try {
            val model = Generation.getClient()
            if (model.checkStatus() == FeatureStatus.DOWNLOADABLE) {
                model.download().collect { }
            }
            model.checkStatus() == FeatureStatus.AVAILABLE
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun answer(question: String, radarSummary: String, fallback: String, spanish: Boolean = false): Reply {
        return try {
            val model = Generation.getClient()
            if (model.checkStatus() != FeatureStatus.AVAILABLE) return Reply(fallback, false)
            val prompt = """
                You are Black NYC Radar, a driving strategy assistant for Black and Black SUV in Manhattan.
                Answer in ${if (spanish) "Spanish" else "English"} in at most three short sentences.
                Use only the radar summary. Do not invent live demand, fares, traffic, events or confirmed Black trips.
                Explain uncertainty. Recommend legal stopping locations; do not claim a parking space is available.
                Do not ask the driver to interact while driving.
                RADAR DATA:
                ${radarSummary.take(4000)}
                QUESTION:
                ${question.take(500)}
            """.trimIndent()
            val response = model.generateContent(prompt).candidates.firstOrNull()?.text.orEmpty().trim()
            if (response.isBlank()) Reply(fallback, false) else Reply(response, true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Reply(fallback, false)
        }
    }

    fun speak(text: String, spanish: Boolean = false): Boolean {
        if (!ready) return false
        val language = tts.setLanguage(Locale.forLanguageTag(if (spanish) "es-US" else "en-US"))
        if (language < 0) return false
        return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "radar-reply") == TextToSpeech.SUCCESS
    }

    fun close() { tts.stop(); tts.shutdown() }
}
