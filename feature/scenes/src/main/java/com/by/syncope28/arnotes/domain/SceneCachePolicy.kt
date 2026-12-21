package com.by.syncope28.arnotes.domain

internal const val SCENE_CACHE_MAX_AGE = 15 * 60 * 1_000L

internal fun cacheIsStale(syncedAt: Long?, now: Long = System.currentTimeMillis()): Boolean =
    syncedAt == null || now < syncedAt || now - syncedAt >= SCENE_CACHE_MAX_AGE
