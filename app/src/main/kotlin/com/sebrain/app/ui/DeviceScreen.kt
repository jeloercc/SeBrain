// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sebrain.app.profile.DeviceSpec
import com.sebrain.app.profile.Hardware
import com.sebrain.app.profile.ModelAdvice
import com.sebrain.app.profile.ModelAdvisor
import com.sebrain.app.profile.Role

/** Profile › Device & models: what this phone has and which models suit it. */
@Composable
fun DeviceScreen(state: AppState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeader("Profile › Device & models", onBack)
        ModelAdviceList(state)
    }
}

/** The detected phone, the advice for it, and the download or import of each model. */
@Composable
fun ModelAdviceList(state: AppState, setupOnly: Boolean = false) {
    val context = LocalContext.current
    val hub = state.modelHub
    val spec = remember(context, LocalWindowInfo.current.isWindowFocused, hub.hubBusy, hub.installed) {
        DeviceSpec.current(context)
    }
    val adviceList = if (setupOnly) ModelAdvisor.forSetup(spec) else ModelAdvisor.advise(spec)
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(hub::importFile) }
    LaunchedEffect(Unit) { hub.refreshInstalled() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!setupOnly) DetectedDevice(spec)
        val busy = hub.hubBusy || hub.downloadProgress != null
        adviceList.forEach { advice ->
            AdviceCard(
                advice = advice,
                installed = hub.installed.any { it.fileName == advice.model.fileName },
                storageWarning = remember(advice.model, spec.freeBytes, busy) {
                    hub.storageWarning(advice.model, freeBytes = spec.freeBytes)
                },
                busy = busy,
                onDownload = { hub.prepareDownload(advice.model) },
                onImport = { importPicker.launch(arrayOf("*/*")) },
            )
        }
        val progress = hub.downloadProgress
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, color = Palette.Coral, modifier = Modifier.fillMaxWidth())
            Text("Downloading… ${(progress * PERCENT).toInt()}%", style = MaterialTheme.typography.bodySmall, color = Palette.Dim)
        } else if (hub.hubBusy) {
            LinearProgressIndicator(color = Palette.Coral, modifier = Modifier.fillMaxWidth())
        }
        hub.hubMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Dim) }
    }

    hub.pendingDownload?.let { file ->
        AlertDialog(
            onDismissRequest = hub::cancelDownload,
            title = { Text("Download ${file.fileName}?") },
            text = {
                Text(
                    "${Formatter.formatShortFileSize(context, file.sizeBytes)} from huggingface.co/${file.repo}. Wi-Fi is recommended. " +
                        "The file is checked against the SHA-256 pinned in SeBrain before it is used.",
                )
            },
            confirmButton = { TextButton(onClick = hub::confirmDownload) { Text("DOWNLOAD") } },
            dismissButton = { TextButton(onClick = hub::cancelDownload) { Text("CANCEL") } },
        )
    }
}

@Composable
private fun DetectedDevice(spec: DeviceSpec) {
    Column(
        Modifier.fillMaxWidth().clip(CardCut).background(Palette.Panel).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionLabel("Detected")
        Text(
            "${spec.model} · ${spec.soc} · ${formatBytes(spec.totalRamBytes)} memory · ${formatBytes(spec.freeBytes)} free",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            if (ModelAdvisor.hasTensorNpu(spec)) {
                "The recommended chat and search models run on the Tensor NPU."
            } else {
                "Search by meaning uses the CPU. Chat tries the GPU, then the CPU."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Dim,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdviceCard(
    advice: ModelAdvice,
    installed: Boolean,
    storageWarning: String?,
    busy: Boolean,
    onDownload: () -> Unit,
    onImport: () -> Unit,
) {
    val context = LocalContext.current
    var linkError by remember(advice.model) { mutableStateOf<String?>(null) }
    val emphasized = advice.recommended
    val frame = if (emphasized) Modifier.clip(CardCut).background(Palette.PanelHigh) else Modifier.border(1.dp, Palette.Line)
    Column(Modifier.fillMaxWidth().then(frame).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                if (advice.role == Role.SEARCH) "Optional search by meaning" else "Chat · ${advice.model.description}",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (emphasized) Palette.Bone else Palette.Dim,
                modifier = Modifier.weight(1f),
            )
            Tag(advice.hardware.name, filled = if (emphasized) hardwareColor(advice.hardware) else null)
        }
        Text(advice.reason, style = MaterialTheme.typography.bodySmall, color = if (emphasized) Palette.Bone else Palette.Dim)
        val size = advice.model.sizeBytes?.let { " · ${Formatter.formatShortFileSize(context, it)}" }.orEmpty()
        Text(advice.model.fileName + size, style = MaterialTheme.typography.bodySmall)
        if (!installed && storageWarning != null) {
            Text(storageWarning, style = MaterialTheme.typography.bodySmall, color = Palette.Coral)
        }
        if (installed) {
            SectionLabel("Installed")
        } else {
            if (emphasized) SectionLabel("Recommended")
            if (!busy) FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (advice.model.repo != null) TextAction("Download", onDownload)
                TextAction("Import from file", onImport, color = Palette.Dim)
            }
            advice.model.repo?.let { repo ->
                TextAction("Open download page", onClick = {
                    val url = "https://huggingface.co/$repo"
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (_: ActivityNotFoundException) {
                        linkError = "Open $url in a browser."
                    }
                })
            }
            linkError?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun hardwareColor(hardware: Hardware) = when (hardware) {
    Hardware.NPU -> Palette.Olive
    Hardware.GPU -> Palette.Bone
    Hardware.CPU -> Palette.Dim
}

private const val PERCENT = 100
