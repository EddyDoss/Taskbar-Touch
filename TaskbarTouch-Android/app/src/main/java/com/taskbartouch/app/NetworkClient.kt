package com.taskbartouch.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * The only unverified TLS connection is probeFingerprint(): it reads the certificate, sends NO
 * user data and never performs an HTTP request. The user compares the fingerprint shown by Windows.
 * All subsequent API calls require an exact SHA-256 certificate match (certificate pinning).
 */
object NetworkClient {
    private var cachedTlsFingerprint: String? = null
    private var cachedTlsContext: SSLContext? = null
    fun fingerprint(cert: X509Certificate): String = MessageDigest.getInstance("SHA-256")
        .digest(cert.encoded).joinToString("") { "%02X".format(it.toInt() and 0xff) }

    fun probeFingerprint(host: String, port: Int): String {
        var seen: X509Certificate? = null
        val probe = object : X509TrustManager {
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                seen = chain.firstOrNull() ?: error("Certificat TLS manquant")
            }
        }
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf<TrustManager>(probe), SecureRandom())
        (ctx.socketFactory.createSocket(host, port) as SSLSocket).use { sock ->
            sock.soTimeout = 6000
            sock.startHandshake()
        }
        return fingerprint(seen ?: error("Certificat absent"))
    }

    @Synchronized
    private fun pinnedContext(fp: String): SSLContext {
        // Le kiosque interroge l'agent en continu. Réutiliser la même socket factory
        // évite de reconstruire trois contextes TLS à chaque rafraîchissement.
        if (cachedTlsFingerprint == fp) cachedTlsContext?.let { return it }
        val trust = object : X509TrustManager {
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                val leaf = chain.firstOrNull() ?: throw java.security.cert.CertificateException("Sans certificat")
                if (!MessageDigest.isEqual(fingerprint(leaf).toByteArray(), fp.toByteArray()))
                    throw java.security.cert.CertificateException("Empreinte du PC différente : connexion REFUSÉE")
            }
        }
        return SSLContext.getInstance("TLS").also {
            it.init(null, arrayOf<TrustManager>(trust), SecureRandom())
            cachedTlsFingerprint = fp
            cachedTlsContext = it
        }
    }

    private fun connection(host: String, port: Int, fp: String, path: String,
                           p: Pairing? = null, method: String = "GET"): HttpsURLConnection {
        val hostUrl = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
        val url = URL("https://$hostUrl:$port$path")
        val c = url.openConnection() as HttpsURLConnection
        c.sslSocketFactory = pinnedContext(fp).socketFactory
        // The identity is the user-verified exact TLS certificate; the IP may change with DHCP.
        // Do not use this verifier for any other host or connection.
        c.hostnameVerifier = javax.net.ssl.HostnameVerifier { name, session ->
            name == url.host && try {
                fingerprint(session.peerCertificates.first() as X509Certificate) == fp
            } catch (_: Exception) { false }
        }
        c.connectTimeout = 5000; c.readTimeout = 12000
        c.requestMethod = method
        c.setRequestProperty("Accept", "application/json")
        if (p != null) {
            c.setRequestProperty("X-Device-Id", p.deviceId)
            c.setRequestProperty("X-Device-Token", p.token)
        }
        return c
    }

    private fun body(c: HttpsURLConnection, allowFocusConflict: Boolean = false): String {
        try {
            val success = c.responseCode in 200..299 || (allowFocusConflict && c.responseCode == 409)
            val stream = if (c.responseCode in 200..299) c.inputStream else c.errorStream
            val txt = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (!success) {
                val error=runCatching {JSONObject(txt)}.getOrNull()
                val detail=error?.optString("message",txt) ?: txt
                val message=UiText.bridgeError(error?.optString("code","").orEmpty(),detail)
                throw IllegalStateException("HTTP ${c.responseCode}: ${message.take(360)}")
            }
            return txt
        } finally { c.disconnect() }
    }

    private fun send(c: HttpsURLConnection, payload: JSONObject, allowFocusConflict: Boolean = false): JSONObject {
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        val b = payload.toString().toByteArray(Charsets.UTF_8)
        c.setFixedLengthStreamingMode(b.size)
        c.outputStream.use { it.write(b) }
        val result=JSONObject(body(c, allowFocusConflict))
        if(!result.optBoolean("success",true) && result.has("code"))
            result.put("message",UiText.bridgeError(result.optString("code",""),result.optString("message","")))
        return result
    }

    fun pair(host: String, port: Int, fp: String, deviceId: String, pin: String): Pairing {
        val info = JSONObject(body(connection(host, port, fp, "/api/v1/info")))
        if (info.getInt("protocol") != WireProtocol.VERSION || info.getString("fingerprint") != fp)
            throw SecurityException("PC ou protocole inattendu")
        val request = JSONObject().put("deviceId", deviceId).put("deviceName", ("Taskbar Touch · " + android.os.Build.MODEL.take(48))).put("pin", pin)
        val result = send(connection(host, port, fp, "/api/v1/pair", method = "POST"), request)
        return Pairing(host, port, fp, deviceId, result.getString("token"), info.getString("name"))
    }

    /** R9.9 : inventaire unique. Une erreur réseau n'est jamais une liste d'onglets vide. */
    fun state(p: Pairing): JSONObject = try {
        JSONObject(body(connection(p.host, p.port, p.fingerprint, "/api/v1/state", p)))
    } catch (ex: Exception) {
        if (ex.message?.startsWith("HTTP 404:") != true) throw ex
        // Compatibilité de lecture avec R9.8, uniquement en cas de route absente.
        JSONObject().put("displays", displays(p)).put("windows", windows(p)).put("tabs", tabs(p))
    }

    fun touchWindow(p: Pairing, window: TaskWindow, monitorId: String, maximize: Boolean,
                    allowMinimize: Boolean, directMaximize: Boolean = false, toggleMaximize: Boolean = false): JSONObject {
        val tab = window.kind == "tab"
        val path = if (tab) "/api/v1/tabs/touch" else "/api/v1/windows/touch"
        return send(connection(p.host, p.port, p.fingerprint, path, p, "POST"),
            JSONObject().put(if (tab) "tabId" else "windowId", window.id)
                .put("monitorId", monitorId).put("maximize", maximize)
                .put("allowMinimize", allowMinimize).put("directMaximize",directMaximize)
                .put("toggleMaximize",toggleMaximize), allowFocusConflict = true)
    }

    fun status(p: Pairing) = JSONObject(body(connection(p.host, p.port, p.fingerprint, "/api/v1/status", p)))
    fun tiles(p: Pairing) = JSONArray(body(connection(p.host, p.port, p.fingerprint, "/api/v1/tiles", p)))
    fun action(p: Pairing, id: String) = send(connection(p.host, p.port, p.fingerprint, "/api/v1/action", p, "POST"),
        JSONObject().put("tileId", id))
    fun displays(p: Pairing): JSONArray = JSONArray(body(connection(p.host, p.port, p.fingerprint, "/api/v1/displays", p)))
    fun windows(p: Pairing): JSONArray = JSONArray(body(connection(p.host, p.port, p.fingerprint, "/api/v1/windows", p)))
    fun windowFavorites(p: Pairing): JSONArray = JSONArray(body(connection(p.host, p.port, p.fingerprint, "/api/v1/windows/favorites", p)))
    fun activateWindow(p: Pairing, windowId: String): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/windows/activate", p, "POST"),
        JSONObject().put("windowId", windowId), allowFocusConflict = true)
    fun favoriteWindow(p: Pairing, windowId: String): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/windows/favorites", p, "POST"),
        JSONObject().put("windowId", windowId))
    fun unfavoriteWindow(p: Pairing, favoriteId: String): Unit {
        require(Regex("[0-9a-fA-F]{32}").matches(favoriteId)) { "Identifiant favori incorrect" }
        body(connection(p.host, p.port, p.fingerprint, "/api/v1/windows/favorites/$favoriteId", p, "DELETE"))
    }
    fun clipboardGet(p: Pairing): String = JSONObject(body(connection(p.host, p.port, p.fingerprint, "/api/v1/clipboard", p))).getString("text")
    fun clipboardSet(p: Pairing, text: String) = send(connection(p.host, p.port, p.fingerprint, "/api/v1/clipboard", p, "POST"),
        JSONObject().put("text", text).put("mode", "clipboard"))
    fun sendText(p: Pairing, text: String, mode: String) = send(connection(p.host, p.port, p.fingerprint, "/api/v1/text", p, "POST"),
        JSONObject().put("text", text).put("mode", mode))
    fun mouse(p: Pairing, dx: Int, dy: Int, click: Boolean) = send(connection(p.host, p.port, p.fingerprint, "/api/v1/mouse", p, "POST"),
        JSONObject().put("dx", dx).put("dy", dy).put("click", click))

    fun upload(p: Pairing, context: Context, uri: Uri, name: String): String {
        // Stage into private cache to calculate Content-Length; the server rejects unbounded/chunked uploads.
        val temp = kotlin.io.path.createTempFile(context.cacheDir.toPath(), "s8pc-", ".upload").toFile()
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { out ->
                    val buf = ByteArray(8192); var total = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        total += n; if (total > 25 * 1024 * 1024) throw IllegalArgumentException("Fichier >25 Mo")
                        out.write(buf, 0, n)
                    }
                }
            } ?: error("Lecture impossible")
            val c = connection(p.host, p.port, p.fingerprint, "/api/v1/files/upload", p, "POST")
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/octet-stream")
            c.setRequestProperty("X-Filename", Uri.encode(name))
            c.setFixedLengthStreamingMode(temp.length().toInt())
            c.outputStream.use { out -> temp.inputStream().use { it.copyTo(out) } }
            return JSONObject(body(c)).getString("fileName")
        } finally { temp.delete() }
    }

    fun outbox(p: Pairing): JSONArray = JSONArray(body(connection(p.host, p.port, p.fingerprint, "/api/v1/files/outbox", p)))
    fun download(p: Pairing, filename: String, dest: OutputStream) {
        val c = connection(p.host, p.port, p.fingerprint,
            "/api/v1/files/outbox/${Uri.encode(filename)}", p)
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            c.inputStream.use { it.copyTo(dest) }
        } finally { c.disconnect() }
    }

    /** Extension Taskbar Touch v1 : agent Windows à fournir dans l'archive suivante. */
    fun moveWindow(p: Pairing, windowId: String, monitorId: String, maximize: Boolean = false): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/windows/move", p, "POST"),
        JSONObject().put("windowId", windowId).put("monitorId", monitorId).put("maximize", maximize),
        allowFocusConflict = true)

    fun minimizeWindow(p: Pairing, windowId: String): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/windows/minimize", p, "POST"),
        JSONObject().put("windowId", windowId))

    /** R9.7 : fermeture normale Win32 (WM_CLOSE), pas de terminaison forcée. */
    fun closeWindow(p: Pairing, windowId: String): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/windows/close", p, "POST"),
        JSONObject().put("windowId", windowId))
    fun toggleMaximizeWindow(p: Pairing, windowId: String): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/windows/toggle-maximize", p, "POST"),
        JSONObject().put("windowId", windowId))
    fun closeTab(p: Pairing, tabId: String): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/tabs/close", p, "POST"),
        JSONObject().put("tabId", tabId))
    fun toggleMaximizeTab(p: Pairing, tabId: String): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/tabs/toggle-maximize", p, "POST"),
        JSONObject().put("tabId", tabId))

    /** Optional Chrome/Edge extension route. HTTP 404 = aucune extension connectée. */
    fun tabs(p: Pairing): JSONArray = try {
        JSONArray(body(connection(p.host, p.port, p.fingerprint, "/api/v1/tabs", p)))
    } catch (e: Exception) {
        if (e.message?.startsWith("HTTP 404:") == true) JSONArray() else throw e
    }

    fun activateTab(p: Pairing, tabId: String): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/tabs/activate", p, "POST"),
        JSONObject().put("tabId", tabId))
    fun moveTab(p: Pairing, tabId: String, monitorId: String, maximize: Boolean): JSONObject = send(
        connection(p.host, p.port, p.fingerprint, "/api/v1/tabs/move", p, "POST"),
        JSONObject().put("tabId", tabId).put("monitorId", monitorId).put("maximize", maximize),
        allowFocusConflict = true)

    /** Fixed APIs only. The client never supplies a local executable/path to the launcher. */
    fun capabilities(p: Pairing) = readR10(p,"capabilities")
    fun readR10(p: Pairing, endpoint: String): JSONObject {
        require(endpoint in setOf("capabilities","remote/state","pins","browser/status"))
        return JSONObject(body(connection(p.host,p.port,p.fingerprint,"/api/v1/$endpoint",p)))
    }
    fun remote(p: Pairing, command: String) = postR10(p,"remote/action",JSONObject().put("command",command))
    fun postR10(p: Pairing, endpoint: String, data: JSONObject): JSONObject {
        require(endpoint in setOf("remote/action","remote/audio","preferences","windows/layout","tabs/layout","pins/launch","remote/power/prepare","remote/power/confirm"))
        return send(connection(p.host,p.port,p.fingerprint,"/api/v1/$endpoint",p,"POST"),data,allowFocusConflict=true)
    }
    fun layout(p: Pairing, item: TaskWindow, monitor: String, layout: String): JSONObject = postR10(p,
        if(item.kind=="tab") "tabs/layout" else "windows/layout",JSONObject()
            .put(if(item.kind=="tab") "tabId" else "windowId",item.id).put("monitorId",monitor).put("layout",layout))

}
