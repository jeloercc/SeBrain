// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.app

import android.app.KeyguardManager
import android.util.Log
import com.sebrain.cognition.CognitionBudget
import com.sebrain.cognition.LockedCognition
import com.sebrain.core.crypto.OutboxKey
import java.util.concurrent.ExecutionException

/**
 * A CognitionWorker run while the phone is locked, in Balanced mode: it extracts captures from
 * the queue into the encrypted outbox ([LockedCognition]) and never touches the vault, whose key
 * cannot be unwrapped while locked. Same limits as a vault run: charging, [CognitionBudget], one
 * capture per step on the chat thread, and it steps aside when the app comes on screen.
 *
 * It logs counts, times and the lock state (`deviceLocked`), never text or ids.
 */
internal class LockedCognitionRun(private val app: SeBrainApp, private val isStopped: () -> Boolean) {
    private val keyguard = app.getSystemService(KeyguardManager::class.java)
    private val cognition = LockedCognition(app.queue, app.outbox, { app.outboxKey.publicKeyOrNull() }, OutboxKey.KEY_ID)

    /** Thrown inside [LockedCognition.next] when no model loads. */
    private class NoModel : RuntimeException()

    /** Returns how the run ended: a [LockedCognition.Step], a [CognitionBudget.Stop], or YIELDED, UNLOCKED, NO_MODEL, ENGINE_ERROR, STOPPED. */
    fun run(): String {
        val start = System.nanoTime()
        Log.i(TAG, "cognition locked run start deviceLocked=${locked()} queue=${app.queue.size()} outbox=${app.outbox.size()}")
        val loadedBefore = app.chatThread.submit<Boolean> { app.chat.loaded != null }.get()
        var budget = CognitionBudget()
        var processed = 0
        val ending: String
        while (true) {
            if (isStopped()) {
                ending = "STOPPED"
                break
            }
            budget.stopBefore(elapsedMs(start))?.let { stop ->
                ending = stop.name
                break
            }
            if (app.uiActive) {
                ending = "YIELDED"
                break
            }
            // Unlocked: the vault can open, so the vault run takes over (it merges the outbox first).
            if (!locked()) {
                ending = UNLOCKED
                break
            }
            val stepStart = System.nanoTime()
            val outcome = try {
                app.chatThread.submit<LockedCognition.Outcome> { cognition.next(::extract) }.get()
            } catch (e: ExecutionException) {
                ending = when (e.cause) {
                    is NoModel -> "NO_MODEL"
                    is CognitionModel.Yield -> "YIELDED"
                    else -> "ENGINE_ERROR:${e.cause?.javaClass?.simpleName}"
                }
                break
            }
            val ms = elapsedMs(stepStart)
            Log.i(TAG, "cognition locked capture n=${processed + 1} step=${outcome.step} status=${outcome.status} ms=$ms deviceLocked=${locked()}")
            if (outcome.step != LockedCognition.Step.DONE && outcome.step != LockedCognition.Step.DROPPED) {
                ending = outcome.step.name
                break
            }
            processed++
            budget = budget.record(ms)
        }
        if (!loadedBefore) app.chatThread.submit { if (!app.uiActive) app.chat.close() }.get()
        Log.i(
            TAG,
            "cognition locked run done processed=$processed ending=$ending deviceLocked=${locked()} " +
                "queue=${app.queue.size()} outbox=${app.outbox.size()} total=${elapsedMs(start)} ms",
        )
        return ending
    }

    private fun extract(payload: com.sebrain.core.crypto.CapturePayload): LockedCognition.Extracted {
        val model = CognitionModel.ensure(app) ?: throw NoModel()
        return LockedCognition.Extracted(CognitionModel.extract(app, payload.text, payload.capturedAt, payload.timeZone), model)
    }

    private fun locked() = keyguard.isDeviceLocked

    private fun elapsedMs(since: Long) = (System.nanoTime() - since) / 1_000_000L

    companion object {
        private const val TAG = "SEBRAIN_COGNITION"

        /** The device unlocked during the run. */
        const val UNLOCKED = "UNLOCKED"
    }
}
