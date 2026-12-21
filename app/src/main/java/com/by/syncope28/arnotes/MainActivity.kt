package com.by.syncope28.arnotes

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.by.syncope28.arnotes.data.remote.MAX_SCENE_NAME_LENGTH
import com.by.syncope28.arnotes.ui.account.AccountSection
import com.by.syncope28.arnotes.ui.account.AccountViewModel
import com.by.syncope28.arnotes.ui.app.AppScreenContainer
import com.by.syncope28.arnotes.ui.app.AppViewModel
import com.by.syncope28.arnotes.ui.app.ColorChoiceScreen
import com.by.syncope28.arnotes.ui.home.MainScreen
import com.by.syncope28.arnotes.ui.home.SceneListState
import com.by.syncope28.arnotes.ui.home.SceneListViewModel
import com.by.syncope28.arnotes.ui.theme.ARNotesTheme
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()
    private val accountViewModel: AccountViewModel by viewModels()
    private val sceneListViewModel: SceneListViewModel by viewModels()
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        sceneListViewModel.refresh()
    }
    private var sceneName by mutableStateOf("")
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
            val sceneList by sceneListViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(account.uid) {
                sceneName = ""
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
                            MainScreen(
                                sceneName = sceneName,
                                onSceneNameChange = {
                                    if (it.length <= MAX_SCENE_NAME_LENGTH) sceneName = it
                                },
                                onCreateScene = {
                                    openScene(UUID.randomUUID().toString(), sceneName.trim(), darkTheme, dynamicColor)
                                },
                                signedIn = account.uid != null,
                                list = if (sceneList.uid == account.uid) sceneList else SceneListState(),
                                onQueryChange = sceneListViewModel::changeQuery,
                                onSort = sceneListViewModel::toggleSort,
                                onOpenScene = { openScene(it, null, darkTheme, dynamicColor) },
                                onRefresh = ::refreshScenes,
                                onCancelSync = sceneListViewModel::cancelSync,
                                onLoadMore = sceneListViewModel::loadMore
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

    private fun refreshScenes() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            sceneListViewModel.refresh()
        }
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
