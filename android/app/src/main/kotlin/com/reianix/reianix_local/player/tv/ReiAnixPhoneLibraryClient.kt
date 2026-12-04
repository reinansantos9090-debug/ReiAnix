package com.reianix.reianix_local.player.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.LinkAddress
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.*
import kotlin.coroutines.coroutineContext

internal data class PhoneShareHost(val name: String, val origin: String)
internal data class PhoneShareEpisode(
    val id: String, val animeId: String, val title: String, val season: Int,
    val number: Double, val poster: Boolean, val progress: Double, val watched: Boolean,
)
internal data class PhoneShareAnime(val id: String, val title: String, val description: String,
    val genres: String, val year: Int, val favorite: Boolean, val episodes: List<PhoneShareEpisode>)
internal data class PhoneShareCatalog(val animes: List<PhoneShareAnime> = emptyList())

/** Existing Roku-compatible private-LAN protocol. No remote URLs or cloud dependency. */
internal class ReiAnixPhoneLibraryClient(context: Context) {
    private val cm = requireNotNull(context.applicationContext.getSystemService(ConnectivityManager::class.java))
    private val deviceName = ("Android TV • " + Build.MODEL).take(80)
    private data class Lan(val network: Network, val address: LinkAddress)
    private data class Session(val host: PhoneShareHost, val token: String, val lan: Lan)
    @Volatile private var session: Session? = null
    private val idPattern = Regex("[a-f0-9]{32}")

