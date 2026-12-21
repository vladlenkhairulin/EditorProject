package com.by.syncope28.arnotes.ui.account

import com.by.syncope28.arnotes.feature.scenes.R as ScenesResources

import android.util.Patterns
import androidx.lifecycle.ViewModelimport androidx.lifecycle.viewModelScope
import com.by.syncope28.arnotes.R
import com.by.syncope28.arnotes.data.remote.SceneAccountimport com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import dagger.hilt.android.lifecycle.HiltViewModelimport javax.inject.Injectimport kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@HiltViewModelinternal class AccountViewModel @Inject constructor(account: SceneAccount) : ViewModel() {    private val auth = account.auth()    private val _state = MutableStateFlow(AccountState())
    val state = _state.asStateFlow()
    private val listener = FirebaseAuth.AuthStateListener { updateUser(it.currentUser) }

    init {
        updateUser(auth?.currentUser)
        auth?.addAuthStateListener(listener)
    }

    fun register(email: String, password: String) = authenticate(email, password, register = true)

    fun signIn(email: String, password: String) = authenticate(email, password, register = false)

    fun signOut() {
        auth?.signOut()
        updateUser(null)
    }

    private fun authenticate(email: String, password: String, register: Boolean) {
        if (_state.value.busy || _state.value.uid != null) return
        val firebaseAuth = auth ?: run {
            _state.update { it.copy(error = R.string.account_firebase_not_configured) }
            return
        }
        val address = email.trim()
        val error = when {
            !Patterns.EMAIL_ADDRESS.matcher(address).matches() -> R.string.account_invalid_email
            register && password.length < 6 -> R.string.account_weak_password
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(error = error) }
            return
        }
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val result = if (register) {
                    firebaseAuth.createUserWithEmailAndPassword(address, password).await()
                } else {
                    firebaseAuth.signInWithEmailAndPassword(address, password).await()
                }
                updateUser(result.user)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update { it.copy(error = accountError(error)) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun updateUser(firebaseUser: FirebaseUser?) {
        val user = firebaseUser?.takeUnless { it.isAnonymous }
        _state.update { it.copy(uid = user?.uid, email = user?.email) }
    }

    override fun onCleared() {
        auth?.removeAuthStateListener(listener)
        super.onCleared()
    }

    private fun accountError(error: Exception): Int = when (error) {
        is FirebaseAuthUserCollisionException -> R.string.account_already_exists
        is FirebaseAuthWeakPasswordException -> R.string.account_weak_password
        is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException ->
            R.string.account_bad_credentials
        is FirebaseNetworkException -> ScenesResources.string.cloud_connection_error
        is FirebaseTooManyRequestsException -> ScenesResources.string.cloud_rate_limit
        else -> ScenesResources.string.cloud_sign_in_error
    }
}
