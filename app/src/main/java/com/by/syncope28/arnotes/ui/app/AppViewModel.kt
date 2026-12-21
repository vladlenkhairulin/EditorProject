package com.by.syncope28.arnotes.ui.app

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.by.syncope28.arnotes.core.settings.AppSettings
import com.by.syncope28.arnotes.R
import com.by.syncope28.arnotes.SceneKeys
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class AppViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val settings: AppSettings
) : ViewModel() {
    private var savedNickname = ""
    private val _uiState = MutableStateFlow(
        AppUiState(
            nickname = savedStateHandle[SceneKeys.NICKNAME_KEY] ?: "",
            profileFromLink = savedStateHandle[SceneKeys.PROFILE_FROM_LINK_KEY] ?: false
        )
    )
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settings.values.collect { saved ->
                savedNickname = saved.nickname
                _uiState.update {
                    it.copy(
                        darkTheme = saved.darkTheme,
                        dynamicColor = saved.dynamicColor ?: false,
                        nickname = savedStateHandle[SceneKeys.NICKNAME_KEY] ?: saved.nickname,
                        settingsLoaded = true,
                        hasColorChoice = saved.dynamicColor != null
                    )
                }
            }
        }
    }

    fun systemThemeChanged(systemDarkTheme: Boolean) {
        changeSettings { settings.followSystemThemeIfChanged(systemDarkTheme) }
    }

    fun changeDarkTheme(value: Boolean, systemDarkTheme: Boolean) {
        changeSettings { settings.setDarkTheme(value, systemDarkTheme) }
    }

    fun changeDynamicColor(value: Boolean) {
        changeSettings { settings.setDynamicColor(value) }
    }

    private fun changeSettings(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
            } catch (error: IOException) {
                Log.e(SceneKeys.LOG_TAG, "Could not save app settings", error)
            }
        }
    }

    fun changeNickname(value: String) {
        if (_uiState.value.profileFromLink) return
        val nickname = value.take(SceneKeys.MAX_NICKNAME_LENGTH)
        savedStateHandle[SceneKeys.NICKNAME_KEY] = nickname
        _uiState.update { it.copy(nickname = nickname, profileMessage = null) }
    }

    fun saveProfile() {
        val state = _uiState.value
        if (state.nickname.isBlank() || state.profileFromLink) return
        viewModelScope.launch {
            try {
                settings.saveNickname(state.nickname)
                val current = _uiState.value
                if (!current.profileFromLink && current.nickname == state.nickname) {
                    savedStateHandle.remove<String>(SceneKeys.NICKNAME_KEY)
                    _uiState.update { it.copy(profileMessage = R.string.profile_saved) }
                }
            } catch (error: IOException) {
                Log.e(SceneKeys.LOG_TAG, "Could not save profile", error)
                _uiState.update {
                    if (it.profileFromLink || it.nickname != state.nickname) it
                    else it.copy(profileMessage = R.string.profile_save_error)
                }
            }
        }
    }

    fun profileLink(): String {
        val nickname = Uri.encode(_uiState.value.nickname)
        return "${SceneKeys.PROFILE_LINK}?${SceneKeys.NICKNAME_KEY}=$nickname"
    }

    fun openProfileLink(uri: Uri) {
        val nickname = uri.getQueryParameter(SceneKeys.NICKNAME_KEY).orEmpty()
        val valid = uri.scheme == SceneKeys.LINK_SCHEME && uri.host == SceneKeys.LINK_HOST && uri.path == SceneKeys.PROFILE_PATH && nickname.isNotBlank() && nickname.length <= SceneKeys.MAX_NICKNAME_LENGTH
        val linkedNickname = if (valid) nickname else ""
        savedStateHandle[SceneKeys.NICKNAME_KEY] = linkedNickname
        savedStateHandle[SceneKeys.PROFILE_FROM_LINK_KEY] = true
        _uiState.update {
            it.copy(
                nickname = linkedNickname, profileFromLink = true, profileMessage = if (valid) null else R.string.profile_link_error
            )
        }
    }

    fun closeProfileLink() {
        if (!_uiState.value.profileFromLink) return
        savedStateHandle.remove<String>(SceneKeys.NICKNAME_KEY)
        savedStateHandle.remove<Boolean>(SceneKeys.PROFILE_FROM_LINK_KEY)
        _uiState.update {
            it.copy(nickname = savedNickname, profileFromLink = false, profileMessage = null)
        }
    }
}
