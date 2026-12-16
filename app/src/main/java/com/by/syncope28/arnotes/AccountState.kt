package com.by.syncope28.arnotes

internal data class AccountState(
    val uid: String? = null,
    val email: String? = null,
    val busy: Boolean = false,
    val error: Int? = null
)
