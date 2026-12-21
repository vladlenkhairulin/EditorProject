package com.by.syncope28.arnotes.domain

import com.by.syncope28.arnotes.model.Note
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class SearchNotes @Inject constructor() {
    suspend operator fun invoke(notes: List<Note>, query: String, alphabetical: Boolean): List<Note> =
        withContext(Dispatchers.Default) {
            val matching = notes.filter { note ->
                ensureActive()
                note.text.contains(query, ignoreCase = true)
            }
            if (alphabetical) {
                matching.sortedWith { first, second ->
                    ensureActive()
                    String.CASE_INSENSITIVE_ORDER.compare(first.text, second.text)
                }
            } else {
                matching
            }
        }
}
