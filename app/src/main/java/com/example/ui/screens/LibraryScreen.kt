package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.EssentialKnowledgeEntity
import com.example.data.local.SpaceEntity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNexusColors
import com.example.ui.viewmodel.DecryptedProject
import com.example.ui.viewmodel.DecryptedThread

@Composable
fun LibraryScreen(
    isOnline: Boolean,
    forcedOffline: Boolean,
    threads: List<DecryptedThread>,
    projects: List<DecryptedProject>,
    essentialKnowledge: List<EssentialKnowledgeEntity>,
    onToggleForcedOffline: (Boolean) -> Unit,
    onOpenThread: (String) -> Unit,
    onDeleteThread: (String) -> Unit,
    onOpenProject: (DecryptedProject) -> Unit,
    spaces: List<SpaceEntity> = emptyList(),
    activeSpaceId: String? = null,
    onSelectSpace: (String?) -> Unit = {},
    onCreateSpace: (name: String, instructions: String) -> Unit = { _, _ -> },
    onDeleteSpace: (String) -> Unit = {}
) {
    val nexusColors = LocalNexusColors.current
    var showCreateSpaceDialog by remember { mutableStateOf(false) }
    val visibleThreads = remember(threads, activeSpaceId) {
        if (activeSpaceId == null) threads else threads.filter { it.spaceId == activeSpaceId }
    }
    val activeSpace = remember(spaces, activeSpaceId) {
        spaces.firstOrNull { it.id == activeSpaceId }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isOnline) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                                contentDescription = null,
                                tint = if (isOnline) nexusColors.success else nexusColors.warning
                            )
                            Column {
                                Text(
                                    text = if (isOnline) "Sincronización Firebase Activa" else "Modo Sin Conexión Activo",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Accede siempre a tus hilos cifrados, proyectos y bóveda esencial offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = forcedOffline,
                            onCheckedChange = onToggleForcedOffline,
                            modifier = Modifier.testTag("offline_mode_switch")
                        )
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Bookmarks, contentDescription = null)
                            Text(
                                text = "Espacios y Contexto (${spaces.size})",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() }
                            )
                        }
                        TextButton(
                            onClick = { showCreateSpaceDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("library_create_space_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Espacio")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = activeSpaceId == null,
                            onClick = { onSelectSpace(null) },
                            label = { Text("Todos (${threads.size})") },
                            modifier = Modifier.testTag("space_filter_all")
                        )
                        spaces.forEach { space ->
                            FilterChip(
                                selected = activeSpaceId == space.id,
                                onClick = { onSelectSpace(space.id) },
                                label = { Text(space.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("space_filter_${space.id}")
                            )
                        }
                    }

                    if (activeSpace != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Instrucciones de ${activeSpace.name}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        text = activeSpace.customInstructions.ifBlank {
                                            "Sin instrucciones personalizadas; agrupa hilos de este proyecto."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteSpace(activeSpace.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Eliminar espacio ${activeSpace.name}"
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Hilos Sincronizados (${visibleThreads.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .semantics { heading() }
                )
            }

            if (visibleThreads.isEmpty()) {
                item {
                    Text(
                        text = if (activeSpace != null) {
                            "No hay hilos guardados en el espacio \"${activeSpace.name}\"."
                        } else {
                            "Tus consultas de investigación, datos e IA aparecerán aquí en tiempo real."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(visibleThreads, key = { "thread_${it.id}" }) { thread ->
                    Surface(
                        onClick = { onOpenThread(thread.id) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = thread.mode.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (thread.e2eeProtected) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            Icons.Outlined.Lock,
                                            contentDescription = "Cifrado E2EE",
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = thread.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (thread.preview.isNotBlank()) {
                                    Text(
                                        text = thread.preview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDeleteThread(thread.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Eliminar hilo ${thread.title}"
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Proyectos de Código (${projects.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .semantics { heading() }
                )
            }

            items(projects, key = { "proj_${it.id}" }) { proj ->
                Surface(
                    onClick = { onOpenProject(proj) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.Code, contentDescription = null)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(proj.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${proj.language.uppercase()} · v${proj.currentVersion}" +
                                    (proj.vercelDeployUrl?.let { " · Vercel Live" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Icon(Icons.Outlined.MenuBook, contentDescription = null)
                    Text(
                        text = "Bóveda Esencial Sin Conexión",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                }
            }

            items(essentialKnowledge, key = { "ek_${it.id}" }) { item ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = item.category.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.codeSnippet.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = nexusColors.codeBackground,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = item.codeSnippet,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSpaceDialog) {
        var spaceName by remember { mutableStateOf("") }
        var spaceInstructions by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateSpaceDialog = false },
            title = { Text("Nuevo Espacio de Proyecto") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Organiza hilos por proyecto y define instrucciones fijas para la IA.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = spaceName,
                        onValueChange = { spaceName = it },
                        label = { Text("Nombre del espacio") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = spaceInstructions,
                        onValueChange = { spaceInstructions = it },
                        label = { Text("Instrucciones personalizadas") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (spaceName.isNotBlank()) {
                            onCreateSpace(spaceName.trim(), spaceInstructions.trim())
                            showCreateSpaceDialog = false
                        }
                    },
                    enabled = spaceName.isNotBlank()
                ) {
                    Text("Crear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateSpaceDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
