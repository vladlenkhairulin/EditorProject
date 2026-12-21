package com.by.syncope28.arnotes.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.by.syncope28.arnotes.data.remote.MAX_SCENE_NAME_LENGTH

@Composable
fun SceneListRoute(
    viewModel: SceneListViewModel,
    ownerId: String?,
    onCreateScene: (String) -> Unit,
    onOpenScene: (String) -> Unit
) {
    val list by viewModel.state.collectAsStateWithLifecycle()
    var sceneName by rememberSaveable(ownerId) { mutableStateOf("") }
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refresh()
    }

    MainScreen(
        sceneName = sceneName,
        onSceneNameChange = { if (it.length <= MAX_SCENE_NAME_LENGTH) sceneName = it },
        onCreateScene = { onCreateScene(sceneName.trim()) },
        signedIn = ownerId != null,
        list = if (list.uid == ownerId) list else SceneListState(),
        onQueryChange = viewModel::changeQuery,
        onSort = viewModel::toggleSort,
        onOpenScene = onOpenScene,
        onRefresh = {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.refresh()
            }
        },
        onCancelSync = viewModel::cancelSync,
        onLoadMore = viewModel::loadMore
    )
}
