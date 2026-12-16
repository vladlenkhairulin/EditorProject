package com.by.syncope28.arnotes.data.repository

import android.content.Context
import com.by.syncope28.arnotes.data.local.LegacyScenes
import com.by.syncope28.arnotes.data.local.SceneDatabase
import com.by.syncope28.arnotes.data.remote.FirebaseSession
import com.by.syncope28.arnotes.data.remote.FirestoreScenes
import com.by.syncope28.arnotes.data.remote.NetworkProblem
import com.by.syncope28.arnotes.data.remote.SceneNetworkException
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

internal object SceneCloud {
    private var instance: SceneRepository? = null

    fun auth(context: Context): FirebaseAuth? =
        firebaseApp(context)?.let { FirebaseAuth.getInstance(it) }

    fun uid(context: Context): String? =
        auth(context)?.currentUser?.takeUnless { it.isAnonymous }?.uid

    @Synchronized
    fun repository(context: Context): SceneRepository {
        instance?.let { return it }
        val appContext = context.applicationContext
        val remote = FirestoreScenes("https://firestore.googleapis.com/v1/", { session(appContext, it) })
        val dao = SceneDatabase.get(appContext).sceneDao()
        return SceneRepository(dao, remote, LegacyScenes(appContext)).also { instance = it }
    }

    private fun firebaseApp(context: Context): FirebaseApp? =
        FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }

    private suspend fun session(context: Context, refresh: Boolean): FirebaseSession {
        val app = firebaseApp(context) ?: throw SceneNetworkException(NetworkProblem.SIGN_IN)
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
