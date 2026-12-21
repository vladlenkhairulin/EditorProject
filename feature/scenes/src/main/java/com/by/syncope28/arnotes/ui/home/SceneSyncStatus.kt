package com.by.syncope28.arnotes.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.by.syncope28.arnotes.feature.scenes.R
import com.by.syncope28.arnotes.background.SceneSyncPhase
import com.by.syncope28.arnotes.background.SceneSyncProgress

@Composable
internal fun SceneSyncStatus(run: SceneSyncProgress, onCancel: () -> Unit) {
    Column {
        when (run.phase) {
            SceneSyncPhase.WAITING -> {
                val message = if (run.problem == null) R.string.scene_sync_waiting else R.string.scene_sync_retrying
                Text(stringResource(message))
            }
            SceneSyncPhase.RUNNING -> {
                Text(stringResource(R.string.scene_sync_progress, run.loadedScenes))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            SceneSyncPhase.SUCCEEDED -> Text(stringResource(R.string.scene_sync_success))
            SceneSyncPhase.CANCELLED -> Text(stringResource(R.string.scene_sync_cancelled))
            SceneSyncPhase.FAILED -> Unit
        }
        if (run.phase == SceneSyncPhase.WAITING || run.phase == SceneSyncPhase.RUNNING) {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.scene_sync_cancel)) }
        }
    }
}
