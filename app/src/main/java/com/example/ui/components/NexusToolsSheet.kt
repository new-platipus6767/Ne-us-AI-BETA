package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.WorkspaceMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexusToolsBottomSheet(
    currentDraft: String,
    hasAttachments: Boolean,
    hasImageAttachment: Boolean,
    hasMessages: Boolean,
    onDismiss: () -> Unit,
    onRunToolPrompt: (prompt: String, targetMode: WorkspaceMode?) -> Unit,
    onFillPromptDraft: (String) -> Unit,
    onOpenImageStudio: () -> Unit,
    onPickImageForOcr: () -> Unit,
    onExportThreadMarkdown: () -> Unit,
    onShareThread: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTargetLang by remember { mutableStateOf("Inglés") }
    val languages = listOf("Inglés", "Español", "Francés", "Alemán", "Portugués", "Italiano", "Japonés")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoFixHigh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Herramientas",
                            style = MaterialTheme.typography.titleLarge
                        )
                        NexusFramedLogo(
                            variant = NexusLogoVariant.COMPACT
                        )
                    }
                    Text(
                        text = "Acciones rápidas sobre texto, imágenes que sueltes, archivos y código",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Translation quick strip
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Traductor Instantáneo", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        languages.forEach { lang ->
                            FilterChip(
                                selected = selectedTargetLang == lang,
                                onClick = { selectedTargetLang = lang },
                                shape = CircleShape,
                                label = { Text(lang, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            val topic = currentDraft.trim()
                            val prompt = when {
                                topic.isNotBlank() && hasAttachments ->
                                    "Traduce fielmente al $selectedTargetLang el contenido adjunto y este texto:\n$topic"
                                topic.isNotBlank() ->
                                    "Traduce fielmente al $selectedTargetLang manteniendo tono, formato y matices:\n$topic"
                                hasAttachments ->
                                    "Traduce fielmente al $selectedTargetLang todo el texto visible en las imágenes o archivos adjuntos."
                                else ->
                                    "Actúa como traductor profesional al $selectedTargetLang. Traduce el texto que te envíe a continuación:"
                            }
                            if (topic.isBlank() && !hasAttachments) {
                                onFillPromptDraft("Traduce al $selectedTargetLang: ")
                            } else {
                                onRunToolPrompt(prompt, WorkspaceMode.RESEARCH)
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Traducir ahora al $selectedTargetLang")
                    }
                }
            }

            ToolActionCard(
                icon = Icons.Outlined.DocumentScanner,
                title = "OCR y Extractor Visual de Imágenes",
                subtitle = if (hasImageAttachment) {
                    "Extrae texto, código, fórmulas o tablas de la imagen adjunta."
                } else {
                    "Suelta o elige una imagen para transcribir su texto, código o tabla."
                },
                onClick = {
                    onDismiss()
                    if (hasImageAttachment) {
                        onRunToolPrompt(
                            "Extrae con máxima precisión todo el texto, código, cifras o tablas visibles en la imagen adjunta y preséntalo limpio y estructurado.",
                            WorkspaceMode.RESEARCH
                        )
                    } else {
                        onPickImageForOcr()
                    }
                }
            )

            ToolActionCard(
                icon = Icons.Outlined.AccountTree,
                title = "Crear Diagrama o Esquema Interactivo",
                subtitle = "Genera un mapa conceptual, flujo o arquitectura SVG lista para ver en vivo.",
                onClick = {
                    onDismiss()
                    val subject = currentDraft.trim()
                    if (subject.isBlank() && !hasAttachments) {
                        onFillPromptDraft("Crea un diagrama visual interactivo SVG/HTML sobre ")
                    } else {
                        onRunToolPrompt(
                            "Crea un diagrama o mapa visual interactivo limpio y responsive en un único ```html:diagrama.html con SVG de alta calidad sobre: ${subject.ifBlank { "los archivos adjuntos" }}.",
                            WorkspaceMode.CODE
                        )
                    }
                }
            )

            ToolActionCard(
                icon = Icons.Outlined.Code,
                title = "Generar Mini-App Web / React + APK",
                subtitle = "Crea una aplicación funcional lista para previsualizar y empaquetar en APK.",
                onClick = {
                    onDismiss()
                    val subject = currentDraft.trim()
                    if (subject.isBlank()) {
                        onFillPromptDraft("Crea una app interactiva completa con diseño moderno sobre ")
                    } else {
                        onRunToolPrompt(
                            "Construye una aplicación web/React completa, moderna e interactiva en ```html:index.html sobre: $subject",
                            WorkspaceMode.CODE
                        )
                    }
                }
            )

            ToolActionCard(
                icon = Icons.Outlined.Analytics,
                title = "Analizar Datos, CSV o Facturas con Gráficos",
                subtitle = "Extrae KPIs, tendencias y gráfico interactivo desde texto, PDF, CSV o imagen.",
                onClick = {
                    onDismiss()
                    val subject = currentDraft.trim()
                    if (subject.isBlank() && !hasAttachments) {
                        onFillPromptDraft("Analiza estos datos y dime métricas y proyección: ")
                    } else {
                        onRunToolPrompt(
                            subject.ifBlank { "Analiza detalladamente los datos adjuntos y genera métricas clave, gráfico y recomendaciones." },
                            WorkspaceMode.DATA
                        )
                    }
                }
            )

            ToolActionCard(
                icon = Icons.Outlined.Image,
                title = "Estudio de Creación y Edición de Imágenes",
                subtitle = "Crea imágenes nuevas o transforma las que sueltes/adjuntes.",
                onClick = {
                    onDismiss()
                    onOpenImageStudio()
                }
            )

            ToolActionCard(
                icon = Icons.Outlined.AutoAwesome,
                title = "Mejorar y Optimizar mi Prompt",
                subtitle = "Convierte tu idea en una instrucción detallada de nivel experto.",
                onClick = {
                    onDismiss()
                    val draft = currentDraft.trim()
                    if (draft.isBlank()) {
                        onFillPromptDraft("Mejora este prompt para obtener una respuesta experta: ")
                    } else {
                        onRunToolPrompt(
                            "Reescribe y mejora el siguiente prompt para que sea mucho más claro, específico y efectivo, y luego responde brevemente con la versión optimizada lista para copiar:\n\n\"$draft\"",
                            WorkspaceMode.RESEARCH
                        )
                    }
                }
            )

            ToolActionCard(
                icon = Icons.Outlined.Slideshow,
                title = "Crear Presentación o Resumen Ejecutivo",
                subtitle = "Estructura ideas o documentos en diapositivas, puntos clave y plan de acción.",
                onClick = {
                    onDismiss()
                    val topic = currentDraft.trim()
                    if (topic.isBlank() && !hasAttachments) {
                        onFillPromptDraft("Crea una presentación estructurada por diapositivas sobre ")
                    } else {
                        onRunToolPrompt(
                            "Genera una presentación ejecutiva estructurada por diapositivas (Título, Puntos clave, Datos y Notas de orador) sobre: ${topic.ifBlank { "los documentos adjuntos" }}.",
                            WorkspaceMode.RESEARCH
                        )
                    }
                }
            )

            ToolActionCard(
                icon = Icons.Outlined.BugReport,
                title = "Auditar Código, Errores y Seguridad",
                subtitle = "Detecta fallos, vulnerabilidades y optimizaciones en tu proyecto o fragmento.",
                onClick = {
                    onDismiss()
                    val topic = currentDraft.trim()
                    if (topic.isBlank() && !hasAttachments) {
                        onFillPromptDraft("Audita este código buscando bugs, seguridad y mejoras:\n")
                    } else {
                        onRunToolPrompt(
                            "Realiza una auditoría técnica rigurosa (bugs, seguridad, rendimiento y correcciones exactas) sobre: ${topic.ifBlank { "el código o paquete adjunto" }}.",
                            WorkspaceMode.RESEARCH
                        )
                    }
                }
            )

            if (hasMessages) {
                HorizontalDivider()
                Text(
                    text = "Conversación actual",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onExportThreadMarkdown()
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_chat_markdown_btn")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Guardar .md", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onShareThread()
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_chat_btn")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Compartir", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ToolActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
