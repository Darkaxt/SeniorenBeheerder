package com.example.seniorenbeheerder.relay

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.PackageInfoCompat
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * New versions of this app, from the family's own server.
 *
 * Android has the last word: it asks the first time, and may stop asking once this app has installed
 * itself before. It refuses by itself anything not signed with the key of the installed app.
 */
object AppUpdates {

    private const val TAG = "AppUpdates"
    private val main = Handler(Looper.getMainLooper())
    private val http by lazy {
        // The code of this caregiver goes to the family's server and to no other.
        OkHttpClient.Builder().followRedirects(false).readTimeout(30, TimeUnit.SECONDS).build()
    }

    /** True from the tap until Android has answered. */
    var isWorking by mutableStateOf(false)
        private set

    /** Why the last attempt came to nothing. */
    var problem by mutableStateOf<String?>(null)
        private set

    fun ownCode(context: Context): Long = PackageInfoCompat.getLongVersionCode(packageInfo(context, 0))

    fun ownName(context: Context): String = packageInfo(context, 0).versionName.orEmpty()

    private fun packageInfo(context: Context, flags: Int): PackageInfo =
        context.packageManager.getPackageInfo(context.packageName, flags)

    /** What the server has. [onIndex] is called on the main thread, with null when it cannot be read. */
    fun look(context: Context, onIndex: (UpdateIndex?) -> Unit) {
        thread(name = "updates-index") {
            val index = runCatching { UpdateIndex.parse(get(context, "index.json", 0).use { it.body!!.string() }) }
                .onFailure { Log.i(TAG, "no index: ${it.javaClass.simpleName}") }
                .getOrNull()
            main.post { onIndex(index) }
        }
    }

    /** Fetch the new version of this app and hand it to Android. */
    fun install(context: Context, release: UpdateIndex.Release) {
        if (isWorking) return
        isWorking = true
        problem = null
        thread(name = "updates-install") {
            try {
                // Named after its contents: what is left of an interrupted download is only ever used
                // for the same file.
                val folder = File(context.cacheDir, "updates").apply { mkdirs() }
                val file = File(folder, "${release.code}-${release.sha256.take(12)}.apk")
                folder.listFiles()?.filter { it != file }?.forEach { it.delete() }
                download(context, release, file)
                check(context, release, file)
                handOver(context, file)
                file.delete()
            } catch (e: WrongFile) {
                Log.w(TAG, "update refused: ${e.message}")
                finished("El archivo del servidor no es correcto. No se ha instalado nada.")
            } catch (e: Exception) {
                Log.w(TAG, "update failed: ${e.javaClass.simpleName}: ${e.message}")
                finished("No se pudo descargar entera. Inténtelo otra vez y seguirá donde se quedó.")
            }
        }
    }

    internal fun finished(why: String?) {
        main.post {
            isWorking = false
            problem = why
        }
    }

    private fun get(context: Context, name: String, from: Long): Response {
        val relay = RelayConfig.url(context) ?: throw IOException("no server")
        val url = relay.replaceFirst("wss://", "https://").toHttpUrl().newBuilder()
            .encodedPath("/updates/").addPathSegment(name).query(null).build()
        val request = Request.Builder().url(url).header("Authorization", "Bearer ${RelayConfig.token(context)}")
        if (from > 0) request.header("Range", "bytes=$from-")
        val answer = http.newCall(request.build()).execute()
        if (answer.code != 200 && answer.code != 206) {
            answer.close()
            throw IOException("HTTP ${answer.code}")
        }
        return answer
    }

    /** The file is not the one it should be. */
    private class WrongFile(message: String) : Exception(message)

    /** Goes on where an earlier attempt stopped. */
    private fun download(context: Context, release: UpdateIndex.Release, target: File) {
        if (target.length() > release.size) target.delete()
        if (target.length() == release.size) return
        get(context, release.file, target.length()).use { answer ->
            FileOutputStream(target, answer.code == 206).use { output ->
                val input = answer.body!!.byteStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    if (target.length() > release.size) throw IOException("more than the index says")
                }
            }
        }
        if (target.length() < release.size) throw IOException("cut off")
    }

    /** Exactly the file of the index, and really a newer version of this app, signed like this one. */
    private fun check(context: Context, release: UpdateIndex.Release, file: File) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val archive = context.packageManager.getPackageArchiveInfo(file.path, SIGNATURES)
        val problem = when {
            file.length() != release.size -> "wrong size"
            !digest.digest().joinToString("") { "%02x".format(it) }.equals(release.sha256, ignoreCase = true) -> "wrong contents"
            archive?.packageName != context.packageName -> "another app"
            PackageInfoCompat.getLongVersionCode(archive) != release.code -> "another version than the index says"
            release.code <= ownCode(context) -> "not newer"
            signers(archive).let { it.isEmpty() || it != signers(packageInfo(context, SIGNATURES)) } -> "signed by somebody else"
            else -> return
        }
        file.delete()
        throw WrongFile(problem)
    }

    @Suppress("DEPRECATION")
    private val SIGNATURES =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo) =
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners else info.signatures)
            .orEmpty().toSet()

    private fun handOver(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            // Android refuses a file that is another app.
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                // Mutable, because Android writes its answer into it; explicit, so only we get it.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                session.commit(
                    PendingIntent.getBroadcast(context, id, Intent(context, UpdateResultReceiver::class.java), flags).intentSender
                )
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }
}

/** Android's answer: a question for the caregiver, or the end of it. */
class UpdateResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val question = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                AppUpdates.finished(null)
                question?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            PackageInstaller.STATUS_SUCCESS -> AppUpdates.finished(null)
            PackageInstaller.STATUS_FAILURE_ABORTED -> AppUpdates.finished("No se ha instalado.")
            else -> {
                Log.w("AppUpdates", "not installed: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                AppUpdates.finished("Android no ha querido instalarla.")
            }
        }
    }
}
