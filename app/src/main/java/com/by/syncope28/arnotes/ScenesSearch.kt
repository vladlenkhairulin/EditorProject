package com.by.syncope28.arnotes

import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal data class SceneSummary(val id: String, val name: String)
internal data class SceneCursor(val name: String, val document: String)
internal data class ScenePage(val detailedScenes: List<CloudScene>, val next: SceneCursor?) {
    val scenes: List<SceneSummary>
        get() = detailedScenes.map { it.summary }
}

internal const val PAGE_SIZE = 5
internal const val MAX_SCENE_NAME_LENGTH = 120

internal fun sceneQuery(query: String, ascending: Boolean, after: SceneCursor?) = buildJsonObject {
    putJsonObject("structuredQuery") {
        putJsonObject("select") {
            putJsonArray("fields") {
                addJsonObject { put("fieldPath", "name") }
                addJsonObject { put("fieldPath", "nameSearch") }
                addJsonObject { put("fieldPath", "notes") }
            }
        }
        putJsonArray("from") { addJsonObject { put("collectionId", "scenes") } }
        val prefix = query.trim().lowercase()
        if (prefix.isNotEmpty()) {
            putJsonObject("where") {
                putJsonObject("compositeFilter") {
                    put("op", "AND")
                    putJsonArray("filters") {
                        add(nameFilter("GREATER_THAN_OR_EQUAL", prefix))
                        prefixEnd(prefix)?.let { add(nameFilter("LESS_THAN", it)) }
                    }
                }
            }
        }
        val direction = if (ascending) "ASCENDING" else "DESCENDING"
        putJsonArray("orderBy") {
            for (field in listOf("nameSearch", "__name__")) {
                addJsonObject {
                    putJsonObject("field") { put("fieldPath", field) }
                    put("direction", direction)
                }
            }
        }
        put("limit", PAGE_SIZE + 1)
        if (after != null) {
            putJsonObject("startAt") {
                put("before", false)
                putJsonArray("values") {
                    add(stringValue(after.name))
                    addJsonObject { put("referenceValue", after.document) }
                }
            }
        }
    }
}

internal fun stringValue(value: String) = buildJsonObject { put("stringValue", value) }

private fun prefixEnd(prefix: String): String? {
    var end = prefix.length
    while (end > 0) {
        val point = prefix.codePointBefore(end)
        end -= Character.charCount(point)
        if (point < Character.MAX_CODE_POINT) {
            val next = if (point == 0xD7FF) 0xE000 else point + 1
            return prefix.substring(0, end) + String(Character.toChars(next))
        }
    }
    return null
}

private fun nameFilter(operator: String, name: String) = buildJsonObject {
    putJsonObject("fieldFilter") {
        putJsonObject("field") { put("fieldPath", "nameSearch") }
        put("op", operator)
        put("value", stringValue(name))
    }
}
