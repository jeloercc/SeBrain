// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sebrain.core.ml.ModelFiles

/**
 * What ASK shows when no language model is installed: notes and search already work, and these
 * are the exact steps to add the model through the system file picker (or in MODELS). File
 * names come from [ModelFiles], so they always match what the app accepts; the app checks each
 * file's SHA-256 before using it. Opening the download page hands the address to the browser:
 * SeBrain itself connects to nothing here.
 */
@Composable
fun NoModelCard(state: AppState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(state.modelHub::importFile) }
    val chat = ModelFiles.LLM_E2B_TENSOR_G5
    var problem by remember { mutableStateOf<String?>(null) }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)
            .clip(CardCut).background(Palette.Panel).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionLabel("Add the model to chat")
        Text(
            "Your notes and search already work. To ask questions, SeBrain needs a language model on this phone.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Step("1", "Download ${chat.fileName} (about $CHAT_SIZE) from the official page:\n$CHAT_PAGE")
        Step("2", "Tap IMPORT FROM FILE and choose it in the file picker. SeBrain checks its fingerprint (SHA-256) before using it. Keep about $FREE_SPACE free.")
        Text(
            "Or download it inside the app under MODELS. Optional, for search by meaning: " +
                "${ModelFiles.EMBEDDING_NPU.fileName} (about $SEARCH_SIZE) from $SEARCH_PAGE",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Dim,
        )
        (problem ?: state.modelHub.hubMessage)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Coral) }
        val busy = state.modelHub.hubBusy
        if (busy) Text("Copying and checking the file… this takes a minute or two for 3 GB.", style = MaterialTheme.typography.bodySmall, color = Palette.Dim)
        PrimaryAction(if (busy) "IMPORTING…" else "IMPORT FROM FILE", onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy)
        TextAction("Open the download page", onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CHAT_PAGE)))
            } catch (e: ActivityNotFoundException) {
                problem = "No browser is installed to open $CHAT_PAGE"
            }
        })
    }
}

@Composable
private fun Step(number: String, text: String) {
    Text("$number. $text", style = MaterialTheme.typography.bodyMedium)
}

private const val CHAT_SIZE = "3.2 GB"
private const val SEARCH_SIZE = "170 MB"
private const val FREE_SPACE = "4 GB"
private val CHAT_PAGE = "https://huggingface.co/${ModelFiles.LLM_E2B_TENSOR_G5.repo}"

// The NPU embedding build's repository (see the comment on ModelFiles.EMBEDDING_NPU).
private const val SEARCH_PAGE = "https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm"
