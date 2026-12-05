package com.reianix.reianix_local.player.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy
import com.reianix.reianix_local.data.sqlite.ReiAnixPlaybackProgressUpdate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService
import com.reianix.reianix_local.data.sqlite.setEpisodeWatchedState
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import kotlin.concurrent.thread

internal data class ShareDevice(val address: String, val name: String)
internal data class ShareState(
    val enabled: Boolean = false,
    val devices: List<ShareDevice> = emptyList(),
    val selected: String? = null,
    val code: String? = null,
    val connected: String? = null,
    val error: String? = null,
    val hotspot: Boolean = false,
    val pairedName: String? = null,
)

/** Explicit, private-LAN-only library session; independent of single-episode casting. */
internal class ReiAnixLibraryShareServer(
    private val context: Context,
    private val publish: (ShareState) -> Unit,
) : Closeable {
    private val deps = ReiAnixAppDependencies.from(context)
    private val network = requireNotNull(context.getSystemService(ConnectivityManager::class.java))
    private val lan=ReiAnixShareLan.find(network) ?: error("Conecte ao Wi-Fi ou ative o Roteador Wi-Fi.")
    private val host=lan.address
    private val pairing=ReiAnixRokuPairing(context)
    private fun origin()="http://"+host.hostAddress+":"+server.localPort
    private val server = ServerSocket(0, 12, host)
    private val udp = try {
        DatagramSocket(null).apply {
            try { bind(InetSocketAddress(45873)); soTimeout = 1000 }
            catch (error: Exception) { close(); throw error }
        }
    } catch (error: Exception) { server.close(); throw error }
    private val clients = ConcurrentHashMap.newKeySet<Socket>()
    private val slots = Semaphore(8)
    private val random = SecureRandom()
    private val namespace = context.getSharedPreferences("roku_share", Context.MODE_PRIVATE).let { prefs ->
        prefs.getString("namespace", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("namespace", it).apply() }
    }
    private val devices = linkedMapOf<String, Pair<String, Long>>()
    @Volatile private var closed = false
    private var approved: String? = null
    private var connected: String? = null
    private var code: String? = null
    private var deadline = 0L
    private var attempts = 0
    private var token = ""
    private data class Entry(val episodeId: Long, val animeId: Long, val uri: Uri, val mime: String, val poster: File?, val banner: File?)
    private data class Snapshot(val body: ByteArray, val entries: Map<String, Entry>, val animeIds: Map<String, Long>)
    @Volatile private var snapshot = Snapshot(ByteArray(0), emptyMap(), emptyMap())
    private val snapshotLock = Any()
    private var snapshotAt = 0L

    init {
        server.soTimeout = 1000
        thread(name = "reianix-library-discovery", isDaemon = true) { discover() }
        thread(name = "reianix-library-http", isDaemon = true) {
            while (!closed) {
                val socket = try { server.accept() } catch (_: SocketTimeoutException) { continue } catch (_: IOException) { break }
                if (!sameLan(socket.inetAddress) || !slots.tryAcquire()) { socket.close(); continue }
                clients.add(socket)
                thread(name = "reianix-library-client", isDaemon = true) {
                    try { socket.use { runCatching { serve(it) } } }
                    finally { clients.remove(socket); slots.release() }
                }
            }
        }
        emit()
    }

    private fun sameLan(address:InetAddress)=lan.accepts(address) && networkPresent()
    fun networkPresent():Boolean = !closed && ReiAnixShareLan.find(network)==lan

    @Synchronized private fun emit() {
        val now = System.currentTimeMillis()
        devices.entries.removeAll { now - it.value.second > 45_000 && it.key != connected && it.key != approved }
        if (code != null && now > deadline) { code = null; approved = null }
        publish(ShareState(!closed, devices.map { ShareDevice(it.key, it.value.first) }, approved, code, connected,hotspot=lan.hotspot,pairedName=pairing.saved()?.name))
    }

    @Synchronized fun approve(address: String) {
        if (address !in devices || closed) return
        pairing.revoke()
        connected = null
        token = ""
        approved = address
        code = (100000 + random.nextInt(900000)).toString()
        attempts = 0
        deadline = System.currentTimeMillis() + 120_000
        clients.forEach { runCatching { it.close() } }
        emit()
    }

    @Synchronized fun revoke() {
        pairing.revoke()
        connected=null; token=""; approved=null; code=null
        clients.forEach { runCatching { it.close() } }
        emit()
    }

    private fun discover() {
        val buffer = ByteArray(1024)
        while (!closed) {
            try {
                val packet = DatagramPacket(buffer, buffer.size)
                udp.receive(packet)
                if (!sameLan(packet.address)) continue
                val obj = JSONObject(String(packet.data, packet.offset, packet.length, Charsets.UTF_8))
                if (obj.optString("type") != "reianix-roku-discover-v1") continue
                val name = obj.optString("name", "Roku TV").take(80)
                val address = packet.address.hostAddress ?: continue
                synchronized(this) {
                    if (devices.size >= 20 && address !in devices) return@synchronized
                    devices[address] = name to System.currentTimeMillis()
                    emit()
                }
                val response = JSONObject().put("type", "reianix-phone-v1")
                    .put("name", "ReiAnix Android")
                    .put("origin", origin()).put("hotspot",lan.hotspot).toString().toByteArray()
                udp.send(DatagramPacket(response, response.size, packet.address, packet.port))
            } catch (_: SocketTimeoutException) {
                if (!networkPresent()) { close(); return }
                emit()
            }
            catch (_: Exception) { if (closed) return }
        }
    }

    @Synchronized private fun pair(address: String, supplied: String): String? {
        if (closed || approved != address || code == null || System.currentTimeMillis() > deadline || attempts >= 5) return null
        attempts++
        if (supplied != code) {
            if (attempts >= 5) { code = null; approved = null; emit() }
            return null
        }
        pairing.create(devices[address]?.first ?: "Roku TV")
        token = UUID.randomUUID().toString().replace("-", "")
        connected = address
        code = null
        approved = null
        emit()
        return token
    }

    @Synchronized private fun authorized(address: String, supplied: String): Boolean =
        !closed && connected == address && token.isNotEmpty() && MessageDigest.isEqual(token.toByteArray(), supplied.toByteArray())

    private fun id(value: String): String = MessageDigest.getInstance("SHA-256").digest((namespace + ":" + value).toByteArray())
        .take(16).joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun mediaUri(path: String): Uri? {
        val uri = if (path.startsWith("/")) Uri.fromFile(File(path)) else Uri.parse(path)
        return uri.takeIf { it.scheme == "content" || it.scheme == "file" }
    }
    private fun image(path: String?): File? = runCatching {
        if (path.isNullOrBlank()) return null
        val file = File(if (path.startsWith("file:")) Uri.parse(path).path ?: return null else path).canonicalFile
        val roots = listOfNotNull(context.filesDir, context.cacheDir, context.getExternalFilesDir(null), context.externalCacheDir)
        file.takeIf { it.isFile && it.length() in 1..12_582_912 &&
            it.extension.lowercase() in setOf("jpg","jpeg","png","webp") &&
            roots.any { root -> it.path.startsWith(root.canonicalPath + File.separator) } }
    }.getOrNull()

    private fun catalog(): Snapshot = synchronized(snapshotLock) {
        if (System.currentTimeMillis() - snapshotAt < 3000 && snapshot.body.isNotEmpty()) return@synchronized snapshot
        val rows = runBlocking { deps.sqliteLibraryRepository.loadLibraryCatalogRows() }
        val items = JSONArray()
        val animes = JSONArray()
        val entries = linkedMapOf<String, Entry>()
        val animeIds = linkedMapOf<String, Long>()
        for (row in rows) {
            if (entries.size >= 2000) break
            val anime = row.anime
            val aid = id("anime:"+anime.id)
            val genres = row.genres.map { it.name }
            // Do not bypass the Android artwork policy when sharing the catalog.
            val restricted = ReiAnixAdultArtworkPolicy.blocked(genres) || ReiAnixAdultArtworkPolicy.blockedJson(anime.genresJson)
            val art = if (restricted) emptyList() else row.animeArtwork
            val poster = if (restricted) null else image(anime.coverCache) ?: art.filterNot { it.artworkType in setOf("banner","backdrop") }.firstNotNullOfOrNull { image(it.localPath) }
            val banner = art.filter { it.artworkType in setOf("banner","backdrop") }.firstNotNullOfOrNull { image(it.localPath) }
            var included = false
            for (ep in row.episodes) {
                if (entries.size >= 2000) break
                if (ep.missing == true || (!ep.availabilityState.isNullOrBlank() && ep.availabilityState != "available")) continue
                val mime = when (ep.fileName.substringAfterLast('.').lowercase()) {
                    "mp4","m4v" -> "video/mp4"
                    "mov" -> "video/quicktime"
                    "mkv" -> "video/x-matroska"
                    else -> continue
                }
                val uri = mediaUri(ep.path) ?: continue
                val eid = id("episode:"+ep.id)
                entries[eid] = Entry(ep.id, anime.id, uri, mime, poster, banner)
                items.put(JSONObject().put("id",eid).put("animeId",aid).put("title",anime.title.take(250))
                    .put("episode",ep.fileName.take(250)).put("season",ep.season)
                    .put("number",ep.number ?: 0).put("poster",poster != null).put("banner",banner != null)
                    .put("progress",ep.progress ?: 0).put("watched",ep.watched == true)
                    .put("recent",ep.lastPlayedAt ?: 0).put("added",anime.addedAt))
                included = true
            }
            if (included) {
                animeIds[aid] = anime.id
                animes.put(JSONObject().put("id",aid).put("favorite",anime.favorite == true)
                    .put("title",anime.title.take(250)).put("description",if(restricted) "" else anime.description.orEmpty().take(1400))
                    .put("score",anime.score ?: 0).put("year",anime.year ?: 0)
                    .put("genres",genres.joinToString(", ").take(240)).put("status",anime.status.orEmpty())
                    .put("format",anime.format.orEmpty()))
            }
        }
        Snapshot(JSONObject().put("version",3).put("native",true).put("items",items).put("animes",animes)
            .toString().toByteArray(Charsets.UTF_8), entries, animeIds).also {
            snapshot = it
            snapshotAt = System.currentTimeMillis()
        }
    }

    /** Only playback/favorite columns are read on periodic TV refreshes. */
    private fun sharedState(): JSONObject {
        val current = snapshot
        val episodes = JSONArray()
        val animes = JSONArray()
        val byEpisode = current.entries.entries.associateBy { it.value.episodeId }
        val byAnime = current.animeIds.entries.associateBy { it.value }
        runBlocking {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                deps.sqliteDatabase.readConsistentSnapshot { db ->
                    byEpisode.keys.chunked(500).forEach { ids ->
                        db.rawQuery("SELECT id,progress,watched,last_played_at FROM episodes WHERE id IN ("+ids.joinToString(","){"?"}+")",ids.map{it.toString()}.toTypedArray()).use { cursor ->
                            while(cursor.moveToNext()) {
                                val key = byEpisode[cursor.getLong(0)]?.key ?: continue
                                episodes.put(JSONObject().put("id","phone:"+key).put("phoneId",key).put("progress",cursor.getDouble(1)).put("watched",cursor.getInt(2)!=0).put("recent",cursor.getDouble(3)))
                            }
                        }
                    }
                    byAnime.keys.chunked(500).forEach { ids ->
                        db.rawQuery("SELECT id,favorite FROM anime WHERE id IN ("+ids.joinToString(","){"?"}+")",ids.map{it.toString()}.toTypedArray()).use { cursor ->
                            while(cursor.moveToNext()) {
                                val key = byAnime[cursor.getLong(0)]?.key ?: continue
                                animes.put(JSONObject().put("id",key).put("favorite",cursor.getInt(1)!=0))
                            }
                        }
                    }
                }
            }
        }
        return JSONObject().put("ok",true).put("native",true).put("rows",episodes).put("animes",animes)
    }

    private fun serve(client: Socket) {
        client.soTimeout = 12000
        val input = BufferedInputStream(client.getInputStream())
        val output = BufferedOutputStream(client.getOutputStream())
        val request = line(input)?.split(' ') ?: return
        if (request.size != 3 || request[0] !in setOf("GET","HEAD","POST")) return
        val method = request[0]
        val path = request[1].split('/')
        var range: String? = null
        var length = 0
        var ended = false
        repeat(64) {
            if (!ended) {
                val header = line(input) ?: return
                if (header.isEmpty()) ended = true else when (header.substringBefore(':').lowercase()) {
                    "range" -> range = header.substringAfter(':').trim()
                    "content-length" -> length = header.substringAfter(':').trim().toIntOrNull() ?: return
                    "transfer-encoding" -> return
                }
            }
        }
        if (!ended || length !in 0..8192) return
        val body = if(method == "POST") ByteArray(length).also { DataInputStream(input).readFully(it) } else ByteArray(0)
        val address = client.inetAddress.hostAddress ?: return
        if (request[1] == "/pair" && method == "POST") {
            val pin = JSONObject(String(body, Charsets.UTF_8)).optString("code")
            val result = pair(address,pin)
            if (result == null) json(output, JSONObject().put("ok",false))
            else {
                val saved=pairing.saved()
                json(output,JSONObject().put("ok",true).put("token",result).put("pairId",saved?.id).put("pairKey",saved?.key))
            }
        } else if(request[1]=="/resumeHello" && method=="POST") {
            val data=JSONObject(String(body,Charsets.UTF_8))
            json(output,pairing.hello(address,data.optString("pairId"),data.optString("clientNonce"),origin()) ?: JSONObject().put("ok",false))
        } else if(request[1]=="/resumeConfirm" && method=="POST") {
            val data=JSONObject(String(body,Charsets.UTF_8))
            val result=synchronized(this) {
                val next=pairing.confirm(address,data.optString("pairId"),data.optString("clientNonce"),data.optString("serverNonce"),origin(),data.optString("proof"))
                if(next==null || closed) JSONObject().put("ok",false) else {
                    connected=address; token=next; approved=null; code=null
                    clients.filter { it!=client }.forEach { runCatching { it.close() } }
                    devices[address]=(pairing.saved()?.name ?: "Roku TV") to System.currentTimeMillis()
                    emit()
                    JSONObject().put("ok",true).put("proof",pairing.confirmation(next))
                }
            }
            json(output,result)
        } else if (path.size >= 3 && authorized(address,path[1])) {
            when {
                path.size==3 && path[2]=="unlink" && method=="POST" -> {
                    synchronized(this) {
                        pairing.revoke(); connected=null; token=""; approved=null; code=null
                        clients.filter { it!=client }.forEach { runCatching { it.close() } }
                        emit()
                    }
                    json(output,JSONObject().put("ok",true))
                }
                path.size == 3 && path[2] == "catalog" && method != "POST" -> {
                    val data = catalog().body
                    response(output,200,"application/json; charset=utf-8",data.size.toLong())
                    if (method != "HEAD") output.write(data)
                }
                path.size == 3 && path[2] == "state" && method == "GET" -> json(output,sharedState())
                path.size == 3 && path[2] == "sync" && method == "POST" -> {
                    val ok = sync(JSONObject(String(body,Charsets.UTF_8)))
                    json(output,JSONObject().put("ok",ok))
                }
                path.size == 4 && method != "POST" -> {
                    val entry = snapshot.entries[path[3]]
                    if (entry == null) response(output,404,"text/plain",0)
                    else if (path[2] == "media") video(output,entry,range,method == "HEAD")
                    else {
                        val file = when(path[2]) { "poster" -> entry.poster; "banner" -> entry.banner; else -> null }
                        if(file == null || !file.isFile) response(output,404,"text/plain",0)
                        else {
                            val mime = when(file.extension.lowercase()) { "png" -> "image/png"; "webp" -> "image/webp"; else -> "image/jpeg" }
                            response(output,200,mime,file.length())
                            if(method != "HEAD") file.inputStream().use { it.copyTo(output,65536) }
                        }
                    }
                }
                else -> response(output,404,"text/plain",0)
            }
        } else response(output,404,"text/plain",0)
        output.flush()
    }

    private fun sync(obj: JSONObject): Boolean = runCatching {
        val type = obj.optString("kind")
        val key = obj.optString("id")
        val snap = snapshot
        runBlocking {
            if (type == "favorite") {
                val animeId = snap.animeIds[key] ?: return@runBlocking false
                val result = if(obj.getBoolean("value")) deps.personalListService.add(animeId) else deps.personalListService.remove(animeId)
                (result is ReiAnixPersonalListService.Result.Success).also { if(it) ReiAnixLibraryShareUpdates.committed(animeId) }
            } else {
                val entry = snap.entries[key] ?: return@runBlocking false
                val time = obj.optDouble("time")
                val now = System.currentTimeMillis()/1000.0
                if (!time.isFinite() || time <= 0 || time > now + 120) return@runBlocking false
                if (type == "watched") {
                    deps.sqliteLibraryRepository.setEpisodeWatchedState(entry.episodeId,obj.getBoolean("value"),time)
                    ReiAnixLibraryShareUpdates.committed(entry.animeId)
                    true
                } else if (type == "progress") {
                    val pos = obj.optDouble("position")
                    val duration = obj.optDouble("duration").takeIf { it.isFinite() && it > 0 }
                    if (!pos.isFinite() || pos < 0) return@runBlocking false
                    deps.sqliteLibraryRepository.updatePlaybackProgress(ReiAnixPlaybackProgressUpdate(entry.episodeId,pos,duration,null,time))
                    ReiAnixLibraryShareUpdates.committed(entry.animeId)
                    true
                } else false
            }
        }.also { if (it) synchronized(snapshotLock) { snapshotAt = 0 } }
    }.getOrDefault(false)

    private fun video(out: OutputStream, entry: Entry, range: String?, head: Boolean) {
        val episode = runBlocking { deps.sqliteLibraryRepository.getEpisode(entry.episodeId) }
        if (episode == null || episode.missing == true || (!episode.availabilityState.isNullOrBlank() && episode.availabilityState != "available") || mediaUri(episode.path) != entry.uri) {
            response(out,404,"text/plain",0); return
        }
        context.contentResolver.openAssetFileDescriptor(entry.uri,"r")?.use { afd ->
            val size = afd.length
            if (size <= 0) { response(out,404,"text/plain",0); return }
            val bounds = ReiAnixTvMediaServer.parseRange(range,size)
            if (bounds == null) { response(out,416,entry.mime,0,"Content-Range: bytes */"+size+"\r\n"); return }
            val (start,end) = bounds
            response(out,if(range == null) 200 else 206,entry.mime,end-start+1,
                "Accept-Ranges: bytes\r\n"+if(range != null) "Content-Range: bytes "+start+"-"+end+"/"+size+"\r\n" else "")
            if(head) return
            afd.createInputStream().use { stream ->
                var skip = start
                while(skip > 0) { val n = stream.skip(skip); if(n > 0) skip -= n else { if(stream.read() < 0) return; skip-- } }
                val buf = ByteArray(65536)
                var left = end-start+1
                while(left > 0 && !closed) {
                    val n = stream.read(buf,0,minOf(left,buf.size.toLong()).toInt())
                    if(n < 0) break
                    out.write(buf,0,n); left -= n
                }
            }
        } ?: response(out,404,"text/plain",0)
    }
    private fun json(out: OutputStream,obj: JSONObject) {
        val bytes = obj.toString().toByteArray(Charsets.UTF_8)
        response(out,200,"application/json",bytes.size.toLong()); out.write(bytes)
    }
    private fun response(out: OutputStream,code: Int,mime: String,size: Long,extra: String = "") {
        val reason = when(code) {200->"OK";206->"Partial Content";416->"Range Not Satisfiable";else->"Not Found"}
        out.write(("HTTP/1.1 "+code+" "+reason+"\r\nContent-Type: "+mime+"\r\nContent-Length: "+size+"\r\n"+extra+"Cache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
    }
    private fun line(input: InputStream): String? {
        val bytes = ByteArrayOutputStream()
        while(bytes.size() < 8192) {
            val b = input.read()
            if(b < 0) return null
            if(b == 10) return bytes.toString("UTF-8").trimEnd('\r')
            bytes.write(b)
        }
        return null
    }
    override fun close() {
        closed = true
        runCatching { udp.close() }; runCatching { server.close() }
        clients.forEach { runCatching { it.close() } }
        publish(ShareState(pairedName=pairing.saved()?.name))
    }
}

/** Canonical per-anime refresh after a successful Roku write. */
internal object ReiAnixLibraryShareUpdates {
    private val mutable = MutableSharedFlow<Long>(extraBufferCapacity = 32)
    val changes = mutable.asSharedFlow()
    suspend fun committed(animeId: Long) { mutable.emit(animeId) }
}
