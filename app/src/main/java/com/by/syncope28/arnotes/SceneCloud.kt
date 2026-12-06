package com.by.syncope28.arnotes

import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

internal object SceneCloud {
    val repository by lazy {
        val context = FirebaseApp.getInstance().applicationContext
        val project = context.getString(R.string.project_id)
        FirestoreScenes("https://firestore.googleapis.com/v1/", { session(project, it) })
    }

    private suspend fun session(project: String, refresh: Boolean): FirebaseSession {
        val auth = FirebaseAuth.getInstance()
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
