package com.by.syncope28.arnotes.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.by.syncope28.arnotes.model.SceneSummary
import com.by.syncope28.arnotes.feature.scenes.R
import com.by.syncope28.arnotes.ui.scene.SceneErrorUiState
import com.by.syncope28.arnotes.core.ui.AppSpacing
import kotlinx.coroutines.delay

@Composable
internal fun MainScreen(
    sceneName: String,
    onSceneNameChange: (String) -> Unit,
    onCreateScene: () -> Unit,
    signedIn: Boolean,
    list: SceneListState,
    onQueryChange: (String) -> Unit,
    onSort: () -> Unit,
    onOpenScene: (String) -> Unit,
    onRefresh: () -> Unit,
    onCancelSync: () -> Unit,
    onLoadMore: () -> Unit
) {
    if (!signedIn) {
        Box(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(AppSpacing.Large),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(R.string.account_sign_in_to_open_scenes))
        }
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(AppSpacing.Medium),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)
    ) {
        item {
            OutlinedTextField(
                value = sceneName,
                onValueChange = onSceneNameChange,
                label = { Text(stringResource(R.string.scene_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Button(onClick = onCreateScene, enabled = sceneName.isNotBlank()) {
                Text(stringResource(R.string.create_scene))
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.cloud_my_scenes), style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onSort) {
                        val sortLabel = stringResource(if (list.ascending) R.string.cloud_sort_asc else R.string.cloud_sort_desc)
                        val first = stringResource(R.string.cloud_sort_first_letter)
                        val last = stringResource(R.string.cloud_sort_last_letter)
                        Row(
                            modifier = Modifier.clearAndSetSemantics { contentDescription = sortLabel },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (list.ascending) first else last,
                                modifier = Modifier.width(16.dp),
                                textAlign = TextAlign.Center
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (list.ascending) last else first,
                                modifier = Modifier.width(16.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    if (list.error == null) {
                        IconButton(onClick = onRefresh, enabled = !list.loading && !list.syncActive) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.cloud_reload))
                        }
                    }
                }
            }
            OutlinedTextField(
                value = list.query,
                onValueChange = onQueryChange,
                label = { Text(stringResource(R.string.cloud_search_scenes)) },
                trailingIcon = {
                    if (list.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_search))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (list.stale) {
            item { Text(stringResource(R.string.scene_cache_stale)) }
        }
        list.sync?.let { run ->
            item { SceneSyncStatus(run, onCancelSync) }
        }
        items(list.scenes, key = SceneSummary::id) { scene ->
            TextButton(onClick = { onOpenScene(scene.id) }, modifier = Modifier.fillMaxWidth()) {
                Text(scene.name, modifier = Modifier.fillMaxWidth())
            }
        }
        item {
            val error = list.error
            when {
                list.loading -> CircularProgressIndicator()
                error != null -> SceneNetworkNotice(error, onRefresh)
            }
            if (list.scenes.isEmpty() && (list.hasCache || (!list.loading && !list.syncActive && error == null))) {
                Text(stringResource(if (list.query.isBlank()) R.string.cloud_empty else R.string.cloud_no_results))
            }
            if (list.hasMore) {
                Button(onClick = onLoadMore) {
                    Text(stringResource(R.string.cloud_load_more))
                }
            }
        }
    }
}

@Composable
internal fun SceneNetworkNotice(error: SceneErrorUiState, onRetry: () -> Unit) {
    var retryEnabled by remember(error) {
        mutableStateOf(error.retryAtMillis <= System.currentTimeMillis())
    }
    LaunchedEffect(error) {
        delay((error.retryAtMillis - System.currentTimeMillis()).coerceAtLeast(0))
        retryEnabled = true
    }
    Text(stringResource(error.message), color = MaterialTheme.colorScheme.error)
    Button(onClick = onRetry, enabled = retryEnabled) {
        Text(stringResource(error.retryLabel))
    }
}
