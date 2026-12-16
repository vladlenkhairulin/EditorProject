package com.by.syncope28.arnotes.data.remote

import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.model.SceneSummary
import kotlinx.serialization.Serializable

internal data class CloudScene(val summary: SceneSummary, val notes: List<Note>, val version: String)

@Serializable
internal data class FirestoreRow(val document: FirestoreDocument? = null)

@Serializable
internal data class FirestoreCommit(val writeResults: List<FirestoreWriteResult>)

@Serializable
internal data class FirestoreWriteResult(val updateTime: String)

@Serializable
internal data class FirestoreDocument(
    val name: String,
    val fields: Map<String, FirestoreValue>,
    val updateTime: String? = null
) {
    fun summary(): SceneSummary {
        val id = name.substringAfterLast('/')
        val title = fields["name"]?.stringValue
        if (id.isBlank() || title.isNullOrBlank()) invalidData()
        return SceneSummary(id, title)
    }

    fun scene(): CloudScene {
        val values = fields["notes"]?.let { it.arrayValue?.values ?: invalidData() }.orEmpty()
        val savedNotes = values.map { value ->
            val note = value.mapValue?.fields ?: invalidData()
            val id = note["id"]?.stringValue ?: invalidData()
            val text = note["text"]?.stringValue ?: invalidData()
            Note(id, text)
        }
        return CloudScene(summary(), savedNotes, updateTime ?: invalidData())
    }
}

@Serializable
internal data class FirestoreValue(
    val stringValue: String? = null,
    val arrayValue: FirestoreArray? = null,
    val mapValue: FirestoreMap? = null
)

@Serializable
internal data class FirestoreArray(val values: List<FirestoreValue> = emptyList())

@Serializable
internal data class FirestoreMap(val fields: Map<String, FirestoreValue>)
