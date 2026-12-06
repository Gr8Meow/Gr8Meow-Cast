package com.gr8meow.meowcast

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class GDevice(val id: String, val name: String, val route: MediaRouter.RouteInfo)

class CastViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx: Context get() = getApplication<Application>()
    private val prefs = ctx.getSharedPreferences("meowcast", Context.MODE_PRIVATE)

    // ---- UI state ----
    var themeIndex by mutableIntStateOf(prefs.getInt("theme", 0).coerceIn(0, MeowThemes.size - 1))
        private set
    val devices = mutableStateListOf<CastDevice>()
    var scanning by mutableStateOf(false)
        private set
    var selected by mutableStateOf<CastDevice?>(null)
        private set
    val queue = mutableStateListOf<MediaEntry>()
    var index by mutableIntStateOf(-1)
        private set
    var playing by mutableStateOf(false)
        private set
    var position by mutableIntStateOf(0)
        private set
    var duration by mutableIntStateOf(0)
        private set
    var volume by mutableFloatStateOf(30f)
        private set
    var repeat by mutableIntStateOf(0) // 0 off, 1 all, 2 one
        private set
    var mode by mutableIntStateOf(0) // 0 = DLNA, 1 = Google Cast
        private set
    val gDevices = mutableStateListOf<GDevice>()
    var gName by mutableStateOf<String?>(null)
        private set
    var gReady by mutableStateOf(false)
        private set
    var gAvailable by mutableStateOf(true)
        private set
    val targetName: String?
        get() = if (mode == 1) gName else selected?.name
    var status by mutableStateOf<String?>(null)
    var goDevices by mutableStateOf(false)

    // ---- internals ----
    private val registry = ConcurrentHashMap<Int, MediaEntry>()
    private var server: MediaServer? = null
    private var controller: DlnaController? = null
    private var pollJob: Job? = null
    private var nextId = 1
    private var started = false
    private var userStopped = false
    private var lastState = ""

    private var castCtx: CastContext? = null
    private var router: MediaRouter? = null

    private val routerCb = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) { refreshRoutes() }
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) { refreshRoutes() }
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) { refreshRoutes() }
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(s: CastSession) {}
        override fun onSessionStarted(s: CastSession, id: String) {
            gReady = true
            try { volume = (s.volume * 100).toFloat() } catch (_: Exception) {}
            status = "Connected to ${gName ?: "TV"}"
        }
        override fun onSessionStartFailed(s: CastSession, error: Int) {
            gReady = false
            status = "Couldn't connect to the TV (code $error)"
        }
        override fun onSessionEnding(s: CastSession) {}
        override fun onSessionEnded(s: CastSession, error: Int) {
            gReady = false
            if (mode == 1) {
                pollJob?.cancel()
                playing = false
                started = false
            }
        }
        override fun onSessionResuming(s: CastSession, id: String) {}
        override fun onSessionResumed(s: CastSession, wasSuspended: Boolean) { gReady = true }
        override fun onSessionResumeFailed(s: CastSession, error: Int) { gReady = false }
        override fun onSessionSuspended(s: CastSession, reason: Int) {}
    }

    init {
        initGoogleCast()
        scan()
    }

    private fun initGoogleCast() {
        try {
            val cc = CastContext.getSharedInstance(ctx)
            val sel = cc.mergedSelector ?: throw IllegalStateException("no selector")
            castCtx = cc
            val mr = MediaRouter.getInstance(ctx)
            router = mr
            mr.addCallback(sel, routerCb, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
            cc.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
            refreshRoutes()
        } catch (e: Exception) {
            gAvailable = false
        }
    }

    private fun refreshRoutes() {
        val mr = router ?: return
        val sel = castCtx?.mergedSelector ?: return
        val list = mr.routes.filter { !it.isDefault && it.matchesSelector(sel) }
        gDevices.clear()
        gDevices.addAll(list.map { GDevice(it.id, it.name, it) })
    }

    private fun gClient(): RemoteMediaClient? =
        castCtx?.sessionManager?.currentCastSession?.remoteMediaClient

    fun selectGoogle(d: GDevice) {
        val old = controller
        if (mode == 0 && old != null && started) {
            viewModelScope.launch(Dispatchers.IO) { try { old.stop() } catch (_: Exception) {} }
        }
        pollJob?.cancel()
        playing = false
        started = false
        mode = 1
        gName = d.name
        val same = router?.selectedRoute?.id == d.route.id &&
            castCtx?.sessionManager?.currentCastSession?.isConnected == true
        gReady = same
        if (!same) {
            status = "Connecting to ${d.name}…"
            router?.selectRoute(d.route)
        }
    }

    // ---- theme ----
    fun setTheme(i: Int) {
        themeIndex = i.coerceIn(0, MeowThemes.size - 1)
        prefs.edit().putInt("theme", themeIndex).apply()
    }

    // ---- devices ----
    fun scan() {
        refreshRoutes()
        if (scanning) return
        scanning = true
        viewModelScope.launch {
            val found = try {
                Ssdp.discover(ctx)
            } catch (e: Exception) {
                emptyList()
            }
            devices.clear()
            devices.addAll(found)
            val last = prefs.getString("lastDevice", null)
            if (selected == null && mode == 0 && last != null) {
                found.firstOrNull { it.usn == last }?.let { select(it) }
            }
            scanning = false
            if (found.isEmpty()) status = "No TVs found. Is the TV on, and on the same Wi-Fi?"
        }
    }

    fun select(d: CastDevice) {
        val old = controller
        if (mode == 0 && old != null && started) {
            viewModelScope.launch(Dispatchers.IO) { try { old.stop() } catch (_: Exception) {} }
        }
        pollJob?.cancel()
        playing = false
        started = false
        if (mode == 1) {
            try { castCtx?.sessionManager?.endCurrentSession(true) } catch (_: Exception) {}
            gReady = false
            gName = null
        }
        mode = 0
        selected = d
        controller = DlnaController(d)
        prefs.edit().putString("lastDevice", d.usn).apply()
        val c = controller
        viewModelScope.launch(Dispatchers.IO) {
            try {
                c?.getVolume()?.let { volume = it.toFloat() }
            } catch (_: Exception) {
            }
        }
    }

    // ---- queue ----
    fun addUris(uris: List<Uri>) {
        val wasEmpty = queue.isEmpty()
        for (u in uris) {
            try {
                ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            val e = describe(u)
            registry[e.id] = e
            queue.add(e)
        }
        if (wasEmpty && queue.isNotEmpty()) index = 0
        if (targetName == null && queue.isNotEmpty()) {
            status = "Now pick your TV in the Devices tab"
        }
    }

    private fun describe(uri: Uri): MediaEntry {
        var name = "Media"
        var size = -1L
        try {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni) ?: name
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        } catch (_: Exception) {
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        var mime = ctx.contentResolver.getType(uri)
        if (mime == null || mime == "application/octet-stream") {
            mime = when (ext) {
                "mkv" -> "video/x-matroska"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/mp4"
            }
        }
        val finalMime: String = mime ?: "video/mp4"
        val kind = when {
            finalMime.startsWith("audio") -> Kind.AUDIO
            finalMime.startsWith("image") -> Kind.IMAGE
            else -> Kind.VIDEO
        }
        return MediaEntry(nextId++, uri, name, finalMime, size, kind)
    }

    fun remove(i: Int) {
        if (i !in queue.indices) return
        val removingCurrent = i == index
        if (removingCurrent) stop()
        val e = queue.removeAt(i)
        registry.remove(e.id)
        if (removingCurrent) index = if (queue.isEmpty()) -1 else i.coerceAtMost(queue.size - 1)
        else if (i < index) index--
    }

    fun clearQueue() {
        stop()
        queue.clear()
        registry.clear()
        index = -1
    }

    fun cycleRepeat() {
        repeat = (repeat + 1) % 3
    }

    // ---- server ----
    private fun ensureServer(): MediaServer? {
        server?.let { if (it.isAlive) return it }
        for (port in 8765..8780) {
            try {
                val s = MediaServer(ctx.contentResolver, port, registry)
                s.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
                server = s
                return s
            } catch (_: IOException) {
            }
        }
        return null
    }

    private fun safeName(n: String) = n.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun startSvc() {
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, CastService::class.java))
        } catch (_: Exception) {
        }
    }

    private fun stopSvc() {
        try {
            ctx.stopService(Intent(ctx, CastService::class.java))
        } catch (_: Exception) {
        }
    }

    // ---- playback ----
    fun play(i: Int) {
        if (i !in queue.indices) return
        if ((mode == 0 && selected == null) || (mode == 1 && gName == null)) {
            status = "Pick your TV first"
            goDevices = true
            return
        }
        if (mode == 1 && !gReady) {
            status = "Still connecting to the TV, try again in a moment"
            return
        }
        val srv = ensureServer()
        if (srv == null) {
            status = "Couldn't start the media server"
            return
        }
        val ip = Net.localIp()
        if (ip == null) {
            status = "Connect to Wi-Fi first"
            return
        }
        val e = queue[i]
        index = i
        started = true
        userStopped = false
        lastState = ""
        position = 0
        duration = 0
        playing = true
        startSvc()
        if (mode == 1) {
            val client = gClient()
            if (client == null) {
                playing = false
                status = "Not connected to the TV"
                return
            }
            try {
                val url = "http://$ip:${srv.listeningPort}/m/${e.id}/${safeName(e.name)}"
                val md = MediaMetadata(
                    when (e.kind) {
                        Kind.VIDEO -> MediaMetadata.MEDIA_TYPE_MOVIE
                        Kind.AUDIO -> MediaMetadata.MEDIA_TYPE_MUSIC_TRACK
                        Kind.IMAGE -> MediaMetadata.MEDIA_TYPE_PHOTO
                    }
                )
                md.putString(MediaMetadata.KEY_TITLE, e.name)
                val info = MediaInfo.Builder(url)
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                    .setContentType(e.mime)
                    .setMetadata(md)
                    .build()
                client.load(
                    MediaLoadRequestData.Builder().setMediaInfo(info).setAutoplay(true).build()
                )
                startGPoll(e.kind)
            } catch (ex: Exception) {
                playing = false
                status = "TV error: ${ex.message ?: "couldn't start"}"
            }
            return
        }
        val dev = selected ?: return
        val c = controller ?: DlnaController(dev).also { controller = it }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = "http://$ip:${srv.listeningPort}/m/${e.id}/${safeName(e.name)}"
                try { c.stop() } catch (_: Exception) {}
                delay(250)
                c.setUri(url, e.name, e.mime, e.kind)
                delay(250)
                c.play()
                startPolling(e.kind)
            } catch (ex: Exception) {
                playing = false
                status = "TV error: ${ex.message ?: "couldn't start"}"
            }
        }
    }

    private fun startPolling(kind: Kind) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch(Dispatchers.IO) {
            var fails = 0
            var waited = 0
            while (isActive) {
                delay(1000)
                val c = controller ?: break
                try {
                    val st = c.state()
                    val pos = c.position()
                    fails = 0
                    position = pos.first
                    if (pos.second > 0) duration = pos.second

                    val isPlaying = st == "PLAYING" || st == "TRANSITIONING"
                    val stopped = st == "STOPPED" || st == "NO_MEDIA_PRESENT"

                    if (lastState == "" && stopped) {
                        // TV still loading the file
                        waited++
                        if (waited > 20) {
                            playing = false
                            status = "The TV didn't start playing this file"
                            break
                        }
                        continue
                    }
                    if (st == "PLAYING") lastState = "PLAYING"
                    playing = isPlaying

                    if (kind != Kind.IMAGE && lastState == "PLAYING" && stopped && !userStopped) {
                        launchEnded()
                        break
                    }
                } catch (e: Exception) {
                    fails++
                    if (fails >= 5) {
                        playing = false
                        status = "Lost connection to the TV"
                        break
                    }
                }
            }
        }
    }

    private fun startGPoll(kind: Kind) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch(Dispatchers.Main) {
            var waited = 0
            while (isActive) {
                delay(1000)
                val client = gClient() ?: break
                val ms = client.mediaStatus
                position = (client.approximateStreamPosition / 1000).toInt()
                val d = client.streamDuration
                if (d > 0) duration = (d / 1000).toInt()
                val st = ms?.playerState ?: MediaStatus.PLAYER_STATE_UNKNOWN
                playing = st == MediaStatus.PLAYER_STATE_PLAYING ||
                    st == MediaStatus.PLAYER_STATE_BUFFERING ||
                    st == MediaStatus.PLAYER_STATE_LOADING
                if (st == MediaStatus.PLAYER_STATE_IDLE) {
                    val reason = ms?.idleReason ?: MediaStatus.IDLE_REASON_NONE
                    if (reason == MediaStatus.IDLE_REASON_ERROR) {
                        playing = false
                        status = "The TV can't play this file"
                        break
                    }
                    if (reason == MediaStatus.IDLE_REASON_FINISHED && kind != Kind.IMAGE && !userStopped) {
                        launchEnded()
                        break
                    }
                    waited++
                    if (waited > 20) {
                        playing = false
                        break
                    }
                } else {
                    waited = 0
                }
            }
        }
    }

    private fun launchEnded() {
        viewModelScope.launch(Dispatchers.Main) {
            when {
                repeat == 2 -> play(index)
                index + 1 < queue.size -> play(index + 1)
                repeat == 1 && queue.isNotEmpty() -> play(0)
                else -> {
                    playing = false
                    position = 0
                    started = false
                    stopSvc()
                }
            }
        }
    }

    fun togglePlay() {
        if (queue.isEmpty()) return
        if (!started || (mode == 0 && controller == null)) {
            play(index.coerceAtLeast(0))
            return
        }
        if (mode == 1) {
            val client = gClient()
            if (client == null) {
                play(index.coerceAtLeast(0))
                return
            }
            if (playing) {
                client.pause()
                playing = false
            } else {
                client.play()
                playing = true
            }
            return
        }
        val c = controller ?: return
        val wasPlaying = playing
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (wasPlaying) {
                    c.pause()
                    playing = false
                } else {
                    val st = c.state()
                    if (st == "STOPPED" || st == "NO_MEDIA_PRESENT") {
                        launchReplay()
                    } else {
                        c.play()
                        playing = true
                    }
                }
            } catch (e: Exception) {
                status = "TV error: ${e.message ?: "no answer"}"
            }
        }
    }

    private fun launchReplay() {
        viewModelScope.launch(Dispatchers.Main) { play(index.coerceAtLeast(0)) }
    }

    fun stop() {
        userStopped = true
        started = false
        pollJob?.cancel()
        playing = false
        position = 0
        if (mode == 1) {
            try { gClient()?.stop() } catch (_: Exception) {}
        } else {
            val c = controller
            if (c != null) {
                viewModelScope.launch(Dispatchers.IO) { try { c.stop() } catch (_: Exception) {} }
            }
        }
        stopSvc()
    }

    fun next() {
        when {
            index + 1 < queue.size -> play(index + 1)
            repeat == 1 && queue.isNotEmpty() -> play(0)
        }
    }

    fun prev() {
        when {
            position > 5 -> seek(0)
            index > 0 -> play(index - 1)
            else -> seek(0)
        }
    }

    fun seek(sec: Int) {
        if (mode == 1) {
            val client = gClient() ?: return
            position = sec
            try {
                client.seek(MediaSeekOptions.Builder().setPosition(sec * 1000L).build())
            } catch (_: Exception) {
            }
            return
        }
        val c = controller ?: return
        position = sec
        viewModelScope.launch(Dispatchers.IO) {
            try { c.seek(sec) } catch (e: Exception) { status = "This TV can't seek here" }
        }
    }

    fun setVolumeLocal(v: Float) {
        volume = v
    }

    fun applyVolume() {
        if (mode == 1) {
            try { castCtx?.sessionManager?.currentCastSession?.setVolume(volume / 100.0) } catch (_: Exception) {}
            return
        }
        val c = controller ?: return
        val v = volume.toInt()
        viewModelScope.launch(Dispatchers.IO) {
            try { c.setVolume(v) } catch (_: Exception) {}
        }
    }

    fun clearStatus() {
        status = null
    }

    override fun onCleared() {
        pollJob?.cancel()
        try { router?.removeCallback(routerCb) } catch (_: Exception) {}
        try {
            castCtx?.sessionManager?.removeSessionManagerListener(sessionListener, CastSession::class.java)
            castCtx?.sessionManager?.endCurrentSession(true)
        } catch (_: Exception) {
        }
        try { server?.stop() } catch (_: Exception) {}
        val c = controller
        if (c != null && started && mode == 0) {
            Thread { try { c.stop() } catch (_: Exception) {} }.start()
        }
        stopSvc()
        super.onCleared()
    }
}
