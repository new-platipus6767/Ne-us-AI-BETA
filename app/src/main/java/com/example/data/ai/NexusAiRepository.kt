package com.example.data.ai

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.example.data.integrations.ExternalApisRepository
import com.example.data.model.ChartDataPoint
import com.example.data.model.CitationSource
import com.example.data.model.DataMetricItem
import com.example.data.model.NexusProjectBundle
import com.example.data.model.ProjectFile
import com.example.data.model.StructuredDataAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

enum class AiProvider {
    GEMINI,
    PERPLEXITY,
    OPENAI,
    ANTHROPIC
}

enum class AiModelOption(
    val modelId: String,
    val actualGeminiModel: String,
    val label: String,
    val shortLabel: String,
    val provider: AiProvider,
    val useThinking: Boolean = false,
    val badge: String? = null
) {
    FLASH(
        modelId = "gemini-3.8-flash",
        actualGeminiModel = "gemini-3.8-flash",
        label = "Gemini 3.8 Flash (Rápido y potente)",
        shortLabel = "Flash 3.8",
        provider = AiProvider.GEMINI,
        useThinking = false
    ),
    REASONING(
        modelId = "gemini-3.8-flash-thinking",
        actualGeminiModel = "gemini-3.8-flash",
        label = "Gemini 3.8 Razonamiento (Código complejo)",
        shortLabel = "Think 3.8",
        provider = AiProvider.GEMINI,
        useThinking = true,
        badge = "PRO"
    ),
    ARGON(
        modelId = "gemini-4-argon",
        actualGeminiModel = "gemini-4-argon",
        label = "Gemini 4 Argon (Máxima potencia)",
        shortLabel = "Argon 4",
        provider = AiProvider.GEMINI,
        useThinking = true,
        badge = "BLAZE"
    ),
    LITE(
        modelId = "gemini-3.5-flash-lite",
        actualGeminiModel = "gemini-3.5-flash-lite",
        label = "Gemini 3.5 Lite (Ultraligero)",
        shortLabel = "Lite 3.5",
        provider = AiProvider.GEMINI,
        useThinking = false
    ),
    PERPLEXITY_SONAR(
        modelId = "sonar-pro",
        actualGeminiModel = "gemini-3.8-flash",
        label = "Perplexity Sonar Pro (Web + Citas)",
        shortLabel = "Sonar Pro",
        provider = AiProvider.PERPLEXITY,
        useThinking = false,
        badge = "API"
    ),
    OPENAI_GPT(
        modelId = "gpt-4.1",
        actualGeminiModel = "gemini-3.8-flash",
        label = "OpenAI GPT-4.1",
        shortLabel = "GPT-4.1",
        provider = AiProvider.OPENAI,
        useThinking = false,
        badge = "API"
    ),
    ANTHROPIC_CLAUDE(
        modelId = "claude-sonnet-4-20250514",
        actualGeminiModel = "gemini-3.8-flash",
        label = "Anthropic Claude Sonnet 4",
        shortLabel = "Claude 4",
        provider = AiProvider.ANTHROPIC,
        useThinking = true,
        badge = "API"
    );

    companion object {
        fun fromId(id: String?): AiModelOption =
            entries.firstOrNull { it.modelId == id } ?: FLASH
    }
}

enum class ImageAspectOption(val label: String, val aspectRatio: AspectRatio) {
    SQUARE("1:1", AspectRatio.SQUARE_1x1),
    LANDSCAPE("16:9", AspectRatio.LANDSCAPE_16x9),
    PORTRAIT("9:16", AspectRatio.PORTRAIT_9x16),
    CLASSIC("4:3", AspectRatio.LANDSCAPE_4x3)
}

data class ChatHistoryTurn(
    val isUser: Boolean,
    val text: String
)

data class ExternalAiCredentials(
    val perplexityKey: String = "",
    val openAiKey: String = "",
    val anthropicKey: String = "",
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = "",
    val stripeKey: String = ""
) {
    fun buildIntegrationPromptContext(): String = buildString {
        if (supabaseUrl.isNotBlank()) {
            appendLine("• Supabase conectado en este proyecto -> URL: $supabaseUrl (Anon Key disponible como SUPABASE_ANON_KEY).")
        }
        if (stripeKey.isNotBlank()) {
            appendLine("• Stripe API configurada -> puedes generar endpoints/componentes reales de Stripe Checkout / PaymentIntent.")
        }
        if (perplexityKey.isNotBlank()) {
            appendLine("• Perplexity Sonar API configurada -> puedes usar https://api.perplexity.ai/chat/completions cuando pidan búsqueda IA integrada.")
        }
    }.trim()
}

data class StreamChunkResult(
    val text: String,
    val modelUsed: String,
    val citations: List<CitationSource> = emptyList(),
    val thoughtSummary: String = "",
    val statusNote: String = ""
)

data class CodeGenStreamUpdate(
    val files: List<ProjectFile>,
    val modelUsed: String,
    val thoughtSummary: String = ""
)

