package com.example.integrations

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.AutoPenApplication
import com.example.R
import com.example.core.AutoPenGraph
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Localhost read-only MCP (Model Context Protocol) JSON-RPC server over HTTP (127.0.0.1).
 * Requires Bearer token authorization stored in Android Keystore.
 * Tools: search_notes, get_note, list_notes, list_folders, list_tags, library_overview.
 */
class AutoPenMcpService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServer()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val port = intent?.getIntExtra(EXTRA_PORT, 8765) ?: 8765
        val notif = buildNotification("MCP-сервер активен на 127.0.0.1:$port (только чтение)")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        startServer(port)
        return START_STICKY
    }

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }

    private fun startServer(port: Int) {
        if (serverSocket != null) return
        scope.launch {
            runCatching {
                val ss = ServerSocket(port, 16, InetAddress.getByName("127.0.0.1"))
                serverSocket = ss
                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    launch { handleClient(client) }
                }
            }
        }
    }

    private fun stopServer() {
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val writer = OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8)
            val requestLine = reader.readLine() ?: return
            val headers = mutableMapOf<String, String>()
            var line = reader.readLine()
            while (!line.isNullOrEmpty()) {
                val idx = line.indexOf(':')
                if (idx > 0) {
                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
                line = reader.readLine()
            }
            val expectedToken = AutoPenGraph.settings.secretVault.getSecret("mcp_bearer_token")
            val authHeader = headers["authorization"].orEmpty()
            if (expectedToken.isBlank() || authHeader != "Bearer $expectedToken") {
                sendHttp(writer, 401, JSONObject().put("error", "Unauthorized").toString())
                return
            }

            val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
            val bodyChars = CharArray(contentLen)
            var readTotal = 0
            while (readTotal < contentLen) {
                val r = reader.read(bodyChars, readTotal, contentLen - readTotal)
                if (r < 0) break
                readTotal += r
            }
            val body = String(bodyChars, 0, readTotal)
            if (requestLine.startsWith("GET")) {
                sendHttp(writer, 200, JSONObject().put("status", "ok").put("mode", "read_only").toString())
                return
            }
            val respJson = executeMcpJsonRpc(body)
            sendHttp(writer, 200, respJson)
        }
    }

    private suspend fun executeMcpJsonRpc(rawBody: String): String {
        val req = runCatching { JSONObject(rawBody) }.getOrNull()
            ?: return JSONObject().put("error", "Invalid JSON-RPC payload").toString()
        val id = req.opt("id")
        val method = req.optString("method")
        val params = req.optJSONObject("params") ?: JSONObject()

        val result = when (method) {
            "tools/list" -> JSONObject().put("tools", JSONArray(listOf(
                toolSpec("search_notes", "Full-text search across notes"),
                toolSpec("get_note", "Get full note by id"),
                toolSpec("list_notes", "List recent notes"),
                toolSpec("list_folders", "List distinct folders"),
                toolSpec("list_tags", "List distinct tags"),
                toolSpec("library_overview", "Summarize library counts and folders")
            )))
            "tools/call" -> {
                val toolName = params.optString("name")
                val args = params.optJSONObject("arguments") ?: JSONObject()
                val noteDao = AutoPenGraph.database.noteDao()
                val notes = noteDao.getAllNonTrashedOnce()
                val contentObj = when (toolName) {
                    "search_notes" -> {
                        val q = args.optString("query", "")
                        val hits = noteDao.searchNotes(q).take(20)
                        JSONObject().put("notes", JSONArray(hits.map { noteSummaryJson(it) }))
                    }
                    "get_note" -> {
                        val noteId = args.optLong("id", -1L)
                        val note = noteDao.getNoteById(noteId)
                        if (note == null) JSONObject().put("error", "Not found")
                        else noteSummaryJson(note).apply {
                            put("processedText", note.processedText)
                            put("originalTranscript", note.originalTranscript)
                        }
                    }
                    "list_notes" -> {
                        val limit = args.optInt("limit", 25).coerceIn(1, 100)
                        JSONObject().put("notes", JSONArray(notes.take(limit).map { noteSummaryJson(it) }))
                    }
                    "list_folders" -> {
                        JSONObject().put("folders", JSONArray(notes.map { it.folder }.distinct().sorted()))
                    }
                    "list_tags" -> {
                        JSONObject().put("tags", JSONArray(notes.flatMap { it.tags }.distinct().sorted()))
                    }
                    "library_overview" -> {
                        JSONObject().apply {
                            put("totalNotes", notes.size)
                            put("favorites", notes.count { it.isFavorite })
                            put("folders", JSONArray(notes.map { it.folder }.distinct()))
                            put("readOnly", true)
                        }
                    }
                    else -> JSONObject().put("error", "Unknown or write-restricted tool: $toolName")
                }
                JSONObject().put("content", JSONArray().put(
                    JSONObject().put("type", "text").put("text", contentObj.toString())
                ))
            }
            else -> JSONObject().put("error", "Unsupported MCP method: $method")
        }
        return JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("result", result)
        }.toString()
    }

    private fun toolSpec(name: String, desc: String) = JSONObject().apply {
        put("name", name)
        put("description", desc)
        put("readOnly", true)
    }

    private fun noteSummaryJson(n: com.example.database.NoteEntity) = JSONObject().apply {
        put("id", n.id)
        put("title", n.title)
        put("folder", n.folder)
        put("tags", JSONArray(n.tags))
        put("styleId", n.styleId)
        put("updatedAt", n.updatedAt)
    }

    private fun sendHttp(writer: OutputStreamWriter, status: Int, jsonBody: String) {
        val statusText = if (status == 200) "OK" else "Unauthorized"
        val bytes = jsonBody.toByteArray(Charsets.UTF_8)
        writer.write("HTTP/1.1 $status $statusText\r\n")
        writer.write("Content-Type: application/json; charset=utf-8\r\n")
        writer.write("Content-Length: ${bytes.size}\r\n")
        writer.write("Connection: close\r\n\r\n")
        writer.write(jsonBody)
        writer.flush()
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, AutoPenApplication.CHANNEL_SYNC)
            .setContentTitle("Coagh-n-Noir MCP")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_tile_mic)
            .setOngoing(true)
            .build()

    companion object {
        const val ACTION_STOP = "com.example.autopen.MCP_STOP"
        const val EXTRA_PORT = "extra_port"
        private const val NOTIF_ID = 4109

        fun start(context: Context, port: Int) {
            val intent = Intent(context, AutoPenMcpService::class.java).putExtra(EXTRA_PORT, port)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, AutoPenMcpService::class.java).apply { action = ACTION_STOP })
        }
    }
}
