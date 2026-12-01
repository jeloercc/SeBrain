// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.app

import com.sebrain.app.profile.DeviceSpec
import com.sebrain.app.profile.ModelAdvisor
import com.sebrain.cognition.Extraction
import java.time.Instant
import java.time.ZoneId

/** The model work both cognition paths share (vault open, and phone locked): run on [SeBrainApp.chatThread]. */
internal object CognitionModel {
    /** The user opened the app during an extraction. */
    class Yield : RuntimeException()

    /** The loaded model, or the one recommended for this phone; its file name, or null if none loads. */
    fun ensure(app: SeBrainApp): String? {
        app.chat.loaded?.let { return it.fileName }
        for (model in ModelAdvisor.preferred(DeviceSpec.current(app), app.chat.languageModels())) {
            if (runCatching { app.chat.load(model) }.isSuccess) return model.fileName
        }
        return null
    }

    /**
     * One capture's extraction with the loaded model. Throws [Yield] if the user came back; any
     * other exception is an engine error, not an extraction failure, and the capture stays pending.
     */
    fun extract(app: SeBrainApp, text: String, capturedAt: String, timeZone: String): Extraction.Result =
        Extraction.extract(text, Instant.parse(capturedAt), zone(timeZone)) { message ->
            val reply = app.chat.structured(Extraction.SYSTEM, message, Extraction.SCHEMA, Extraction.MAX_TOKENS, Extraction::inWhitespaceLoop)
            if (reply.cancelled) throw Yield()
            Extraction.Reply(reply.text, reply.cut)
        }

    private fun zone(id: String): ZoneId = runCatching { ZoneId.of(id) }.getOrDefault(ZoneId.of("UTC"))
}
