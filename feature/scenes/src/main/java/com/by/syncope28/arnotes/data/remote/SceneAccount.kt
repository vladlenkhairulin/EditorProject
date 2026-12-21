package com.by.syncope28.arnotes.data.remote

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class SceneAccount @Inject constructor(@param:ApplicationContext private val context: Context) {
    fun auth(): FirebaseAuth? =
        firebaseApp()?.let { FirebaseAuth.getInstance(it) }

    fun uid(): String? =
        auth()?.currentUser?.takeUnless { it.isAnonymous }?.uid

    private fun firebaseApp(): FirebaseApp? =
        FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }

    internal suspend fun session(refresh: Boolean): FirebaseSession {
        val app = firebaseApp() ?: throw SceneNetworkException(NetworkProblem.SIGN_IN)
        val project = app.options.projectId ?: throw SceneNetworkException(NetworkProblem.SIGN_IN)
        val auth = FirebaseAuth.getInstance(app)
        try {
            val user = auth.currentUser?.takeUnless { it.isAnonymous }
                ?: throw SceneNetworkException(NetworkProblem.SIGN_IN)
            val token = user.getIdToken(refresh).await().token
                ?: throw SceneNetworkException(NetworkProblem.SIGN_IN)
            return FirebaseSession(project, user.uid, token)
        } catch (error: CancellationException) {
            throw error
        } catch (_: FirebaseNetworkException) {
            throw SceneNetworkException(NetworkProblem.CONNECTION)
        } catch (_: Exception) {
            throw SceneNetworkException(NetworkProblem.SIGN_IN)
        }
    }
}
