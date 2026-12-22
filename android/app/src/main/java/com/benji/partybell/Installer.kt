package com.benji.partybell

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class InstallState { IDLE, DOWNLOADING, FAILED }

// Streams an update straight into Android's installer, so no copy of it stays on the phone.
object Installer {
    private const val NAME = "update.apk"
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val stateFlow = MutableStateFlow(InstallState.IDLE)
    val state: StateFlow<InstallState> = stateFlow.asStateFlow()
    private var foreground = false
    private var confirmation: Intent? = null

    fun install(context: Context, url: String) {
        if (stateFlow.value == InstallState.DOWNLOADING) return
        val app = context.applicationContext
        confirmation = null
        stateFlow.value = InstallState.DOWNLOADING
        client.newCall(Request.Builder().url(url).build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                stateFlow.value = InstallState.FAILED
            }

            override fun onResponse(call: Call, response: Response) {
                val committed = response.use { it.isSuccessful && commit(app, it.body) }
                if (!committed) stateFlow.value = InstallState.FAILED
            }
        })
    }

    fun confirm(context: Context, intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (foreground) context.startActivity(intent) else confirmation = intent
    }

    fun resumed(context: Context) {
        foreground = true
        confirmation?.let(context::startActivity)
        confirmation = null
    }

    fun paused() {
        foreground = false
    }

    fun finished(failed: Boolean) {
        stateFlow.value = if (failed) InstallState.FAILED else InstallState.IDLE
    }

    private fun commit(app: Context, body: ResponseBody): Boolean {
        val installer = app.packageManager.packageInstaller
        val id = try {
            installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        } catch (_: IOException) {
            return false
        } catch (_: RuntimeException) {
            return false
        }
        return try {
            installer.openSession(id).use { session ->
                session.openWrite(NAME, 0, body.contentLength()).use { out ->
                    body.byteStream().copyTo(out)
                    session.fsync(out)
                }
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val done = PendingIntent.getBroadcast(app, id, Intent(app, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable)
                session.commit(done.intentSender)
            }
            true
        } catch (_: IOException) {
            installer.abandonSession(id)
            false
        } catch (_: RuntimeException) {
            installer.abandonSession(id)
            false
        }
    }
}
