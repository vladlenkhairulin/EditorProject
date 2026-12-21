package com.by.syncope28.arnotes

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.by.syncope28.arnotes.ui.account.AccountSection
import com.by.syncope28.arnotes.ui.account.AccountViewModel
import com.by.syncope28.arnotes.ui.app.AppScreenContainer
import com.by.syncope28.arnotes.ui.app.AppViewModel
import com.by.syncope28.arnotes.ui.app.ColorChoiceScreen
import com.by.syncope28.arnotes.ui.home.SceneListRoute
import com.by.syncope28.arnotes.ui.home.SceneListViewModel
import com.by.syncope28.arnotes.ui.theme.ARNotesTheme
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()
    private val accountViewModel: AccountViewModel by viewModels()
    private val sceneListViewModel: SceneListViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openProfile = intent.action == Intent.ACTION_VIEW && intent.data?.path == SceneKeys.PROFILE_PATH
        val openHome = intent.getBooleanExtra(SceneKeys.EXTRA_OPEN_HOME, false)
        val uri = intent.data
        if (openProfile && savedInstanceState == null && uri != null) {
            appViewModel.openProfileLink(uri)
        }
        setContent {
            val appState by appViewModel.uiState.collectAsStateWithLifecycle()
            val account by accountViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(account.uid) {
                sceneListViewModel.changeAccount(account.uid)
            }
            val systemDarkTheme = isSystemInDarkTheme()
            LaunchedEffect(systemDarkTheme) {
                appViewModel.systemThemeChanged(systemDarkTheme)
            }
            val darkTheme = appState.darkTheme ?: systemDarkTheme
            val dynamicColor = appState.dynamicColor
            ARNotesTheme(
                darkTheme = darkTheme,
                dynamicColor = dynamicColor
            ) {
                when {
                    !appState.settingsLoaded -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    !openHome && !openProfile && !appState.hasColorChoice -> {
                        ColorChoiceScreen(onColorSelected = appViewModel::changeDynamicColor)
                    }

                    else -> {
                        AppScreenContainer(
                            viewModel = appViewModel,
                            openProfile = openProfile,
                            onShareProfile = { link ->
                                shareProfile(link)
                            },
                            accountContent = {
                                AccountSection(
                                    state = account,
                                    onRegister = accountViewModel::register,
                                    onSignIn = accountViewModel::signIn,
                                    onSignOut = accountViewModel::signOut
                                )
                            }
                        ) {
                            SceneListRoute(
                                viewModel = sceneListViewModel,
                                ownerId = account.uid,
                                onCreateScene = { name ->
                                    openScene(UUID.randomUUID().toString(), name, darkTheme, dynamicColor)
                                },
                                onOpenScene = { openScene(it, null, darkTheme, dynamicColor) }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        sceneListViewModel.refreshIfStale()
    }

    private fun openScene(id: String, name: String?, darkTheme: Boolean, dynamicColor: Boolean) {
        val intent = Intent(this, SceneActivity::class.java)
            .putExtra(SceneKeys.EXTRA_SCENE_ID, id)
            .putExtra(SceneKeys.EXTRA_CLOUD_SCENE, true)
            .putExtra(SceneKeys.EXTRA_DARK_THEME, darkTheme)
            .putExtra(SceneKeys.EXTRA_DYNAMIC_COLOR, dynamicColor)
        if (name != null) intent.putExtra(SceneKeys.EXTRA_SCENE_NAME, name)
        startActivity(intent)
    }

    private fun shareProfile(link: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = SceneKeys.SHARE_MIME_TYPE
            putExtra(Intent.EXTRA_TEXT, link)
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_profile)))
    }
}