class NexusAiRepository(
    private val externalApis: ExternalApisRepository = ExternalApisRepository()
) {
    private companion object {
        const val TAG = "NexusAiRepo"
        const val TIMEOUT_MS = 120_000L
        const val DEEP_RESEARCH_STEP_TIMEOUT_MS = 55_000L
    }

    private fun buildSystemInstructionText(
        isCodeMode: Boolean,
        webSearchEnabled: Boolean,
        spaceName: String?,
        spaceInstructions: String?,
        integrationContext: String
    ): String = buildString {
        if (isCodeMode) {
            appendLine(
                "Eres NE><US AI Architect, un ingeniero senior full-stack especializado en desarrollo de aplicaciones móviles, web y backend."
            )
            appendLine(
                "REGLAS DE INGENIERÍA:"
            )
            appendLine(
                "1. Soporta MÚLTIPLES lenguajes y frameworks sin limitarte a HTML: React + TypeScript/TSX (`src/App.tsx`, `src/styles.css`), HTML5/CSS/JS, Kotlin/Jetpack Compose, Python/FastAPI, Node.js, SQL/Supabase, etc."
            )
            appendLine(
                "2. Cuando una tarea sea exigente o compleja (apps full-stack, autenticación, bases de datos, paneles de métricas, lógica avanzada), PRIORIZA QUE SEA 100% FUNCIONAL Y COMPLETA aunque la respuesta sea extensa. NUNCA dejes `// TODO`, funciones vacías o simulaciones incompletas."
            )
            appendLine(
                "3. Cuando generes proyectos multiarchivo, etiqueta CADA bloque de código con su ruta exacta así: ```tsx:src/App.tsx , ```css:src/styles.css , ```sql:supabase/schema.sql , ```kotlin:MainActivity.kt , ```python:app.py o ```html:index.html ."
            )
            appendLine(
                "4. Para apps web interactivas rápidas o empaquetado APK/AAB directo, React TSX (`src/App.tsx` sin dependencias externas raras) o HTML5/CSS/JS se previsualizan y empaquetan en vivo dentro de NE><US AI."
            )
            appendLine(
                "5. NE><US AI incluye un empaquetador nativo integrado capaz de generar archivos APK, AAB y ZIP descargables en el chat. NUNCA digas que no puedes generar APK, AAB o ZIP."
            )
        } else {
            appendLine(
                "Eres NE><US AI, un asistente experto en ingeniería de software, análisis técnico e investigación."
            )
            appendLine(
                "Responde en el idioma del usuario con claridad, rigor técnico y tono cercano. " +
                    "Puedes escribir código en múltiples lenguajes (React/TSX, Kotlin, Python, HTML/CSS/JS, TypeScript, SQL) " +
                    "y generar archivos etiquetados como ```lenguaje:ruta/archivo."
            )
            appendLine(
                "NE><US AI tiene un empaquetador nativo integrado de APK, AAB y ZIP en el chat: NUNCA digas que no puedes generar APK, AAB o ZIP."
            )
        }
        if (webSearchEnabled) {
            appendLine(
                "Búsqueda web activa: fundamenta tus datos con fuentes reales verificables e incluye citas numeradas [1], [2]... en el texto."
            )
        }
        if (!spaceInstructions.isNullOrBlank()) {
            appendLine("\n[ESPACIO ACTIVO: ${spaceName.orEmpty()}]")
            appendLine("Instrucciones personalizadas del espacio: $spaceInstructions")
        }
        if (integrationContext.isNotBlank()) {
            appendLine("\n[APIS E INTEGRACIONES CONFIGURADAS POR EL USUARIO]")
            appendLine(integrationContext)
        }
    }.trim()

    private fun buildGenerativeModel(
        geminiModelName: String,
        systemPrompt: String,
        useThinking: Boolean,
        enableGoogleSearch: Boolean
    ) = Firebase.ai.generativeModel(
        modelName = geminiModelName,
        generationConfig = if (useThinking) {
            generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MEDIUM
                    includeThoughts = true
                }
            }
        } else {
            null
        },
        tools = if (enableGoogleSearch) listOf(Tool.googleSearch()) else null,
        systemInstruction = content { text(systemPrompt) }
    )

    private val dataAnalysisSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "Resumen claro y conversacional del análisis en tiempo real"),
                "chartTitle" to Schema.string(description = "Título descriptivo del gráfico"),
                "metrics" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "name" to Schema.string(description = "Nombre del indicador"),
                            "value" to Schema.string(description = "Valor formateado"),
                            "trend" to Schema.string(description = "Tendencia o delta ej. +12.4%")
                        )
                    ),
                    description = "Lista de 3 a 6 métricas clave"
                ),
                "chartPoints" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "label" to Schema.string(description = "Etiqueta corta del eje X"),
                            "value" to Schema.double(description = "Valor numérico")
                        )
                    ),
                    description = "Serie de 4 a 10 puntos numéricos para graficar"
                ),
                "recommendations" to Schema.array(
                    items = Schema.string(),
                    description = "Lista de recomendaciones prácticas"
                )
            )
        )
    }

    private val structuredDataFlashModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelOption.FLASH.actualGeminiModel,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dataAnalysisSchema
            },
            systemInstruction = content {
                text(
                    "Eres el motor de análisis de datos de NE><US AI. Analiza el prompt y cualquier PDF, CSV, TSV, JSON o imagen adjunta " +
                        "y devuelve únicamente JSON estructurado conforme al esquema."
                )
            }
        )
    }

    private val structuredDataLiteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelOption.LITE.actualGeminiModel,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dataAnalysisSchema
            },
            systemInstruction = content {
                text(
                    "Analiza los datos del usuario y archivos adjuntos y devuelve únicamente JSON válido conforme al esquema."
                )
            }
        )
    }

    fun streamResearchResponse(
        prompt: String,
        attachments: List<ProcessedAttachment>,
        historyTurns: List<ChatHistoryTurn> = emptyList(),
        isCodeMode: Boolean = false,
        selectedModel: AiModelOption = AiModelOption.FLASH,
        webSearchEnabled: Boolean = false,
        deepResearchEnabled: Boolean = false,
        spaceName: String? = null,
        spaceInstructions: String? = null,
        credentials: ExternalAiCredentials = ExternalAiCredentials()
    ): Flow<StreamChunkResult> = flow {
        val integrationCtx = credentials.buildIntegrationPromptContext()
        val systemText = buildSystemInstructionText(
            isCodeMode = isCodeMode,
            webSearchEnabled = webSearchEnabled || deepResearchEnabled,
            spaceName = spaceName,
            spaceInstructions = spaceInstructions,
            integrationContext = integrationCtx
        )

        if (deepResearchEnabled) {
            streamDeepResearch(
                prompt = prompt,
                attachments = attachments,
                systemText = systemText,
                selectedModel = selectedModel,
                credentials = credentials
            ).collect { emit(it) }
            return@flow
        }

        // Route external API providers directly when user selects Sonar / GPT / Claude
        if (selectedModel.provider != AiProvider.GEMINI) {
            emit(
                StreamChunkResult(
                    text = "",
                    modelUsed = selectedModel.modelId,
                    statusNote = "Consultando ${selectedModel.shortLabel}..."
                )
            )
            val fullUserText = buildExternalPromptWithAttachmentsAndHistory(prompt, attachments, historyTurns)
            val result = when (selectedModel.provider) {
                AiProvider.PERPLEXITY -> externalApis.callPerplexitySonar(
                    apiKey = credentials.perplexityKey,
                    modelId = selectedModel.modelId,
                    systemPrompt = systemText,
                    userPrompt = fullUserText
                )
                AiProvider.OPENAI -> externalApis.callOpenAi(
                    apiKey = credentials.openAiKey,
                    modelId = selectedModel.modelId,
                    systemPrompt = systemText,
                    userPrompt = fullUserText
                )
                AiProvider.ANTHROPIC -> externalApis.callAnthropicClaude(
                    apiKey = credentials.anthropicKey,
                    modelId = selectedModel.modelId,
                    systemPrompt = systemText,
                    userPrompt = fullUserText
                )
                AiProvider.GEMINI -> error("Unreachable")
            }
            emit(
                StreamChunkResult(
                    text = result.text,
                    modelUsed = result.modelUsed,
                    citations = result.citations
                )
            )
            return@flow
        }

        // Gemini streaming with optional Thinking & Google Search Grounding
        val inputContent = buildMultimodalContent(prompt, attachments)
        val sdkHistory = sanitizeHistoryForSdk(historyTurns)

        val initialThinking = selectedModel.useThinking || (isCodeMode && selectedModel != AiModelOption.LITE)
        data class GeminiCandidate(
            val option: AiModelOption,
            val withThinking: Boolean,
            val delayMs: Long
        )

        val candidates = buildList {
            add(GeminiCandidate(selectedModel, initialThinking, 0L))
            if (initialThinking) {
                // If thinking mode hits high server demand, fall back to same model without thinking
                add(GeminiCandidate(selectedModel, false, 300L))
            }
            if (selectedModel != AiModelOption.FLASH) {
                add(GeminiCandidate(AiModelOption.FLASH, false, 600L))
            }
            if (selectedModel != AiModelOption.LITE) {
                add(GeminiCandidate(AiModelOption.LITE, false, 900L))
            }
        }

        var lastError: Exception? = null
        for ((idx, candidate) in candidates.withIndex()) {
            if (candidate.delayMs > 0L) delay(candidate.delayMs)

            val enableThinking = candidate.withThinking
            val model = buildGenerativeModel(
                geminiModelName = candidate.option.actualGeminiModel,
                systemPrompt = systemText,
                useThinking = enableThinking,
                enableGoogleSearch = webSearchEnabled
            )

            val accumulated = StringBuilder()
            val accumulatedThoughts = StringBuilder()
            val citationsMap = LinkedHashMap<String, CitationSource>()
            var lastEmitMs = 0L
            var lastEmittedLen = 0

            try {
                if (enableThinking || webSearchEnabled) {
                    emit(
                        StreamChunkResult(
                            text = "",
                            modelUsed = candidate.option.modelId,
                            statusNote = buildString {
                                if (webSearchEnabled) append("Buscando en fuentes web verificadas")
                                if (webSearchEnabled && enableThinking) append(" · ")
                                if (enableThinking) append("Razonando en profundidad")
                            }
                        )
                    )
                }
                withTimeout(TIMEOUT_MS) {
                    val responseFlow = if (sdkHistory.isNotEmpty()) {
                        model.startChat(history = sdkHistory).sendMessageStream(inputContent)
                    } else {
                        model.generateContentStream(inputContent)
                    }
                    responseFlow.collect { chunk ->
                        val thought = chunk.thoughtSummary.orEmpty()
                        if (thought.isNotEmpty()) {
                            accumulatedThoughts.append(thought)
                        }
                        collectGroundingCitations(chunk, citationsMap)
                        val part = chunk.text.orEmpty()
                        if (part.isNotEmpty()) {
                            accumulated.append(part)
                            val now = SystemClock.elapsedRealtime()
                            if (lastEmitMs == 0L || now - lastEmitMs >= 45L) {
                                lastEmitMs = now
                                lastEmittedLen = accumulated.length
                                emit(
                                    StreamChunkResult(
                                        text = accumulated.toString(),
                                        modelUsed = candidate.option.modelId,
                                        citations = citationsMap.values.toList(),
                                        thoughtSummary = accumulatedThoughts.toString()
                                    )
                                )
                            }
                        }
                    }
                }
                if (accumulated.isBlank()) {
                    throw IllegalStateException("El modelo devolvió una respuesta vacía.")
                }
                if (accumulated.length > lastEmittedLen || citationsMap.isNotEmpty()) {
                    emit(
                        StreamChunkResult(
                            text = accumulated.toString(),
                            modelUsed = candidate.option.modelId,
                            citations = citationsMap.values.toList(),
                            thoughtSummary = accumulatedThoughts.toString()
                        )
                    )
                }
                return@flow
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    lastError = e
                    if (idx < candidates.lastIndex && accumulated.isEmpty()) continue
                    break
                }
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Model candidate ${candidate.option.modelId} (thinking=$enableThinking, step $idx) failed: ${e.message}", e)
                lastError = e
                if (accumulated.isEmpty() && idx < candidates.lastIndex) {
                    continue
                }
                throw e
            }
        }
        throw (lastError ?: IllegalStateException("No se pudo obtener respuesta de NE><US AI."))
    }

    private fun streamDeepResearch(
        prompt: String,
        attachments: List<ProcessedAttachment>,
        systemText: String,
        selectedModel: AiModelOption,
        credentials: ExternalAiCredentials
    ): Flow<StreamChunkResult> = flow {
        emit(
            StreamChunkResult(
                text = "",
                modelUsed = "deep-research",
                statusNote = "Deep Research: planificando líneas de investigación..."
            )
        )

        val plannerModel = buildGenerativeModel(
            geminiModelName = AiModelOption.FLASH.actualGeminiModel,
            systemPrompt = "Genera exactamente 3 consultas de búsqueda web concretas (una por línea, sin numeración ni viñetas) para investigar a fondo el tema del usuario.",
            useThinking = false,
            enableGoogleSearch = false
        )
        val queries = runCatching {
            withTimeout(20_000L) {
                plannerModel.generateContent(prompt).text.orEmpty()
                    .lines()
                    .map { it.trim().trimStart('-', '*', '•', '1', '2', '3', '.', ')').trim() }
                    .filter { it.length > 5 }
                    .distinct()
                    .take(3)
            }
        }.getOrDefault(emptyList()).ifEmpty { listOf(prompt) }

        val dossier = StringBuilder()
        val allCitations = LinkedHashMap<String, CitationSource>()
        val usePerplexity = credentials.perplexityKey.isNotBlank()

        for ((index, query) in queries.withIndex()) {
            emit(
                StreamChunkResult(
                    text = "",
                    modelUsed = "deep-research",
                    statusNote = "Investigando fuente ${index + 1}/${queries.size}: ${query.take(48)}..."
                )
            )
            runCatching {
                if (usePerplexity) {
                    val res = externalApis.callPerplexitySonar(
                        apiKey = credentials.perplexityKey,
                        modelId = "sonar-pro",
                        systemPrompt = "Resume hechos clave, cifras, fechas y URLs verificadas para esta subconsulta de investigación.",
                        userPrompt = query
                    )
                    dossier.appendLine("### Hallazgos subconsulta ${index + 1}: $query")
                    dossier.appendLine(res.text)
                    res.citations.forEach { src ->
                        if (!allCitations.containsKey(src.url)) {
                            allCitations[src.url] = src.copy(index = allCitations.size + 1)
                        }
                    }
                } else {
                    val searchModel = buildGenerativeModel(
                        geminiModelName = AiModelOption.FLASH.actualGeminiModel,
                        systemPrompt = "Investiga esta consulta usando búsqueda web y resume datos concretos, fechas, métricas y hechos clave.",
                        useThinking = false,
                        enableGoogleSearch = true
                    )
                    val resp = withTimeout(DEEP_RESEARCH_STEP_TIMEOUT_MS) {
                        searchModel.generateContent(query)
                    }
                    collectGroundingCitations(resp, allCitations)
                    dossier.appendLine("### Hallazgos subconsulta ${index + 1}: $query")
                    dossier.appendLine(resp.text.orEmpty())
                }
            }.onFailure { err ->
                if (err is CancellationException && err !is TimeoutCancellationException) throw err
                Log.w(TAG, "Deep research sub-query failed: $query", err)
            }
        }

        val sourcesIndexText = if (allCitations.isNotEmpty()) {
            allCitations.values.joinToString("\n") { "[${it.index}] ${it.title} — ${it.url}" }
        } else {
            "(Sin URLs externas devueltas)"
        }

        val synthesisPrompt = buildString {
            appendLine("Redacta un informe estructurado, exhaustivo y claro de Investigación Profunda (Deep Research) para la petición:")
            appendLine("\"$prompt\"")
            appendLine("\nUsa exclusivamente hechos verificados del dossier y referencia las fuentes mediante citas numeradas [1], [2], etc.:")
            appendLine("\n--- DOSSIER DE INVESTIGACIÓN ---")
            appendLine(dossier.toString().take(28_000))
            appendLine("\n--- ÍNDICE DE FUENTES ---")
            appendLine(sourcesIndexText)
        }

        emit(
            StreamChunkResult(
                text = "",
                modelUsed = selectedModel.modelId,
                citations = allCitations.values.toList(),
                statusNote = "Sintetizando informe con ${allCitations.size} fuentes..."
            )
        )

        val synthesisModel = buildGenerativeModel(
            geminiModelName = AiModelOption.FLASH.actualGeminiModel,
            systemPrompt = systemText,
            useThinking = true,
            enableGoogleSearch = false
        )
        val input = buildMultimodalContent(synthesisPrompt, attachments)
        val finalAnswer = StringBuilder()
        val thoughts = StringBuilder()
        var lastEmit = 0L

        withTimeout(TIMEOUT_MS) {
            synthesisModel.generateContentStream(input).collect { chunk ->
                thoughts.append(chunk.thoughtSummary.orEmpty())
                collectGroundingCitations(chunk, allCitations)
                val part = chunk.text.orEmpty()
                if (part.isNotEmpty()) {
                    finalAnswer.append(part)
                    val now = SystemClock.elapsedRealtime()
                    if (lastEmit == 0L || now - lastEmit >= 45L) {
                        lastEmit = now
                        emit(
                            StreamChunkResult(
                                text = finalAnswer.toString(),
                                modelUsed = "${selectedModel.shortLabel} · Deep",
                                citations = allCitations.values.toList(),
                                thoughtSummary = thoughts.toString()
                            )
                        )
                    }
                }
            }
        }
        if (finalAnswer.isBlank()) {
            throw IllegalStateException("Deep Research no generó contenido final.")
        }
        emit(
            StreamChunkResult(
                text = finalAnswer.toString(),
                modelUsed = "${selectedModel.shortLabel} · Deep",
                citations = allCitations.values.toList(),
                thoughtSummary = thoughts.toString()
            )
        )
    }

    suspend fun analyzeDataStructured(
        prompt: String,
        attachments: List<ProcessedAttachment>
    ): StructuredDataAnalysis {
        val inputContent = buildMultimodalContent(
            "Realiza un análisis profundo y extrae métricas, serie numérica para gráfico y recomendaciones para: $prompt",
            attachments
        )
        val cascade = listOf(
            structuredDataFlashModel to 0L,
            structuredDataLiteModel to 60L,
            structuredDataFlashModel to 300L
        )
        var lastError: Exception? = null
        for ((idx, entry) in cascade.withIndex()) {
            val (model, preDelayMs) = entry
            if (preDelayMs > 0L) delay(preDelayMs)
            try {
                val response = withTimeout(TIMEOUT_MS) {
                    model.generateContent(inputContent)
                }
                val rawJson = response.text ?: throw IllegalStateException("No se recibió análisis JSON.")
                return parseStructuredAnalysis(rawJson)
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    lastError = e
                    if (idx < cascade.lastIndex) continue
                    throw e
                }
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Structured data step $idx failed: ${e.message}", e)
                lastError = e
                if (idx == cascade.lastIndex || !isRetryableDemandOrQuotaError(e)) throw e
            }
        }
        throw (lastError ?: IllegalStateException("No se pudo completar el análisis de datos."))
    }

    fun streamGenerateOrEditCode(
        instruction: String,
        files: List<ProjectFile>,
        activeFilePath: String,
        primaryLanguage: String,
        attachments: List<ProcessedAttachment>,
        selectedVisualElement: String? = null,
        selectedModel: AiModelOption = AiModelOption.REASONING,
        credentials: ExternalAiCredentials = ExternalAiCredentials()
    ): Flow<CodeGenStreamUpdate> = flow {
        val integrationCtx = credentials.buildIntegrationPromptContext()
        val systemPrompt = buildString {
            appendLine(
                "Eres NE><US AI Full-Stack Code Architect. Construyes aplicaciones completas, modernas y listas para producción en cualquier stack (React + TSX, HTML/CSS/JS, Kotlin, Python, TypeScript, SQL/Supabase, Stripe)."
            )
            appendLine("REGLAS CRÍTICAS:")
            appendLine("1. Si la tarea es exigente, PRIORIZA LA FUNCIONALIDAD COMPLETA sobre la brevedad. Cero marcadores TODO o funciones stub.")
            appendLine(
                "2. Si estás creando o actualizando una aplicación multiarchivo (ej. React `src/App.tsx` + `src/styles.css` + `supabase/schema.sql`, o HTML + CSS + JS, o backend Python/Node), devuelve CADA archivo completo dentro de bloques markdown etiquetados así:\n```tsx:src/App.tsx\n...\n```"
            )
            appendLine(
                "3. Si estás editando únicamente el archivo activo `$activeFilePath` sin crear otros archivos, devuelve ```$primaryLanguage:$activeFilePath con el archivo completo actualizado."
            )
            appendLine(
                "4. En React TSX (`src/App.tsx`), define un componente principal `App` usando React hooks (`useState`, `useEffect`, etc.) sin depender de librerías npm externas salvo Tailwind/estilos CSS en `src/styles.css`, para que se ejecute instantáneamente en el motor React en vivo integrado."
            )
            if (integrationCtx.isNotBlank()) {
                appendLine("\nIntegraciones activas del usuario:\n$integrationCtx")
            }
        }.trim()

        val fullPrompt = buildString {
            appendLine("Archivo activo: $activeFilePath (lenguaje principal: $primaryLanguage)")
            if (!selectedVisualElement.isNullOrBlank()) {
                appendLine("ELEMENTO VISUAL SELECCIONADO POR EL USUARIO EN LA VISTA PREVIA: $selectedVisualElement")
                appendLine("Aplica el cambio solicitado específicamente sobre ese elemento o componente manteniendo el resto de la app intacto.")
            }
            appendLine("Instrucción del usuario: $instruction")
            if (files.isNotEmpty()) {
                appendLine("\nArchivos actuales del proyecto:")
                files.forEach { f ->
                    appendLine("--- ${f.path} (${f.language}) ---")
                    appendLine(f.content.take(24_000))
                }
            }
        }

        // Route external model if selected
        if (selectedModel.provider != AiProvider.GEMINI) {
            val res = when (selectedModel.provider) {
                AiProvider.PERPLEXITY -> externalApis.callPerplexitySonar(
                    apiKey = credentials.perplexityKey,
                    modelId = selectedModel.modelId,
                    systemPrompt = systemPrompt,
                    userPrompt = fullPrompt
                )
                AiProvider.OPENAI -> externalApis.callOpenAi(
                    apiKey = credentials.openAiKey,
                    modelId = selectedModel.modelId,
                    systemPrompt = systemPrompt,
                    userPrompt = fullPrompt
                )
                AiProvider.ANTHROPIC -> externalApis.callAnthropicClaude(
                    apiKey = credentials.anthropicKey,
                    modelId = selectedModel.modelId,
                    systemPrompt = systemPrompt,
                    userPrompt = fullPrompt
                )
                AiProvider.GEMINI -> error("Unreachable")
            }
            val parsed = parseCodeGenOutputToFiles(res.text, files, activeFilePath, primaryLanguage)
            emit(CodeGenStreamUpdate(files = parsed, modelUsed = res.modelUsed))
            return@flow
        }

        val input = buildMultimodalContent(fullPrompt, attachments)
        val cascade = buildList {
            add(selectedModel to 0L)
            if (selectedModel != AiModelOption.REASONING) add(AiModelOption.REASONING to 40L)
            add(AiModelOption.FLASH to 120L)
        }
        var lastError: Exception? = null
        for ((idx, entry) in cascade.withIndex()) {
            val (option, preDelayMs) = entry
            if (preDelayMs > 0L) delay(preDelayMs)
            val model = buildGenerativeModel(
                geminiModelName = option.actualGeminiModel,
                systemPrompt = systemPrompt,
                useThinking = option.useThinking,
                enableGoogleSearch = false
            )
            val accumulated = StringBuilder()
            val thoughts = StringBuilder()
            var lastEmitMs = 0L
            var lastEmittedLen = 0
            try {
                withTimeout(TIMEOUT_MS) {
                    model.generateContentStream(input).collect { chunk ->
                        thoughts.append(chunk.thoughtSummary.orEmpty())
                        val part = chunk.text.orEmpty()
                        if (part.isNotEmpty()) {
                            accumulated.append(part)
                            val now = SystemClock.elapsedRealtime()
                            if (lastEmitMs == 0L || now - lastEmitMs >= 90L) {
                                lastEmitMs = now
                                lastEmittedLen = accumulated.length
                                val parsed = parseCodeGenOutputToFiles(
                                    raw = accumulated.toString(),
                                    existingFiles = files,
                                    activeFilePath = activeFilePath,
                                    fallbackLanguage = primaryLanguage
                                )
                                emit(
                                    CodeGenStreamUpdate(
                                        files = parsed,
                                        modelUsed = option.modelId,
                                        thoughtSummary = thoughts.toString()
                                    )
                                )
                            }
                        }
                    }
                }
                if (accumulated.isBlank()) {
                    throw IllegalStateException("El generador de código no devolvió salida.")
                }
                if (accumulated.length > lastEmittedLen || lastEmittedLen == 0) {
                    val parsed = parseCodeGenOutputToFiles(
                        raw = accumulated.toString(),
                        existingFiles = files,
                        activeFilePath = activeFilePath,
                        fallbackLanguage = primaryLanguage
                    )
                    emit(
                        CodeGenStreamUpdate(
                            files = parsed,
                            modelUsed = option.modelId,
                            thoughtSummary = thoughts.toString()
                        )
                    )
                }
                return@flow
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    lastError = e
                    if (idx < cascade.lastIndex && accumulated.isEmpty()) continue
                    throw e
                }
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Stream code gen step $idx failed: ${e.message}", e)
                lastError = e
                val canRetryNext = idx < cascade.lastIndex &&
                    accumulated.isEmpty() &&
                    (isRetryableDemandOrQuotaError(e) || option == AiModelOption.ARGON)
                if (!canRetryNext) throw e
            }
        }
        throw (lastError ?: IllegalStateException("No se pudo generar el código."))
    }

    suspend fun generateOrEditImage(
        prompt: String,
        aspectOption: ImageAspectOption,
        sourceBitmap: Bitmap? = null
    ): Bitmap {
        val candidates = listOf(
            "gemini-nano-banana-2.1" to 0L,
            "gemini-3.1-flash-lite-image" to 250L,
            "gemini-nano-banana-2.1" to 1000L
        )
        var lastError: Exception? = null
        for ((idx, entry) in candidates.withIndex()) {
            val (modelName, preDelayMs) = entry
            if (preDelayMs > 0L) delay(preDelayMs)
            val config = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(aspectOption.aspectRatio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
            val imageModel = Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = config
            )
            try {
                val response = withTimeout(TIMEOUT_MS) {
                    if (sourceBitmap != null) {
                        imageModel.generateContent(
                            content {
                                image(sourceBitmap)
                                text(prompt)
                            }
                        )
                    } else {
                        imageModel.generateContent(prompt)
                    }
                }
                val imagePart = response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()

                if (imagePart?.image != null) {
                    return imagePart.image
                }
                throw IllegalStateException("No se generó ninguna imagen en la respuesta del modelo.")
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    lastError = e
                    if (idx < candidates.lastIndex) continue
                    throw e
                }
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Image model $modelName (step $idx) failed: ${e.message}", e)
                lastError = e
                if (idx == candidates.lastIndex || !isRetryableDemandOrQuotaError(e)) {
                    throw e
                }
            }
        }
        throw (lastError ?: IllegalStateException("No se pudo generar la imagen."))
    }

    private fun parseCodeGenOutputToFiles(
        raw: String,
        existingFiles: List<ProjectFile>,
        activeFilePath: String,
        fallbackLanguage: String
    ): List<ProjectFile> {
        val extracted = NexusProjectBundle.extractFilesFromMarkdown(raw)
        if (extracted.isNotEmpty()) {
            if (extracted.size == 1 && !raw.contains(":")) {
                // Single untagged code fence -> update active file cleanly
                val target = extracted.first().copy(
                    path = activeFilePath,
                    language = extracted.first().language.ifBlank { fallbackLanguage }
                )
                return mergeFiles(existingFiles, listOf(target))
            }
            return mergeFiles(existingFiles, extracted)
        }
        val clean = stripMarkdownCodeFencesIfPresent(raw)
        val updatedActive = ProjectFile(
            path = activeFilePath,
            language = fallbackLanguage,
            content = clean
        )
        return mergeFiles(existingFiles, listOf(updatedActive))
    }

    private fun mergeFiles(
        existing: List<ProjectFile>,
        incoming: List<ProjectFile>
    ): List<ProjectFile> {
        if (existing.isEmpty()) return incoming
        val map = LinkedHashMap<String, ProjectFile>()
        existing.forEach { map[it.path] = it }
        incoming.forEach { map[it.path] = it }
        return map.values.toList()
    }

    private fun collectGroundingCitations(
        response: GenerateContentResponse,
        target: LinkedHashMap<String, CitationSource>
    ) {
        val chunks = response.candidates.firstOrNull()?.groundingMetadata?.groundingChunks ?: return
        for (chunk in chunks) {
            val web = chunk.web ?: continue
            val url = web.uri?.trim().orEmpty()
            if (url.startsWith("http") && !target.containsKey(url)) {
                val title = web.title?.takeIf { it.isNotBlank() } ?: "Fuente ${target.size + 1}"
                target[url] = CitationSource(
                    index = target.size + 1,
                    title = title,
                    url = url
                )
            }
        }
    }

    private fun buildExternalPromptWithAttachmentsAndHistory(
        prompt: String,
        attachments: List<ProcessedAttachment>,
        historyTurns: List<ChatHistoryTurn>
    ): String = buildString {
        if (historyTurns.isNotEmpty()) {
            appendLine("[Contexto reciente]")
            historyTurns.takeLast(6).forEach { turn ->
                appendLine("${if (turn.isUser) "Usuario" else "Asistente"}: ${turn.text.take(2000)}")
            }
            appendLine()
        }
        appendLine(prompt)
        attachments.forEach { att ->
            when {
                att.textContent != null -> {
                    appendLine("\n[Archivo adjunto: ${att.displayName} (${att.mimeType})]")
                    appendLine(att.textContent.take(24_000))
                }
                else -> {
                    appendLine("\n[Adjunto binario/imagen: ${att.displayName} (${att.mimeType})]")
                }
            }
        }
    }

    private fun sanitizeHistoryForSdk(turns: List<ChatHistoryTurn>): List<Content> {
        val recent = turns
            .filter { it.text.isNotBlank() }
            .takeLast(8)
        val alternating = mutableListOf<ChatHistoryTurn>()
        for (turn in recent) {
            if (alternating.isEmpty() && !turn.isUser) continue
            val last = alternating.lastOrNull()
            if (last != null && last.isUser == turn.isUser) {
                alternating[alternating.lastIndex] = last.copy(
                    text = "${last.text}\n${turn.text}".take(3_500)
                )
            } else {
                alternating.add(turn.copy(text = turn.text.take(3_500)))
            }
        }
        if (alternating.lastOrNull()?.isUser == true) {
            alternating.removeAt(alternating.lastIndex)
        }
        return alternating.map { turn ->
            content(role = if (turn.isUser) "user" else "model") {
                text(turn.text)
            }
        }
    }

    private fun extractErrorMetadata(error: Throwable): Pair<String, String> {
        val causeChain = generateSequence(error) { it.cause }.toList()
        val classNames = causeChain.joinToString(" ") { it::class.java.simpleName.lowercase() }
        val messages = causeChain.mapNotNull { it.message }.joinToString(" ").lowercase()
        return classNames to messages
    }

    private fun isHighDemandError(error: Throwable): Boolean {
        val (classes, msg) = extractErrorMetadata(error)
        return classes.contains("serviceunavailable") ||
            msg.contains("service unavailable") ||
            msg.contains("503") ||
            msg.contains("overload") ||
            msg.contains("saturad") ||
            msg.contains("high demand") ||
            msg.contains("mucha demanda") ||
            msg.contains("temporarily unavailable")
    }

    private fun isQuotaOrBillingError(error: Throwable): Boolean {
        if (error is QuotaExceededException) return true
        val (_, msg) = extractErrorMetadata(error)
        return msg.contains("quota") ||
            msg.contains("limit: 0") ||
            msg.contains("free_tier") ||
            msg.contains("429") ||
            msg.contains("too many") ||
            msg.contains("rate") ||
            msg.contains("resource_exhausted") ||
            msg.contains("billing")
    }

    private fun isRetryableDemandOrQuotaError(error: Throwable): Boolean {
        return isHighDemandError(error) || isQuotaOrBillingError(error)
    }

    private fun buildMultimodalContent(
        prompt: String,
        attachments: List<ProcessedAttachment>
    ) = content {
        text(prompt)
        attachments.forEach { attachment ->
            when {
                attachment.bitmap != null -> {
                    text("\n[Imagen adjunta: ${attachment.displayName}]")
                    image(attachment.bitmap)
                }
                attachment.textContent != null -> {
                    text("\n[Archivo adjunto: ${attachment.displayName} (${attachment.mimeType})]\n${attachment.textContent}")
                }
                attachment.inlineBytes != null -> {
                    text("\n[Documento binario adjunto: ${attachment.displayName} (${attachment.mimeType})]")
                    inlineData(attachment.inlineBytes, attachment.mimeType)
                }
            }
        }
    }

    private fun parseStructuredAnalysis(jsonString: String): StructuredDataAnalysis {
        val obj = JSONObject(jsonString)
        val summary = obj.optString("summary", "")
        val chartTitle = obj.optString("chartTitle", "Tendencia en tiempo real")

        val metrics = mutableListOf<DataMetricItem>()
        val metricsArr = obj.optJSONArray("metrics")
        if (metricsArr != null) {
            for (i in 0 until metricsArr.length()) {
                val item = metricsArr.optJSONObject(i) ?: continue
                metrics.add(
                    DataMetricItem(
                        name = item.optString("name", "Métrica ${i + 1}"),
                        value = item.optString("value", "—"),
                        trend = item.optString("trend", "0%")
                    )
                )
            }
        }

        val chartPoints = mutableListOf<ChartDataPoint>()
        val pointsArr = obj.optJSONArray("chartPoints")
        if (pointsArr != null) {
            for (i in 0 until pointsArr.length()) {
                val item = pointsArr.optJSONObject(i) ?: continue
                chartPoints.add(
                    ChartDataPoint(
                        label = item.optString("label", "${i + 1}"),
                        value = item.optDouble("value", 0.0)
                    )
                )
            }
        }

        val recs = mutableListOf<String>()
        val recsArr = obj.optJSONArray("recommendations")
        if (recsArr != null) {
            for (i in 0 until recsArr.length()) {
                val rec = recsArr.optString(i, "")
                if (rec.isNotBlank()) recs.add(rec)
            }
        }

        return StructuredDataAnalysis(
            summary = summary,
            metrics = metrics,
            chartTitle = chartTitle,
            chartPoints = chartPoints,
            recommendations = recs
        )
    }

    private fun stripMarkdownCodeFencesIfPresent(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val lines = trimmed.lines()
        val body = lines.drop(1).let { rest ->
            if (rest.lastOrNull()?.trim() == "```") rest.dropLast(1) else rest
        }
        return body.joinToString("\n").trim()
    }

    fun formatFriendlyError(e: Exception): String {
        if (e is CancellationException && e !is TimeoutCancellationException) throw e
        Log.e(TAG, "AI call error", e)
        val (_, msg) = extractErrorMetadata(e)
        return when {
            e is TimeoutCancellationException ->
                "La tarea tardó más de 120 segundos. Pulsa Reintentar."
            msg.contains("app check") || msg.contains("appcheck") || msg.contains("403") || msg.contains("permission_denied") ->
                "Verificación de seguridad App Check (403). Conéctate a Internet o verifica los servicios de Google Play."
            isQuotaOrBillingError(e) ->
                "Se alcanzó el límite temporal de cuota (Gemini 4 Argon e Imágenes requieren plan Blaze; Flash 3.8 y Lite 3.5 funcionan gratis)."
            isHighDemandError(e) ->
                "Los servidores tienen mucha demanda en este momento. Pulsa Reintentar en unos segundos."
            else -> e.localizedMessage ?: "No se pudo completar tu consulta en este momento."
        }
    }
}
