// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.cognition

import java.util.UUID
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * What locked-phone cognition produced for one capture: its extraction, or the failure's code.
 * It travels in an outbox entry (encrypted to K_outbox) until the merge writes it to the vault.
 * Embeddings are not carried: captures reach the queue only after their import, which already
 * stored their vectors.
 */
data class OutboxEntry(
    val segmentId: UUID,
    /** `ok`, `ok_retry` or `failed`, as in `capture.extraction_status`. */
    val status: String,
    val attempts: Int,
    /** Set only when [status] is `failed`. */
    val failureCode: String?,
    /** Set only when [status] is not `failed`. */
    val fields: Extraction.Fields?,
    val model: String,
    val extractedAt: String,
) {
    init {
        require((status == STATUS_FAILED) == (fields == null)) { "Fields go with a successful extraction only" }
        require((status == STATUS_FAILED) == (failureCode != null)) { "A failure code goes with a failure only" }
    }

    fun encode(): ByteArray {
        val json = JSONObject()
            .put("schema", SCHEMA)
            .put("segment_id", segmentId.toString())
            .put("status", status)
            .put("attempts", attempts)
            .put("failure_code", failureCode ?: JSONObject.NULL)
            .put("model", model)
            .put("extracted_at", extractedAt)
        fields?.let { f ->
            json.put(
                "extraction",
                JSONObject()
                    .put("people", JSONArray(f.people)).put("dates", JSONArray(f.dates))
                    .put("topics", JSONArray(f.topics)).put("tasks", JSONArray(f.tasks))
                    .put("title", f.title),
            )
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    /** An entry written by a newer version. It is kept, not merged and not deleted. */
    class UnsupportedSchema(schema: Int) : Exception("Unsupported outbox entry schema $schema")

    companion object {
        const val SCHEMA = 1
        const val STATUS_OK = "ok"
        const val STATUS_OK_RETRY = "ok_retry"
        const val STATUS_FAILED = "failed"

        /** The entry for one extraction [result], as the unlocked worker would store it. */
        fun of(segmentId: UUID, result: Extraction.Result, model: String, extractedAt: String): OutboxEntry =
            when (val outcome = result.outcome) {
                is Extraction.Outcome.Valid -> OutboxEntry(
                    segmentId, if (result.attempts > 1) STATUS_OK_RETRY else STATUS_OK, result.attempts, null, outcome.fields, model, extractedAt,
                )
                is Extraction.Outcome.Invalid -> OutboxEntry(
                    segmentId, STATUS_FAILED, result.attempts, outcome.failure.code, null, model, extractedAt,
                )
            }

        /**
         * @throws UnsupportedSchema for a newer schema.
         * @throws IllegalArgumentException if the bytes are not a valid entry.
         */
        fun decode(bytes: ByteArray): OutboxEntry {
            val json = try {
                JSONObject(String(bytes, Charsets.UTF_8))
            } catch (e: JSONException) {
                throw IllegalArgumentException("Malformed outbox entry", e)
            }
            val schema = json.optInt("schema", -1)
            if (schema != SCHEMA) throw UnsupportedSchema(schema)
            return try {
                val extraction = json.optJSONObject("extraction")
                OutboxEntry(
                    segmentId = UUID.fromString(json.getString("segment_id")),
                    status = json.getString("status").also { require(it in STATUSES) { "Unknown status" } },
                    attempts = json.getInt("attempts"),
                    failureCode = if (json.isNull("failure_code")) null else json.getString("failure_code"),
                    fields = extraction?.let {
                        Extraction.Fields(
                            list(it.getJSONArray("people")), list(it.getJSONArray("dates")),
                            list(it.getJSONArray("topics")), list(it.getJSONArray("tasks")), it.getString("title"),
                        )
                    },
                    model = json.getString("model"),
                    extractedAt = json.getString("extracted_at"),
                )
            } catch (e: JSONException) {
                throw IllegalArgumentException("Malformed outbox entry", e)
            }
        }

        private val STATUSES = setOf(STATUS_OK, STATUS_OK_RETRY, STATUS_FAILED)

        private fun list(array: JSONArray): List<String> = (0 until array.length()).map(array::getString)
    }
}
