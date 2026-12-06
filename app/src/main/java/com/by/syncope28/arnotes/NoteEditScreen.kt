package com.by.syncope28.arnotes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.unit.dp
import com.by.syncope28.arnotes.ui.theme.AppSpacing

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

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        floatingActionButton = {
            if (canSave) {
                FloatingActionButton(onClick = onSave) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = stringResource(R.string.save_note)
                    )
                }
            }
        }
    ) { innerPadding ->
        val scrollModifier = if (canEdit) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .then(scrollModifier)
                .padding(horizontal = AppSpacing.Large, vertical = AppSpacing.Small)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, enabled = !saving) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            if (canEdit) {
                if (saving) Text(stringResource(R.string.cloud_saving))
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    enabled = !saving,
                    label = { Text(stringResource(R.string.note_text)) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (canSave) 80.dp else 0.dp)
                )
            } else {
                NoteStatus(result)
            }
        }
    }
}