    private fun lan(): Lan = cm.allNetworks.firstNotNullOfOrNull { network ->
        val caps = cm.getNetworkCapabilities(network)
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true &&
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) != true) null
        else cm.getLinkProperties(network)?.linkAddresses.orEmpty()
            .firstOrNull { it.address is Inet4Address && it.address.isSiteLocalAddress }
            ?.let { Lan(network, it) }
    } ?: error("Conecte a TV à mesma rede Wi-Fi do celular.")

    private fun sameSubnet(ip: InetAddress, local: LinkAddress): Boolean {
        if (ip !is Inet4Address || !ip.isSiteLocalAddress) return false
        val a = ip.address; val b = local.address.address
        return (0 until local.prefixLength).all { i ->
            val mask = 1 shl (7 - i % 8)
            (a[i / 8].toInt() and mask) == (b[i / 8].toInt() and mask)
        }
    }
    private fun validOrigin(origin: String, lan: Lan, sender: InetAddress? = null): Boolean {
        val uri = runCatching { URI(origin) }.getOrNull() ?: return false
        val host = uri.host ?: return false
        if (uri.scheme != "http" || uri.port !in 1..65535 || uri.userInfo != null ||
            !uri.rawPath.isNullOrEmpty() || uri.rawQuery != null || uri.fragment != null ||
            !Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}").matches(host)) return false
        val ip = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
        return ip.hostAddress == host && sameSubnet(ip, lan.address) && (sender == null || sender == ip)
    }
    private fun ensureLan(lan: Lan) {
        check(cm.getLinkProperties(lan.network)?.linkAddresses.orEmpty().contains(lan.address)) { "Rede alterada. Conecte novamente." }
    }

    suspend fun discover(): List<PhoneShareHost> = withContext(Dispatchers.IO) {
        val lan = lan()
        val found = linkedMapOf<String, PhoneShareHost>()
        DatagramSocket(null).use { socket ->
            lan.network.bindSocket(socket)
            socket.bind(InetSocketAddress(lan.address.address, 0))
            socket.broadcast = true
            socket.soTimeout = 300
            val payload = JSONObject().put("type", "reianix-roku-discover-v1").put("name", deviceName).toString().toByteArray()
            val targets = linkedSetOf(InetAddress.getByName("255.255.255.255"))
            val bytes = lan.address.address.address.copyOf()
            for (i in lan.address.prefixLength until 32) {
                bytes[i / 8] = (bytes[i / 8].toInt() or (1 shl (7 - i % 8))).toByte()
            }
            targets.add(InetAddress.getByAddress(bytes))
            val start = android.os.SystemClock.elapsedRealtime()
            var lastSend = -1000L
            while (android.os.SystemClock.elapsedRealtime() - start < 3500 && found.size < 20) {
                coroutineContext.ensureActive()
                val elapsed = android.os.SystemClock.elapsedRealtime() - start
                if (elapsed - lastSend >= 900) {
                    targets.forEach { target -> runCatching { socket.send(DatagramPacket(payload, payload.size, target, 45873)) } }
                    lastSend = elapsed
                }
                val packet = DatagramPacket(ByteArray(2048), 2048)
                try { socket.receive(packet) } catch (_: SocketTimeoutException) { continue }
                val response = runCatching { JSONObject(String(packet.data, 0, packet.length, Charsets.UTF_8)) }.getOrNull() ?: continue
                val origin = response.optString("origin")
                if (response.optString("type") == "reianix-phone-v1" && validOrigin(origin, lan, packet.address)) {
                    found[origin] = PhoneShareHost(response.optString("name", "ReiAnix").take(80), origin)
                }
            }
        }
        found.values.toList()
    }

    private fun request(lan: Lan, host: PhoneShareHost, path: String, body: JSONObject? = null, limit: Int = 5_000_000): JSONObject {
        ensureLan(lan)
        check(validOrigin(host.origin, lan)) { "Endereço indisponível." }
        val connection = lan.network.openConnection(URL(host.origin + path)) as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 3500
            connection.readTimeout = 12000
            connection.useCaches = false
            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            check(connection.responseCode == 200) { "Sessão indisponível. Conecte novamente." }
            val data = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    check(data.size() + count <= limit) { "Resposta muito grande." }
                    data.write(buffer, 0, count)
                }
            }
            return JSONObject(data.toString("UTF-8"))
        } finally { connection.disconnect() }
    }

    suspend fun pair(host: PhoneShareHost, code: String) = withContext(Dispatchers.IO) {
        require(Regex("[0-9]{6}").matches(code)) { "Digite seis números." }
        val lan = lan()
        val response = request(lan, host, "/pair", JSONObject().put("code", code), 4096)
        val token = response.optString("token")
        check(response.optBoolean("ok") && idPattern.matches(token)) { "Código incorreto ou expirado. Confirme a TV no celular." }
        session = Session(host, token, lan)
    }
    private fun current(): Session = requireNotNull(session) { "Conecte ao celular primeiro." }.also { ensureLan(it.lan) }
    private fun endpoint(s: Session, kind: String, id: String): String {
        require(idPattern.matches(id))
        require(kind == "poster" || kind == "media")
        return s.host.origin + "/" + s.token + "/" + kind + "/" + id
    }
    fun posterUrl(id: String): String? = runCatching { endpoint(current(), "poster", id) }.getOrNull()
    fun mediaUrl(id: String): String = endpoint(current(), "media", id)
    fun disconnect() { session = null }

    suspend fun catalog(): PhoneShareCatalog = withContext(Dispatchers.IO) {
        val s = current()
        val json = request(s.lan, s.host, "/" + s.token + "/catalog")
        check(json.optInt("version") == 3 && json.optBoolean("native")) { "Atualize o ReiAnix no celular." }
        val episodes = json.optJSONArray("items").objects(2000).mapNotNull { row ->
            val id = row.optString("id"); val aid = row.optString("animeId")
            if (!idPattern.matches(id) || !idPattern.matches(aid)) null else PhoneShareEpisode(
                id, aid, row.optString("episode").take(250), row.optInt("season", 1), row.optDouble("number", 0.0),
                row.optBoolean("poster"), row.optDouble("progress", 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0, row.optBoolean("watched"))
        }.distinctBy { it.id }.groupBy { it.animeId }
        PhoneShareCatalog(json.optJSONArray("animes").objects(2000).mapNotNull { row ->
            val id = row.optString("id")
            val list = episodes[id].orEmpty().sortedWith(compareBy<PhoneShareEpisode> { it.season }.thenBy { it.number }.thenBy { it.title })
            if (!idPattern.matches(id) || list.isEmpty()) null else PhoneShareAnime(id, row.optString("title").take(250),
                row.optString("description").take(1400), row.optString("genres").take(240),
                row.optInt("year"), row.optBoolean("favorite"), list)
        }.distinctBy { it.id })
    }
    suspend fun sync(kind: String, id: String, value: Boolean = false, position: Double = 0.0, duration: Double? = null) = withContext(Dispatchers.IO) {
        require(idPattern.matches(id) && kind in setOf("progress", "watched", "favorite"))
        val s = current()
        val body = JSONObject().put("kind", kind).put("id", id).put("value", value)
            .put("time", System.currentTimeMillis() / 1000.0).put("position", position)
        duration?.takeIf { it.isFinite() && it > 0 }?.let { body.put("duration", it) }
        check(request(s.lan, s.host, "/" + s.token + "/sync", body, 4096).optBoolean("ok")) { "Não foi possível sincronizar." }
    }
    private fun JSONArray?.objects(max: Int): List<JSONObject> =
        if (this == null) emptyList() else (0 until minOf(length(), max)).mapNotNull { optJSONObject(it) }
}
