package com.auramusic.player.data.transfer

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class TransferredTrackItem(
    val fileName: String,
    val sizeBytes: Long,
    val timestampMs: Long = System.currentTimeMillis()
)

data class WifiTransferState(
    val isRunning: Boolean = false,
    val serverUrl: String = "",
    val errorMessage: String? = null,
    val receivedFiles: List<TransferredTrackItem> = emptyList()
)

/**
 * Lightweight, zero-dependency HTTP/1.1 LAN transfer server.
 * Only binds a ServerSocket while explicitly started by the user; closes immediately on stop().
 */
class WifiTransferServer(
    private val context: Context,
    private val onAudioFileSaved: (String) -> Unit
) {
    private val _state = MutableStateFlow(WifiTransferState())
    val state: StateFlow<WifiTransferState> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null
    @Volatile private var serverSocket: ServerSocket? = null

    fun start() {
        if (_state.value.isRunning) return
        val ip = resolveLocalWifiIpv4(context)
        if (ip == null) {
            _state.value = WifiTransferState(
                isRunning = false,
                errorMessage = "Conecta tu S25+ a la misma red Wi-Fi que tu PC para iniciar."
            )
            return
        }

        val boundSocket = bindAvailablePort()
        if (boundSocket == null) {
            _state.value = WifiTransferState(
                isRunning = false,
                errorMessage = "No se pudo abrir un puerto local disponible (8080–8090)."
            )
            return
        }

        serverSocket = boundSocket
        val port = boundSocket.localPort
        val url = "http://$ip:$port"
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope

        _state.update {
            it.copy(
                isRunning = true,
                serverUrl = url,
                errorMessage = null
            )
        }

        acceptJob = newScope.launch {
            while (isActive && !boundSocket.isClosed) {
                val client = runCatching { boundSocket.accept() }.getOrNull() ?: break
                launch {
                    handleClient(client)
                }
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope?.cancel()
        scope = null
        _state.update { it.copy(isRunning = false) }
    }

    private fun bindAvailablePort(): ServerSocket? {
        for (port in 8080..8090) {
            val socket = runCatching { ServerSocket(port) }.getOrNull()
            if (socket != null) return socket
        }
        return null
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 60_000
            val input = BufferedInputStream(client.getInputStream(), 32 * 1024)
            val output = client.getOutputStream()

            val requestLine = readAsciiLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1].substringBefore("?")

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readAsciiLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            when {
                method == "OPTIONS" -> {
                    writeResponse(output, 204, "No Content", "text/plain", ByteArray(0))
                }
                method == "GET" && (path == "/" || path == "/index.html") -> {
                    val htmlBytes = WEB_UI_HTML.toByteArray(StandardCharsets.UTF_8)
                    writeResponse(output, 200, "OK", "text/html; charset=utf-8", htmlBytes)
                }
                method == "GET" && path == "/status" -> {
                    val count = _state.value.receivedFiles.size
                    val json = """{"running":true,"received":$count}""".toByteArray(StandardCharsets.UTF_8)
                    writeResponse(output, 200, "OK", "application/json; charset=utf-8", json)
                }
                method == "POST" && path == "/upload" -> {
                    handleUpload(input, output, headers)
                }
                else -> {
                    writeResponse(output, 404, "Not Found", "text/plain; charset=utf-8", "Not Found".toByteArray())
                }
            }
        }
    }

    private fun handleUpload(
        input: InputStream,
        output: OutputStream,
        headers: Map<String, String>
    ) {
        val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
        val rawName = headers["x-filename"] ?: ""
        val decodedName = runCatching {
            URLDecoder.decode(rawName, "UTF-8")
        }.getOrDefault(rawName)

        val safeName = sanitizeFileName(decodedName)
        val ext = safeName.substringAfterLast('.', "").lowercase()

        if (contentLength <= 0L || contentLength > MAX_FILE_SIZE_BYTES) {
            writeResponse(
                output,
                400,
                "Bad Request",
                "application/json; charset=utf-8",
                """{"ok":false,"error":"Tamaño de archivo inválido"}""".toByteArray()
            )
            return
        }

        if (ext !in ALLOWED_EXTENSIONS) {
            drainBytes(input, contentLength)
            writeResponse(
                output,
                400,
                "Bad Request",
                "application/json; charset=utf-8",
                """{"ok":false,"error":"Formato no soportado (.$ext)"}""".toByteArray()
            )
            return
        }

        val saved = saveStreamToMusicLibrary(safeName, ext, input, contentLength)
        if (saved) {
            _state.update { st ->
                st.copy(
                    receivedFiles = listOf(TransferredTrackItem(safeName, contentLength)) + st.receivedFiles
                )
            }
            if (ext != "lrc") {
                onAudioFileSaved(safeName)
            }
            writeResponse(
                output,
                200,
                "OK",
                "application/json; charset=utf-8",
                """{"ok":true}""".toByteArray()
            )
        } else {
            writeResponse(
                output,
                500,
                "Internal Server Error",
                "application/json; charset=utf-8",
                """{"ok":false,"error":"Error al guardar el archivo en el teléfono"}""".toByteArray()
            )
        }
    }

    private fun saveStreamToMusicLibrary(
        fileName: String,
        ext: String,
        input: InputStream,
        contentLength: Long
    ): Boolean {
        val mimeType = mimeTypeForExtension(ext)
        if (ext == "lrc") {
            return runCatching {
                val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                val targetDir = File(musicDir, "Aura Music").apply { mkdirs() }
                val outFile = File(targetDir, fileName)
                FileOutputStream(outFile).use { fos ->
                    copyExactBytes(input, fos, contentLength)
                }
                true
            }.getOrDefault(false)
        }

        return runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Aura Music")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            val copied = resolver.openOutputStream(uri)?.use { out ->
                copyExactBytes(input, out, contentLength)
            } ?: false
            if (!copied) {
                resolver.delete(uri, null, null)
                return false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            true
        }.getOrDefault(false)
    }

    private fun copyExactBytes(input: InputStream, output: OutputStream, totalBytes: Long): Boolean {
        val buffer = ByteArray(32 * 1024)
        var remaining = totalBytes
        while (remaining > 0L) {
            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read <= 0) return false
            output.write(buffer, 0, read)
            remaining -= read
        }
        output.flush()
        return true
    }

    private fun drainBytes(input: InputStream, totalBytes: Long) {
        val buffer = ByteArray(8192)
        var remaining = totalBytes
        while (remaining > 0L) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read <= 0) break
            remaining -= read
        }
    }

    private fun readAsciiLine(input: InputStream): String? {
        val out = ByteArrayOutputStream(128)
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString("UTF-8")
            }
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, StandardCharsets.UTF_8)
            }
            out.write(b)
            prev = b
            if (out.size() > 8192) break
        }
        return out.toString("UTF-8")
    }

    private fun writeResponse(
        output: OutputStream,
        statusCode: Int,
        statusText: String,
        contentType: String,
        body: ByteArray
    ) {
        val header = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: X-Filename, Content-Type\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        if (body.isNotEmpty()) {
            output.write(body)
        }
        output.flush()
    }

    companion object {
        private const val MAX_FILE_SIZE_BYTES = 250L * 1024L * 1024L // 250 MB per track (supports hi-res FLAC)

        val ALLOWED_EXTENSIONS = setOf("mp3", "flac", "m4a", "wav", "ogg", "opus", "aac", "lrc")

        fun sanitizeFileName(raw: String): String {
            val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
            val cleaned = base.replace(Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]"), "_").trim()
            return cleaned.take(140).ifBlank { "track_${System.currentTimeMillis()}.mp3" }
        }

        fun mimeTypeForExtension(ext: String): String = when (ext.lowercase()) {
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "m4a", "aac" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "opus" -> "audio/opus"
            "lrc" -> "text/plain"
            else -> "audio/*"
        }

        fun resolveLocalWifiIpv4(context: Context): String? {
            // 1. Prefer active Wi-Fi LinkProperties on Android 10-15
            runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val active = cm?.activeNetwork
                val caps = active?.let { cm.getNetworkCapabilities(it) }
                if (active != null && caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                    val lp = cm.getLinkProperties(active)
                    val ipv4 = lp?.linkAddresses
                        ?.mapNotNull { it.address as? Inet4Address }
                        ?.firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    if (ipv4 != null) return ipv4.hostAddress
                }
            }
            // 2. Fallback scan of wlan/local interfaces
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                interfaces
                    .filter { it.isUp && !it.isLoopback }
                    .sortedByDescending { it.name.startsWith("wlan") }
                    .flatMap { it.inetAddresses.toList() }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress
            }.getOrNull()
        }

        private val WEB_UI_HTML = """
<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1" />
<title>Aura Music — Transferencia Wi-Fi</title>
<style>
  :root { --bg:#0E0E10; --card:#161619; --border:#27272C; --ivory:#F2F0EA; --muted:#9A9AA6; }
  * { box-sizing:border-box; margin:0; padding:0; font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif; }
  body { background:var(--bg); color:#F5F5F7; min-height:100vh; display:flex; align-items:center; justify-content:center; padding:24px; }
  .wrap { width:100%; max-width:560px; background:var(--card); border:1px solid var(--border); border-radius:22px; padding:28px; }
  h1 { font-size:24px; font-weight:700; letter-spacing:-0.02em; }
  .sub { color:var(--muted); font-size:14px; margin-top:6px; margin-bottom:22px; }
  .drop { border:2px dashed #34343C; border-radius:16px; padding:36px 20px; text-align:center; transition:0.15s; cursor:pointer; }
  .drop.over { border-color:var(--ivory); background:rgba(242,240,234,0.06); }
  .drop p { font-size:15px; color:#E8E8EE; margin-bottom:16px; }
  .btns { display:flex; gap:10px; justify-content:center; flex-wrap:wrap; }
  button { background:var(--ivory); color:#0E0E10; border:none; border-radius:999px; padding:10px 18px; font-size:13px; font-weight:600; cursor:pointer; }
  button.sec { background:#232329; color:#F5F5F7; }
  .bar-bg { height:6px; background:#232329; border-radius:999px; margin-top:18px; overflow:hidden; display:none; }
  .bar { height:100%; width:0%; background:var(--ivory); transition:width 0.15s; }
  .status { font-size:13px; color:var(--muted); margin-top:12px; min-height:18px; }
  .list { margin-top:14px; max-height:220px; overflow:auto; display:flex; flex-direction:column; gap:6px; }
  .item { display:flex; justify-content:space-between; font-size:13px; padding:8px 12px; background:#121215; border-radius:10px; }
  .ok { color:#9AE6B4; } .err { color:#FEB2B2; }
</style>
</head>
<body>
<div class="wrap">
  <h1>Aura Music</h1>
  <div class="sub">Arrastra tus MP3, FLAC, M4A, WAV o .lrc directo a tu Samsung Galaxy S25+ sin cable.</div>
  <div id="drop" class="drop">
    <p>Suelta archivos o carpetas aquí</p>
    <div class="btns">
      <button type="button" onclick="document.getElementById('f').click()">Elegir canciones</button>
      <button type="button" class="sec" onclick="document.getElementById('d').click()">Elegir carpeta</button>
    </div>
    <input id="f" type="file" multiple accept=".mp3,.flac,.m4a,.wav,.ogg,.opus,.aac,.lrc" style="display:none" />
    <input id="d" type="file" webkitdirectory directory multiple style="display:none" />
  </div>
  <div id="barBg" class="bar-bg"><div id="bar" class="bar"></div></div>
  <div id="status" class="status"></div>
  <div id="list" class="list"></div>
</div>
<script>
const allowed = new Set(['mp3','flac','m4a','wav','ogg','opus','aac','lrc']);
const drop = document.getElementById('drop');
const statusEl = document.getElementById('status');
const barBg = document.getElementById('barBg');
const bar = document.getElementById('bar');
const list = document.getElementById('list');

['dragenter','dragover'].forEach(ev => drop.addEventListener(ev, e => { e.preventDefault(); drop.classList.add('over'); }));
['dragleave','drop'].forEach(ev => drop.addEventListener(ev, e => { e.preventDefault(); drop.classList.remove('over'); }));
drop.addEventListener('drop', e => uploadFiles(Array.from(e.dataTransfer.files)));
document.getElementById('f').addEventListener('change', e => uploadFiles(Array.from(e.target.files)));
document.getElementById('d').addEventListener('change', e => uploadFiles(Array.from(e.target.files)));

async function uploadFiles(files) {
  const valid = files.filter(f => allowed.has((f.name.split('.').pop() || '').toLowerCase()));
  if (!valid.length) { statusEl.textContent = 'No se encontraron archivos de audio o .lrc válidos.'; return; }
  barBg.style.display = 'block';
  let okCount = 0;
  for (let i = 0; i < valid.length; i++) {
    const file = valid[i];
    statusEl.textContent = 'Enviando (' + (i + 1) + '/' + valid.length + '): ' + file.name;
    bar.style.width = Math.round(((i) / valid.length) * 100) + '%';
    const row = document.createElement('div');
    row.className = 'item';
    row.innerHTML = '<span>' + file.name.replace(/</g,'&lt;') + '</span><span>...</span>';
    list.prepend(row);
    try {
      const res = await fetch('/upload', {
        method: 'POST',
        headers: { 'X-Filename': encodeURIComponent(file.name) },
        body: file
      });
      if (res.ok) {
        okCount++;
        row.lastChild.className = 'ok';
        row.lastChild.textContent = 'Listo';
      } else {
        row.lastChild.className = 'err';
        row.lastChild.textContent = 'Error';
      }
    } catch {
      row.lastChild.className = 'err';
      row.lastChild.textContent = 'Sin conexión';
    }
  }
  bar.style.width = '100%';
  statusEl.textContent = 'Completado: ' + okCount + ' de ' + valid.length + ' archivos enviados a Music/Aura Music.';
}
</script>
</body>
</html>
        """.trimIndent()
    }
}
