// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.app.ui

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sebrain.app.SeBrainApp
import com.sebrain.core.ml.KnownModel
import com.sebrain.core.net.HubFile
import com.sebrain.core.net.HubModel
import com.sebrain.core.net.HuggingFaceClient
import com.sebrain.core.net.TailnetGateway
import java.io.IOException
import kotlin.concurrent.thread

/**
 * The Models screen: the models installed on the phone, and finding, downloading or importing
 * one from Hugging Face. Downloads go through [TailnetGateway], the app's only network path.
 */
class ModelHubState(
    private val app: SeBrainApp,
    private val gateway: TailnetGateway,
    private val onMain: (() -> Unit) -> Unit,
) {
    private val hub = HuggingFaceClient(gateway)

    var installed by mutableStateOf(emptyList<KnownModel>())
        private set
    var semanticSearch by mutableStateOf(false)
        private set
    var hubModels by mutableStateOf<List<HubModel>?>(null)
        private set
    var hubRepo by mutableStateOf<String?>(null)
        private set
    var hubFiles by mutableStateOf(emptyList<HubFile>())
        private set
    var hubBusy by mutableStateOf(false)
        private set
    var hubMessage by mutableStateOf<String?>(null)
        private set
    var downloadProgress by mutableStateOf<Float?>(null)
        private set
    val online: Boolean get() = gateway.isAvailable
    val tailscale: Boolean get() = gateway.isTailscaleUp

    fun refreshInstalled() {
        installed = app.models.installed()
        semanticSearch = app.embedder.isAvailable
    }

    fun searchHub(words: String) = network({ hub.search(words) }) {
        hubModels = it
        hubRepo = null
        hubMessage = if (it.isEmpty()) "No repository found" else null
    }

    fun openRepo(repo: String) = network({ hub.files(repo) }) {
        hubRepo = repo
        hubFiles = it
        hubMessage = if (it.isEmpty()) "$repo has no .litertlm file" else null
    }

    fun closeRepo() {
        hubRepo = null
    }

    /** One download at a time: two of the same file must never run together. */
    fun download(file: HubFile) {
        if (downloadProgress != null) {
            hubMessage = "A download is already running. Wait for it to finish."
            return
        }
        val model = KnownModel(file.fileName, file.sha256, "${file.repo.substringAfterLast('/')} · ${file.fileName}", file.repo)
        storageWarning(model, file.sizeBytes)?.let {
            hubMessage = it
            return
        }
        downloadProgress = 0f
        var shown = 0L
        // Keeps the network and the CPU on while the phone is locked.
        com.sebrain.app.ModelDownloadService.start(app)
        network({
            hub.download(file, app.models.file(model)) { done, total ->
                if (done - shown > PROGRESS_STEP) {
                    shown = done
                    com.sebrain.app.ModelDownloadService.progress(app, (done * PERCENT / total).toInt())
                    onMain { downloadProgress = done.toFloat() / total }
                }
            }
            // A file that fails this check is not left installed.
            runCatching { app.models.trust(model) }.onFailure { app.models.remove(model) }.getOrThrow()
        }, onFinally = {
            downloadProgress = null
            com.sebrain.app.ModelDownloadService.stop(app)
        }) {
            hubMessage = "Installed ${model.fileName}"
            refreshInstalled()
            app.requestImport()
        }
    }

    /** A known model waiting for the user to confirm its download size. */
    var pendingDownload by mutableStateOf<HubFile?>(null)
        private set

    /** Looks up [model] in its repository; the download starts only after [confirmDownload]. */
    fun prepareDownload(model: KnownModel) {
        storageWarning(model)?.let {
            hubMessage = it
            return
        }
        val repo = model.repo ?: run {
            hubMessage = "${model.description} is installed from a file: use IMPORT FROM FILE"
            return
        }
        network({ hub.files(repo) }) { files ->
            val file = files.firstOrNull { it.fileName == model.fileName && it.sha256 == model.sha256 }
            if (file == null) hubMessage = "${model.fileName} in $repo no longer matches the pinned file" else pendingDownload = file
        }
    }

    fun confirmDownload() {
        pendingDownload?.let(::download)
        pendingDownload = null
    }

    fun cancelDownload() {
        pendingDownload = null
    }

    fun storageWarning(model: KnownModel, sizeBytes: Long? = model.sizeBytes, freeBytes: Long = app.filesDir.usableSpace): String? {
        if (sizeBytes == null) return null
        val shortfall = HuggingFaceClient.downloadShortfall(app.models.file(model), sizeBytes, freeBytes)
        return if (shortfall > 0) spaceMessage(shortfall) else null
    }

    private fun spaceMessage(shortfall: Long) =
        "Free up ${Formatter.formatShortFileSize(app, shortfall)} more for this model. You can keep using notes and word search."

    fun importFile(uri: Uri) = network({
        app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { asset ->
            val shortfall = asset.length - app.filesDir.usableSpace
            if (shortfall > 0) throw IOException(spaceMessage(shortfall))
            app.models.import(asset.createInputStream())
        }
    }) { model ->
        hubMessage = if (model != null) "Imported ${model.description}" else "That file is not a known model"
        refreshInstalled()
        app.requestImport()
    }

    fun remove(model: KnownModel) {
        app.models.remove(model)
        refreshInstalled()
    }

    private fun <T> network(work: () -> T, onFinally: () -> Unit = {}, onSuccess: (T) -> Unit) {
        hubBusy = true
        hubMessage = null
        thread {
            val result = runCatching(work)
            onMain {
                hubBusy = false
                onFinally()
                result.onSuccess(onSuccess).onFailure { hubMessage = it.message ?: it.javaClass.simpleName }
            }
        }
    }

    private companion object {
        const val PROGRESS_STEP = 8L * 1024 * 1024
        const val PERCENT = 100
    }
}
