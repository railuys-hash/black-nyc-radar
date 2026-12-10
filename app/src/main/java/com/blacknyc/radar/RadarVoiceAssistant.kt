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

    fun recognitionIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-US")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Pregúntale a Black NYC Radar")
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

    suspend fun answer(question: String, radarSummary: String): Reply {
        val fallback = "Según los datos disponibles del radar: " + radarSummary.take(550)
        return try {
            val model = Generation.getClient()
            if (model.checkStatus() != FeatureStatus.AVAILABLE) return Reply(fallback, false)
            val prompt = """
                Eres el copiloto Black NYC Radar para conductores de Black y Black SUV en Manhattan.
                Responde en español claro, en un máximo de tres frases.
                Usa solamente el resumen de radar adjunto. No inventes demanda en vivo,
                precios, tiempos de llegada, eventos, tráfico ni viajes de categoría Black.
                Distingue datos históricos de recomendaciones estimadas. Si faltan datos, dilo.
                No sugieras interactuar con la pantalla mientras se conduce.
                DATOS DEL RADAR:
                ${radarSummary.take(4000)}
                PREGUNTA:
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

    fun speak(text: String): Boolean {
        if (!ready) return false
        val language = tts.setLanguage(Locale.forLanguageTag("es-US"))
        if (language < 0) return false
        return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "radar-reply") == TextToSpeech.SUCCESS
    }

    fun close() { tts.stop(); tts.shutdown() }
}
