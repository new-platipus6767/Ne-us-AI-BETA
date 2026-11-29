package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed interface VoiceIntentCommand {
    data class RunPrompt(val text: String) : VoiceIntentCommand
    data class SwitchTab(val tabIndex: Int) : VoiceIntentCommand
    data object OpenCodeMode : VoiceIntentCommand
    data class SwitchTheme(val dark: Boolean) : VoiceIntentCommand
    data class TriggerImageGen(val prompt: String) : VoiceIntentCommand
    data class TriggerCodeGen(val prompt: String) : VoiceIntentCommand
    data class TriggerDataAnalysis(val prompt: String) : VoiceIntentCommand
}

class VoiceAndSpeechManager(context: Context) {
    private val appContext = context.applicationContext

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale("es", "ES"))
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.getDefault())
                }
                ttsReady = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }
                })
            }
        }
    }

    fun startListening(onFinalResult: (VoiceIntentCommand) -> Unit) {
        _voiceError.value = null
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _voiceError.value = "El reconocimiento de voz no está disponible en este dispositivo."
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                    _partialTranscript.value = ""
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _isListening.value = false
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _voiceError.value = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "No se reconoció ningún comando de voz."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permiso de micrófono denegado."
                        SpeechRecognizer.ERROR_AUDIO -> "Error de audio del micrófono."
                        else -> "Error de voz ($error)."
                    }
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (text.isNotEmpty()) {
                        _partialTranscript.value = text
                        onFinalResult(parseVoiceCommand(text))
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer?.startListening(intent)
    }

    fun stopListening() {
        _isListening.value = false
        speechRecognizer?.stopListening()
    }

    fun speak(text: String) {
        if (!ttsReady) return
        val clean = text
            .replace(Regex("```[\\s\\S]*?```"), " bloque de código ")
            .replace(Regex("[#*`_~]"), " ")
            .take(3500)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "nexus_tts_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun release() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    companion object {
        fun parseVoiceCommand(rawText: String): VoiceIntentCommand {
            val lower = rawText.lowercase().trim()
            return when {
                lower.startsWith("modo oscuro") || lower.contains("tema oscuro") ->
                    VoiceIntentCommand.SwitchTheme(dark = true)
                lower.startsWith("modo claro") || lower.contains("tema claro") ->
                    VoiceIntentCommand.SwitchTheme(dark = false)
                lower == "abrir código" || lower == "ir a código" || lower == "editor de código" ->
                    VoiceIntentCommand.OpenCodeMode
                lower == "abrir archivo" || lower == "ir a biblioteca" || lower == "modo sin conexión" ->
                    VoiceIntentCommand.SwitchTab(1)
                lower == "abrir seguridad" || lower == "ajustes" || lower == "abrir ajustes" || lower == "configuración" ->
                    VoiceIntentCommand.SwitchTab(2)
                lower.startsWith("crea una imagen") || lower.startsWith("genera una imagen") ||
                    lower.startsWith("crear imagen") || lower.startsWith("dibuja") ->
                    VoiceIntentCommand.TriggerImageGen(rawText)
                lower.startsWith("escribe código") || lower.startsWith("genera código") ||
                    lower.startsWith("programa") || lower.startsWith("crea una web") ->
                    VoiceIntentCommand.TriggerCodeGen(rawText)
                lower.startsWith("analiza") || lower.startsWith("análisis de datos") ->
                    VoiceIntentCommand.TriggerDataAnalysis(rawText)
                else -> VoiceIntentCommand.RunPrompt(rawText)
            }
        }
    }
}
