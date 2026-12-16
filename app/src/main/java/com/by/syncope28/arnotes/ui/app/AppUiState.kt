package com.by.syncope28.arnotes.ui.app

data class AppUiState(
    val darkTheme: Boolean? = null,
    val dynamicColor: Boolean = false,
    val nickname: String = "",
    val profileFromLink: Boolean = false,
    val profileMessage: Int? = null,
    val settingsLoaded: Boolean = false,
    val hasColorChoice: Boolean = false
)
