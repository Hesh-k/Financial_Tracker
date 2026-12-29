package com.financialtracker.app.backup

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

/** Runs the Drive calls against a small imitation of Drive on this computer. */
class DriveApiTest {
    private class Stored(val metadata: JSONObject, var content: ByteArray = ByteArray(0))

    private val stored = linkedMapOf<String, Stored>()
    private var damageUploads = false
    private var full = false
    private lateinit var server: HttpServer
    private val host get() = "http://127.0.0.1:${server.address.port}"
    private val drive get() = DriveApi("good-token", host)
    private val content = ByteArray(300_000) { (it * 31).toByte() }
    private lateinit var file: File

    @Before
    fun start() {
        file = File.createTempFile("backup", ".db").apply { writeBytes(content) }
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { it.use(::answer) }
        server.start()
    }

    @After
    fun stop() {
        server.stop(0)
        file.delete()
    }

    private fun answer(request: HttpExchange) {
        val path = request.requestURI.path
        val query = request.requestURI.rawQuery.orEmpty().split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        val body = request.requestBody.readBytes()
        val id = path.substringAfterLast('/')
        when {
            request.requestHeaders.getFirst("Authorization") != "Bearer good-token" -> request.error(401, "authError")
            path.startsWith("/upload/") && request.requestMethod == "POST" ->
                if (full) {
                    request.error(403, "storageQuotaExceeded")
                } else {
                    request.responseHeaders.add("Location", "$host/session/${create(body)}")
                    request.reply(ByteArray(0))
                }
            path.startsWith("/session/") -> {
                stored.getValue(id).content = if (damageUploads) body.copyOf(body.size - 1) else body
                request.reply(JSONObject().put("id", id).put("md5Checksum", md5(stored.getValue(id).content)))
            }
            request.requestMethod == "POST" -> request.reply(JSONObject().put("id", create(body)))
            request.requestMethod == "DELETE" -> {
                stored.remove(id)
                request.sendResponseHeaders(204, -1)
            }
            query["alt"] == "media" -> request.reply(stored.getValue(id).content)
            else -> request.reply(search(query.getValue("q")))
        }
    }

    private fun create(metadata: ByteArray): String =
        "id${stored.size + 1}".also { stored[it] = Stored(JSONObject(metadata.decodeToString())) }

    private fun search(query: String): JSONObject {
        val kind = Regex("appProperties has \\{ key='kind' and value='(\\w+)' } and trashed = false")
            .matchEntire(query)!!.groupValues[1]
        val found = stored.filter { it.value.metadata.getJSONObject("appProperties").getString("kind") == kind }
        return JSONObject().put("files", JSONArray(found.map { (id, file) ->
            JSONObject().put("id", id).put("name", file.metadata.getString("name"))
                .put("createdTime", "2026-12-29T15:30:00.000Z").put("size", file.content.size.toString())
        }))
    }

    private fun HttpExchange.reply(json: JSONObject) = reply(json.toString().toByteArray())
    private fun HttpExchange.reply(bytes: ByteArray, status: Int = 200) {
        sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) responseBody.write(bytes)
    }
    private fun HttpExchange.error(status: Int, reason: String) = reply(
        """{"error":{"code":$status,"errors":[{"reason":"$reason"}]}}""".toByteArray(), status,
    )

    private fun md5(bytes: ByteArray) =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun uploadsListsDownloadsAndDeletes() {
        drive.upload(file, "first.db")
        drive.upload(file, "second.db")

        val backups = drive.backups()
        assertEquals(listOf("first.db", "second.db"), backups.map { it.name })
        assertEquals(content.size.toLong(), backups.first().size)
        assertArrayEquals(content, drive.download(backups.first().id) { it.readBytes() })

        val folders = stored.filter { it.value.metadata.getJSONObject("appProperties").getString("kind") == "folder" }
        assertEquals("one folder is shared by all backups", 1, folders.size)
        assertEquals(folders.keys.single(), stored.getValue(backups[1].id).metadata.getJSONArray("parents").getString(0))

        drive.delete(backups.first().id)
        assertEquals(listOf("second.db"), drive.backups().map { it.name })
    }

    @Test
    fun damagedUploadIsRemovedAndReported() {
        damageUploads = true
        assertThrows(DriveProblem::class.java) { drive.upload(file, "bad.db") }
        assertEquals(0, drive.backups().size)
    }

    @Test
    fun errorsAreRecognised() {
        val expired = assertThrows(DriveException::class.java) { DriveApi("old-token", host).backups() }
        assertEquals(401, expired.status)
        assertEquals(BackupError.RECONNECT, DriveBackup.errorFor(expired))

        full = true
        val noSpace = assertThrows(DriveException::class.java) { drive.upload(file, "backup.db") }
        assertEquals(BackupError.DRIVE_FULL, DriveBackup.errorFor(noSpace))

        server.stop(0)
        val offline = assertThrows(java.io.IOException::class.java) { drive.backups() }
        assertEquals(BackupError.OFFLINE, DriveBackup.errorFor(offline))
    }
}
