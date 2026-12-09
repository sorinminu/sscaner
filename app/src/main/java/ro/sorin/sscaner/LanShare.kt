package ro.sorin.sscaner

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Collections

/**
 * Server HTTP minim, doar pentru rețeaua locală: servește PDF-urile din depozit.
 * Toate rutele sunt sub un token aleatoriu, iar serverul pornește doar cât e deschisă fereastra de partajare.
 */
class LanShare(private val root: File, private val notFound: String, private val noDocs: String) {
    val token: String = randomToken()
    var port: Int = 0
        private set

    private var server: ServerSocket? = null

    @Volatile private var running = false

    /** true dacă serverul folosește TLS; altfel rămâne HTTP (doar dacă Keystore nu e disponibil). */
    var secure: Boolean = false
        private set

    fun start() {
        // Port fix, ca să fie ușor de tastat; dacă e ocupat, luăm unul liber.
        val factory: javax.net.ServerSocketFactory? = null  // HTTP simplu pe rețeaua locală, cu cod în adresă
        secure = false
        fun bind(p: Int): ServerSocket = factory?.createServerSocket(p) ?: ServerSocket(p)
        val socket = runCatching { bind(PREFERRED_PORT) }.getOrElse { bind(0) }
        server = socket
        port = socket.localPort
        running = true
        Thread {
            while (running) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                Thread {
                    runCatching { handle(client) }
                    runCatching { client.close() }
                }.start()
            }
        }.apply { isDaemon = true }.start()
    }

    fun stop() {
        running = false
        runCatching { server?.close() }
        server = null
    }

    private fun handle(client: Socket) {
        client.soTimeout = 10_000
        val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.ISO_8859_1))
        val requestLine = reader.readLine() ?: return
        while (true) {
            val line = reader.readLine()
            if (line.isNullOrEmpty()) break
        }
        val parts = requestLine.split(" ")
        val path = parts.getOrNull(1)?.substringBefore('?') ?: return
        val out = client.getOutputStream()
        val prefix = "/$token"

        if (parts[0] != "GET" || !path.startsWith(prefix)) {
            respondText(out, "404 Not Found", notFound)
            return
        }
        val rest = path.removePrefix(prefix)
        when {
            rest.isEmpty() || rest == "/" -> respondText(out, "200 OK", listPage(), "text/html; charset=utf-8")
            rest.startsWith("/file/") -> sendFile(out, URLDecoder.decode(rest.removePrefix("/file/"), "UTF-8"))
            else -> respondText(out, "404 Not Found", notFound)
        }
    }

    private fun sendFile(out: OutputStream, rel: String) {
        val file = File(root, rel)
        val allowed = runCatching {
            file.isFile && file.name.endsWith(".pdf", ignoreCase = true) &&
                file.canonicalPath.startsWith(root.canonicalPath + File.separator)
        }.getOrDefault(false)
        if (!allowed) {
            respondText(out, "404 Not Found", notFound)
            return
        }
        val name = URLEncoder.encode(file.name, "UTF-8").replace("+", "%20")
        writeHead(out, "200 OK", "application/pdf", file.length(), "filename*=UTF-8''$name")
        file.inputStream().use { it.copyTo(out) }
        out.flush()
    }

    private fun respondText(out: OutputStream, status: String, body: String, type: String = "text/plain; charset=utf-8") {
        val bytes = body.toByteArray(Charsets.UTF_8)
        writeHead(out, status, type, bytes.size.toLong())
        out.write(bytes)
        out.flush()
    }

    private fun writeHead(out: OutputStream, status: String, type: String, length: Long, disposition: String? = null) {
        val disp = disposition?.let { "Content-Disposition: inline; $it\r\n" } ?: ""
        val head = "HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: $length\r\n$disp" +
            "Connection: close\r\n\r\n"
        out.write(head.toByteArray(Charsets.UTF_8))
    }

    private fun listPage(): String {
        val prefix = "/$token"
        val items = root.walkTopDown()
            .onEnter { !it.name.startsWith(".") }
            .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) && !it.name.startsWith(".") }
            .sortedBy { it.relativeTo(root).invariantSeparatorsPath }
            .joinToString("\n") { file ->
                val rel = file.relativeTo(root).invariantSeparatorsPath
                val href = "$prefix/file/" + URLEncoder.encode(rel, "UTF-8").replace("+", "%20")
                "<li><a href=\"${esc(href)}\">${esc(rel)}</a></li>"
            }
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<title>SSCANER</title></head>" +
            "<body style=\"font-family:sans-serif;padding:16px\"><h2>SSCANER</h2>" +
            (if (items.isEmpty()) "<p>$noDocs</p>" else "<ul>$items</ul>") +
            "</body></html>"
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;")

    companion object {
        const val PREFERRED_PORT = 8765
        const val TOKEN_LENGTH = 6

        /** IP-ul rețelei Wi‑Fi active (nu al datelor mobile sau al altei interfețe). */
        private fun wifiAddress(context: android.content.Context): String? = runCatching {
            val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
            cm.allNetworks.asSequence()
                .filter { cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true }
                .flatMap { cm.getLinkProperties(it)?.linkAddresses?.asSequence() ?: emptySequence() }
                .map { it.address }
                .firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()

        /** Adresa IP din rețeaua Wi‑Fi locală. Ignorăm adresele publice, ca să nu expunem nimic pe internet. */
        fun localAddress(context: android.content.Context): String? = wifiAddress(context) ?: runCatching {
            Collections.list(NetworkInterface.getNetworkInterfaces())
                .filter { it.isUp && !it.isLoopback }
                .flatMap { Collections.list(it.inetAddresses) }
                .filter { it.isSiteLocalAddress && !it.isLoopbackAddress }
                .firstOrNull()?.hostAddress
        }.getOrNull()

        private fun randomToken(): String {
            // Scurt, dar ușor de tastat: fără litere ambigue. Accesul e doar în rețeaua locală
            // și doar cât e deschisă fereastra de partajare.
            val chars = "abcdefghijkmnpqrstuvwxyz23456789"
            val random = SecureRandom()
            return (1..TOKEN_LENGTH).map { chars[random.nextInt(chars.length)] }.joinToString("")
        }
    }
}
