package com.by.syncope28.arnotes.ui.account

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.by.syncope28.arnotes.R
import com.by.syncope28.arnotes.ui.app.AppUiState
import com.by.syncope28.arnotes.ui.theme.AppSpacing

@Composable
fun ProfileScreen(
    state: AppUiState,
    onNicknameChange: (String) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    accountContent: @Composable () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.Large)
    ) {
        Text(stringResource(R.string.user_profile), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(AppSpacing.Medium))
        Box(
            modifier = Modifier
                .size(96.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
        Spacer(modifier = Modifier.height(AppSpacing.Medium))

        if (state.profileFromLink) {
            Text(state.nickname)
        } else {
            OutlinedTextField(
                value = state.nickname,
                onValueChange = onNicknameChange,
                label = { Text(stringResource(R.string.nickname)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row {
                Button(
                    onClick = onSave,
                    enabled = state.nickname.isNotBlank()
                ) {
                    Text(stringResource(R.string.save_profile))
                }
                TextButton(
                    onClick = onShare,
                    enabled = state.nickname.isNotBlank()
                ) {
                    Text(stringResource(R.string.share_profile))
                }
            }
        }
        state.profileMessage?.let { Text(stringResource(it)) }
        if (!state.profileFromLink) accountContent()
    }
}

@Composable
internal fun AccountSection(
    state: AccountState,
    onRegister: (String, String) -> Unit,
    onSignIn: (String, String) -> Unit,
    onSignOut: () -> Unit
) {
    var email by remember(state.uid) { mutableStateOf("") }
    var password by remember(state.uid) { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.Large),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Small)
    ) {
        Text(stringResource(R.string.account_title), style = MaterialTheme.typography.titleMedium)
        if (state.uid != null) {
            state.email?.let { Text(it) }
            Button(onClick = onSignOut, enabled = !state.busy) {
                Text(stringResource(R.string.account_sign_out))
            }
        } else {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.account_email)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.account_password)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth()
            )
            val canSubmit = !state.busy && email.isNotBlank() && password.isNotEmpty()
            Button(onClick = { onSignIn(email, password) }, enabled = canSubmit) {
                Text(stringResource(R.string.account_sign_in))
            }
            TextButton(onClick = { onRegister(email, password) }, enabled = canSubmit) {
                Text(stringResource(R.string.account_register))
            }
        }
        if (state.busy) CircularProgressIndicator(modifier = Modifier.size(24.dp))
        state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    }
}
