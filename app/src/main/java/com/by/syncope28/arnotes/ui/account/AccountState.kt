package com.by.syncope28.arnotes.ui.account

internal data class AccountState(
    val uid: String? = null,
    val email: String? = null,
    val busy: Boolean = false,
    val error: Int? = null
)
