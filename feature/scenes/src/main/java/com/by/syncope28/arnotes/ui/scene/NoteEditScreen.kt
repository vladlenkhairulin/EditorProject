package com.by.syncope28.arnotes.ui.scene

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.by.syncope28.arnotes.model.Note
import com.by.syncope28.arnotes.feature.scenes.R
import com.by.syncope28.arnotes.core.ui.AppSpacing

@Composable
fun NoteEditScreen(
    note: Note?,
    result: SceneResult,
    isNewNote: Boolean,
    draft: String,
    saving: Boolean,
    onDraftChange: (String) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit
) {
    val title = if (isNewNote) R.string.add_note else R.string.edit_note
    val canEdit = (result is SceneResult.Content || result == SceneResult.Empty) &&
        (isNewNote || note != null)
    val canSave = canEdit && draft.isNotBlank() && !saving

    Scaffold(modifier = Modifier.fillMaxSize().safeDrawingPadding()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = AppSpacing.Large, vertical = AppSpacing.Small)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, enabled = !saving) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                if (canSave) {
                    IconButton(onClick = onSave) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = stringResource(R.string.save_note)
                        )
                    }
                }
            }
            if (canEdit) {
                if (saving) Text(stringResource(R.string.cloud_saving))
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    enabled = !saving,
                    label = { Text(stringResource(R.string.note_text)) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
            } else {
                NoteStatus(result)
            }
        }
    }
}
