package com.financialtracker.app.backup

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import java.io.File
import java.io.InputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject

sealed interface DriveAccess {
    class Granted(val token: String) : DriveAccess
    class NeedsConsent(val screen: PendingIntent) : DriveAccess
}

class DriveAuth(context: Context) {
    private val client = Identity.getAuthorizationClient(context)

    suspend fun access(): DriveAccess =
        client.authorize(AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build())
            .await().toAccess()

    /** Reads the answer from Google's consent screen. Throws ApiException if it was refused. */
    fun accessFrom(intent: Intent?): DriveAccess = client.getAuthorizationResultFromIntent(intent).toAccess()

    suspend fun forget(token: String) {
        client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
    }

    private fun AuthorizationResult.toAccess(): DriveAccess {
        val token = accessToken
        val consent = pendingIntent
        return when {
            hasResolution() && consent != null -> DriveAccess.NeedsConsent(consent)
            token != null -> DriveAccess.Granted(token)
            else -> throw DriveProblem("Google returned no access token")
        }
    }

    private companion object {
        /** Limited to files this app creates. The app cannot see anything else in the user's Drive. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { waiting ->
    addOnSuccessListener { waiting.resume(it) }
    addOnFailureListener { waiting.resumeWithException(it) }
    addOnCanceledListener { waiting.cancel() }
}

/** Drive answered, but not with something usable. */
class DriveProblem(message: String) : Exception(message)

class DriveException(val status: Int, val reason: String) : IOException("Drive returned $status $reason")

data class DriveBackupFile(val id: String, val name: String, val createdAt: String, val size: Long)

/** The few Drive REST calls the app needs. All of them block, so call from an IO thread. */
class DriveApi(private val token: String, host: String = "https://www.googleapis.com") {
    private val files = "$host/drive/v3/files"
    private val uploads = "$host/upload/drive/v3/files"

    /** Newest first. */
    fun backups(): List<DriveBackupFile> =
        search("backup", "files(id,name,createdTime,size)").map {
            DriveBackupFile(
                id = it.getString("id"),
                name = it.getString("name"),
                createdAt = it.getString("createdTime"),
                size = it.optLong("size"),
            )
        }

    /** Uploads the file and confirms that Drive stored exactly the same bytes. */
    fun upload(file: File, name: String) {
        val folder = search("folder", "files(id)").firstOrNull()?.getString("id") ?: createFolder()
        val metadata = metadata(name, "application/vnd.sqlite3", "backup")
            .put("parents", JSONArray().put(folder))

        val session = call("POST", "$uploads?uploadType=resumable&fields=id,md5Checksum", metadata) {
            it.getHeaderField("Location") ?: throw DriveProblem("Drive returned no upload address")
        }
        val stored = open("PUT", session).run {
            doOutput = true
            setFixedLengthStreamingMode(file.length())
            finish(send = { file.inputStream().use { input -> outputStream.use { input.copyTo(it) } } }) {
                it.json()
            }
        }
        if (!stored.getString("md5Checksum").equals(file.md5(), ignoreCase = true)) {
            delete(stored.getString("id"))
            throw DriveProblem("The uploaded backup does not match the original")
        }
    }

    fun <T> download(id: String, read: (InputStream) -> T): T =
        call("GET", "$files/$id?alt=media") { response -> response.inputStream.use(read) }

    fun delete(id: String) = call("DELETE", "$files/$id") { }

    private fun search(kind: String, fields: String): List<JSONObject> {
        val query = "appProperties has { key='kind' and value='$kind' } and trashed = false"
        val url = "$files?q=${encode(query)}&fields=${encode(fields)}" +
            "&orderBy=${encode("createdTime desc")}&pageSize=100"
        val found = call("GET", url) { it.json() }.getJSONArray("files")
        return List(found.length(), found::getJSONObject)
    }

    private fun createFolder(): String =
        call("POST", "$files?fields=id", metadata(FOLDER, "application/vnd.google-apps.folder", "folder")) {
            it.json().getString("id")
        }

    private fun metadata(name: String, mimeType: String, kind: String) = JSONObject()
        .put("name", name)
        .put("mimeType", mimeType)
        .put("appProperties", JSONObject().put("kind", kind))

    private fun <T> call(method: String, url: String, body: JSONObject? = null, read: (HttpURLConnection) -> T): T =
        open(method, url).run {
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            finish(
                send = {
                    if (body != null) outputStream.use { it.write(body.toString().toByteArray()) }
                },
                read = read,
            )
        }

    private fun open(method: String, url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        setRequestProperty("Authorization", "Bearer $token")
    }

    /** Sends the request, then reads the response or throws [DriveException]. */
    private fun <T> HttpURLConnection.finish(send: () -> Unit, read: (HttpURLConnection) -> T): T = try {
        send()
        if (responseCode !in 200..299) {
            val error = errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
            throw DriveException(responseCode, reasonIn(error))
        }
        read(this)
    } finally {
        disconnect()
    }

    private fun reasonIn(error: String): String = runCatching {
        JSONObject(error).getJSONObject("error").getJSONArray("errors").getJSONObject(0).getString("reason")
    }.getOrDefault("")

    private fun HttpURLConnection.json() = JSONObject(inputStream.use { it.readBytes().decodeToString() })

    private companion object {
        const val FOLDER = "Financial Tracker backups"
        const val TIMEOUT_MS = 30_000

        fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}

private fun File.md5(): String {
    val digest = MessageDigest.getInstance("MD5")
    inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
