// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun ChatScreen(state: AppState, modifier: Modifier = Modifier) {
    var input by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var chatsOpen by remember { mutableStateOf(false) }
    var attachOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // Asked once, on the first message: it lets SeBrain say when a reply finished in the background.
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var askedNotifications by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { state.ensureModel() }
    val lastLength = state.messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(state.messages.size, lastLength) {
        if (state.messages.isNotEmpty()) listState.scrollToItem(state.messages.lastIndex)
    }

    Column(modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            val model = state.currentModel
            val remote = state.remoteProvider
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        remote != null -> "${remote.name} · ${remote.model}"
                        state.loadingModel -> "Loading the model…"
                        model != null -> model.description
                        else -> "No model loaded"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    when {
                        remote != null -> "External API · only your message and attached notes leave the phone"
                        state.loadingModel -> "The first load of a model can take a minute"
                        model != null -> "On device · ${state.modelBackend} · say “make a note about…” to save an answer"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (remote != null) Palette.Coral else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                TextButton(onClick = { state.searchConversations(""); chatsOpen = true }, enabled = !state.generating) { Text("Chats") }
            }
            Box {
                TextButton(onClick = { menuOpen = true }, enabled = !state.loadingModel && !state.generating) { Text("Model") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (state.languageModels.isEmpty()) {
                        DropdownMenuItem(text = { Text("None installed") }, onClick = { menuOpen = false })
                    }
                    state.languageModels.forEach { option ->
                        DropdownMenuItem(
                            text = { Text("On device · " + option.description) },
                            onClick = { menuOpen = false; state.useLocalModel(); state.ensureModel(option) },
                        )
                    }
                    // External models, added in the Models tab.
                    state.providers.forEach { provider ->
                        DropdownMenuItem(
                            text = { Text("API · ${provider.name} · ${provider.model}", color = Palette.Coral) },
                            onClick = { menuOpen = false; state.useProvider(provider) },
                        )
                    }
                }
            }
        }
        if (state.loadingModel || state.generating) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }
        // No language model yet: the steps to add one, instead of an error. Embedding models do not count.
        val noChatModel = state.modelHub.installed.none { !it.fileName.contains("embedding", ignoreCase = true) }
        val showSetup = noChatModel && state.remoteProvider == null && !state.loadingModel
        if (showSetup) {
            NoModelCard(state, Modifier.weight(1f, fill = false))
        } else state.chatProblem?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        }
        if (state.messages.isEmpty() && state.chatProblem == null && !noChatModel) {
            EmptyState("Ask about your notes: SeBrain answers from them and from how they are linked.\nSay “make a note about…” to save an answer, linked to related notes.\n\nChats are saved, encrypted, under Chats. With the phone\u2019s own model, nothing you ask leaves the phone.")
        }
        if (!showSetup || state.messages.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(state.messages) { i, message ->
                    Bubble(message)
                    if (!message.fromUser && !message.isAction && message.text.isNotBlank()) {
                        if (message.saved) {
                            Text("✓ Note drafted: review it to save", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (!state.generating) ReplyActions(state, i, message, isLast = i == state.messages.lastIndex)
                    }
                }
            }
        }
        if (state.remoteProvider != null) {
            // Notes go to the external model only when attached here, one by one.
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { attachOpen = true }, enabled = !state.generating) { Text("ATTACH NOTES") }
                state.attachedNotes.forEach { (id, title) ->
                    AssistChip(onClick = { state.detachNote(id) }, label = { Text("$title ✕", maxLines = 1) }, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
        if (attachOpen) AttachNotesDialog(state) { attachOpen = false }
        state.outgoing?.let { OutgoingDialog(state, it) }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message") },
                maxLines = 5,
                shape = MaterialTheme.shapes.extraLarge,
            )
            FilledIconButton(
                onClick = {
                    if (state.generating) {
                        state.stopGenerating()
                    } else {
                        if (!askedNotifications &&
                            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            askedNotifications = true
                            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        state.ask(input)
                        input = ""
                    }
                },
                enabled = state.generating || input.isNotBlank(),
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
            ) {
                if (state.generating) {
                    Icon(Icons.Filled.Close, contentDescription = "Stop")
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
    if (chatsOpen) {
        ChatsSheet(state) { chatsOpen = false }
    }
}

/** Saved conversations: search them, open one to continue it, start a new one, or delete one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatsSheet(state: AppState, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Chats", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { state.newConversation(); onClose() }) { Text("+ New chat") }
            }
            OutlinedTextField(
                value = state.conversationQuery,
                onValueChange = state::searchConversations,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search in past chats") },
                singleLine = true,
            )
            if (state.conversations.isEmpty()) {
                Text(
                    if (state.conversationQuery.isBlank()) "No saved chats yet" else "No chat matches",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(state.conversations, key = { it.id }) { chat ->
                    Row(
                        Modifier.fillMaxWidth().clickable { state.openConversation(chat.id); onClose() }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                chat.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (chat.id == state.conversationId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            chat.snippet?.let {
                                Text(
                                    it.replace('\n', ' '),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                "${chat.messages} messages · ${chat.updatedAt.take(10)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { state.deleteConversation(chat.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete chat")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Bubble(message: ChatMessage) {
    val colors = MaterialTheme.colorScheme
    if (message.isAction) {
        Text((if (message.text.startsWith("Created")) "✓ " else "• ") + message.text, style = MaterialTheme.typography.labelLarge, color = colors.secondary, modifier = Modifier.padding(horizontal = 4.dp))
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start) {
        Box(
            Modifier
                .widthIn(max = 340.dp)
                .background(if (message.fromUser) colors.primaryContainer else colors.surfaceContainerHigh, MaterialTheme.shapes.medium)
                .border(1.dp, if (message.fromUser) colors.primary.copy(alpha = 0.5f) else colors.outline, MaterialTheme.shapes.medium)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            MarkdownBody(message.text.ifEmpty { "…" }, "script", if (message.fromUser) colors.onPrimaryContainer else colors.onSurface)
        }
    }
}

/**
 * Under an answer: the notes it used (only when it cited any), regenerate and "go deeper" for the
 * last one, a menu with save and copy, and the next questions to tap.
 */
@Composable
private fun ReplyActions(state: AppState, index: Int, message: ChatMessage, isLast: Boolean) {
    val context = LocalContext.current
    var sourcesOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (message.sources.isNotEmpty()) {
            Box {
                TextButton(onClick = { sourcesOpen = true }) {
                    Text("📒 ${message.sources.size} ${if (message.sources.size == 1) "note" else "notes"}")
                }
                DropdownMenu(expanded = sourcesOpen, onDismissRequest = { sourcesOpen = false }) {
                    message.sources.forEach { (id, title) ->
                        DropdownMenuItem(text = { Text(title, maxLines = 1) }, onClick = { sourcesOpen = false; state.openFromGraph(id) })
                    }
                }
            }
        }
        if (isLast) {
            TextButton(onClick = { state.regenerate() }) { Text("Regenerate") }
            TextButton(onClick = { state.deeper() }) { Text("Go deeper") }
        }
        Box {
            TextButton(onClick = { moreOpen = true }) { Text("⋯") }
            DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                if (!message.saved) DropdownMenuItem(text = { Text("Save as note") }, onClick = { moreOpen = false; state.saveAsNote(index) })
                DropdownMenuItem(text = { Text("Copy") }, onClick = { moreOpen = false; copySensitive(context, message.text) })
            }
        }
    }
    if (isLast && message.suggestions.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            message.suggestions.forEach { suggestion ->
                AssistChip(onClick = { state.ask(suggestion) }, label = { Text(suggestion, maxLines = 1) })
            }
        }
    }
}
