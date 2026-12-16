package com.by.syncope28.arnotes

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.deeplink.DeepLinkRequest
import androidx.navigation3.runtime.deeplink.DeepLinkUri
import androidx.navigation3.runtime.deeplink.UriDeepLinkMatcher
import androidx.navigation3.runtime.deeplink.withBackStack
import com.by.syncope28.arnotes.ui.theme.ARNotesTheme
import kotlinx.serialization.serializer

class SceneActivity : ComponentActivity() {
    private val sceneViewModel: SceneViewModel by viewModels()
    private val appViewModel: AppViewModel by viewModels()

    private val noteLinkMatcher = UriDeepLinkMatcher(
        DeepLinkUri(SceneKeys.NOTE_LINK_PATTERN),
        serializer<NoteLink>()
    ).withBackStack { match ->
        listOf(NoteList, NoteDetail(match.key.noteId))
    }

    private val repository by lazy { SceneRepository(applicationContext) }
    private var curSceneId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appViewModel.loadSettings(this)
        Log.d(SceneKeys.LOG_TAG, SceneKeys.LOG_ON_CREATE)
        val link = intent.data
        val noteLink = if (intent.action == Intent.ACTION_VIEW && link != null) {
            val request = DeepLinkRequest(uri = DeepLinkUri(link.toString()))
            noteLinkMatcher.match(request)
        } else {
            null
        }
        val newSceneName = if (link == null) intent.getStringExtra(SceneKeys.EXTRA_SCENE_NAME) else null
        val fromCloud = link == null && intent.getBooleanExtra(SceneKeys.EXTRA_CLOUD_SCENE, false)
        val sceneId = if (link == null) {
            intent.getStringExtra(SceneKeys.EXTRA_SCENE_ID)?.takeIf { fromCloud || newSceneName != null }
        } else {
            noteLink?.key?.sceneId ?: link.pathSegments.takeIf {
                link.scheme == SceneKeys.LINK_SCHEME && link.host == SceneKeys.LINK_HOST &&
                    it.size == 2 && it[0] == SceneKeys.SCENE
            }?.get(1)
        }
        curSceneId = sceneId.orEmpty()
        val initialBackStack = noteLink?.backStack ?: listOf(NoteList)
        fun loadScene(retry: Boolean = false) {
            sceneViewModel.loadScene(
                repository = repository,
                fromCloud = fromCloud,
                sceneId = sceneId,
                newSceneName = newSceneName,
                missingMessage = getString(if (link == null) R.string.scene_not_found else R.string.link_invalid),
                loadError = getString(R.string.cannot_load_scene),
                retry = retry,
                messageFor = applicationContext::getString
            )
        }
        loadScene()

        setContent {
            val appState by appViewModel.uiState.collectAsStateWithLifecycle()
            val systemDarkTheme = isSystemInDarkTheme()
            LaunchedEffect(systemDarkTheme) {
                appViewModel.refreshSettings(systemDarkTheme)
            }
            val darkTheme = appState.darkTheme ?: systemDarkTheme
            val dynamicColor = appState.dynamicColor
            ARNotesTheme (
                darkTheme = darkTheme,
                dynamicColor = dynamicColor
            ){
                AppScreenContainer(
                    viewModel = appViewModel,
                    onShareProfile = { link ->
                        shareLink(link, getString(R.string.share_profile))
                    }
                ) {
                    SceneScreenContainer(
                        viewModel = sceneViewModel,
                        initialBackStack = initialBackStack,
                        onShare = {
                            shareScene()
                        },
                        onShareNote = { noteId ->
                            shareNote(noteId)
                        },
                        onRetry = { loadScene(true) },
                        onHome = {
                            if (!fromCloud) {
                                val homeIntent = Intent(this@SceneActivity, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                    .putExtra(SceneKeys.EXTRA_OPEN_HOME, true)
                                startActivity(homeIntent)
                            }
                            finish()
                        },
                        onBack = {
                            finish()
                        }
                    )
                }
            }
        }
    }

    private fun saveScene() {
        if (!sceneViewModel.isLocalScene) return
        val state = sceneViewModel.uiState.value
        if (state.result !is SceneResult.Content && state.result != SceneResult.Empty) {
            return
        }
        repository.saveNotes(curSceneId, sceneViewModel.currentNotes())
        Log.d(SceneKeys.LOG_TAG, getString(R.string.scene_saved))
    }

    private fun shareScene() {
        val link = "${SceneKeys.SCENE_LINK_PREFIX}$curSceneId"
        shareLink(link, getString(R.string.share_scene))
    }

    private fun shareNote(noteId: String) {
        saveScene()
        val sceneId = Uri.encode(curSceneId)
        val link = "${SceneKeys.SCENE_LINK_PREFIX}$sceneId/${SceneKeys.NOTE}/${Uri.encode(noteId)}"
        shareLink(link)
    }

    private fun shareLink(link: String, title: String? = null) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = SceneKeys.SHARE_MIME_TYPE
            putExtra(
                Intent.EXTRA_TEXT,
                link
            )
        }
        startActivity(Intent.createChooser(shareIntent, title))
    }


    override fun onStart() {
        super.onStart()
        Log.d(SceneKeys.LOG_TAG, SceneKeys.LOG_ON_START)
    }

    override fun onResume() {
        super.onResume()
        appViewModel.refreshSettings()
        Log.d(SceneKeys.LOG_TAG, SceneKeys.LOG_ON_RESUME)
    }

    override fun onPause() {
        super.onPause()
        Log.d(SceneKeys.LOG_TAG, SceneKeys.LOG_ON_PAUSE)
    }

    override fun onStop() {
        super.onStop()
        if (curSceneId.isNotEmpty()) saveScene()
        Log.d(SceneKeys.LOG_TAG, SceneKeys.LOG_ON_STOP)
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(SceneKeys.LOG_TAG, SceneKeys.LOG_ON_DESTROY)
    }
}
