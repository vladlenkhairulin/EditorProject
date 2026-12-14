package com.by.syncope28.arnotes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.by.syncope28.arnotes.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SceneScreen(
    state : SceneUiState,
    onAdd : () -> Unit,
    onOpenNote : (String) -> Unit,
    onDelete : (String) -> Unit,
    onShare : () -> Unit,
    onBack : () -> Unit,
    query: String = "",
    alphabetical: Boolean = false,
    searchResult: SceneResult? = null,
    onQueryChange: (String) -> Unit = {},
    onSortChange: (Boolean) -> Unit = {},
    onRetry: () -> Unit = {},
    onHome: (() -> Unit)? = null
) {
    val sceneReady = state.result is SceneResult.Content || state.result == SceneResult.Empty
    val visibleResult = if (sceneReady && searchResult != null) searchResult else state.result
    Scaffold(
        floatingActionButton = {
            if (sceneReady) {
                FloatingActionButton(
                    onClick = {
                        onAdd()
                    },
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_note)
                    )
                }
            }
        },
        floatingActionButtonPosition = FabPosition.End,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onHome != null) {
                        IconButton(onClick = onHome, enabled = !state.saving) {
                            Icon(Icons.Default.Home, contentDescription = stringResource(R.string.back_to_home))
                        }
                    }
                },
                title = {
                    Text(
                        text = state.sceneName,
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                actions = {
                    if (sceneReady && state.cloudScene && state.loadNotice == null) {
                        IconButton(onClick = onRetry, enabled = !state.refreshing && !state.saving) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.cloud_reload))
                        }
                    }
                    if (sceneReady) {
                        IconButton(
                            onClick = {
                                onShare()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.share_scene),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(AppSpacing.Large)
        ) {
            if (sceneReady) {
                if (state.refreshing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (state.stale) Text(stringResource(R.string.scene_cache_stale))
                state.loadNotice?.let { SceneNetworkNotice(it, onRetry) }
            }
            if (sceneReady && searchResult != null) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.search_notes)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_search))
                            }
                        }
                    },
                    singleLine = true
                )
                FilterChip(
                    selected = alphabetical,
                    onClick = { onSortChange(!alphabetical) },
                    label = { Text(stringResource(R.string.sort_notes_alphabetically)) }
                )
            }
            when (val result = visibleResult) {
                SceneResult.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(
                                modifier = Modifier.height(AppSpacing.Medium)
                            )
                            Text(
                                text = stringResource(R.string.loading_scene),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                is SceneResult.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Error,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(
                                modifier = Modifier.height(AppSpacing.Medium)
                            )
                            val notice = state.loadNotice
                            if (notice != null) {
                                SceneNetworkNotice(notice, onRetry)
                            } else {
                                Text(
                                    text = result.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Spacer(
                                modifier = Modifier.height(AppSpacing.Medium)
                            )
                            Button(
                                onClick = {
                                    onBack()
                                }
                            ) {
                                Text(stringResource(R.string.back))
                            }
                        }
                    }
                }
                SceneResult.EmptySearch -> {
                    Text(
                        text = stringResource(R.string.no_matching_notes),
                        modifier = Modifier.padding(top = AppSpacing.Medium)
                    )
                }
                SceneResult.SearchError -> {
                    Text(
                        text = stringResource(R.string.note_search_error),
                        modifier = Modifier.padding(top = AppSpacing.Medium),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                else -> {
                    val notes = if (result is SceneResult.Content) {
                        result.notes
                    } else {
                        emptyList()
                    }
                    if (notes.isEmpty()) {
                        Spacer(
                            modifier = Modifier.height(AppSpacing.Large)
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.no_notes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(
                                modifier = Modifier.height(AppSpacing.Small)
                            )
                            Text(
                                text = stringResource(R.string.add_first_note),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    else {
                        Spacer(
                            modifier = Modifier.height(AppSpacing.Medium)
                        )

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(
                                bottom = if (sceneReady) 80.dp else 0.dp
                            )
                        ) {
                            items(notes, key = { note -> note.id }) { note ->
                                Surface(
                                    onClick = {
                                        onOpenNote(note.id)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = AppSpacing.Small),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainer
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(AppSpacing.Medium),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = note.text,
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        IconButton(
                                            onClick = {
                                                onDelete(note.id)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = stringResource(R.string.delete),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
