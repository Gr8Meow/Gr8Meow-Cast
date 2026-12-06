package com.gr8meow.meowcast

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Size as ASize
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ============================================================ small building blocks

@Composable
fun MText(
    s: String,
    modifier: Modifier = Modifier,
    color: Color = LocalMeow.current.text,
    size: Int = 14,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
    align: TextAlign? = null,
    spacing: Float = 0f
) {
    Text(
        text = s,
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        fontWeight = weight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        letterSpacing = spacing.sp
    )
}

@Composable
fun MCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    border: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val t = LocalMeow.current
    val shape = RoundedCornerShape(14.dp)
    var m = modifier.clip(shape).background(t.card)
    if (border != null) m = m.border(1.5.dp, border, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m, content = content)
}

@Composable
fun MButton(
    text: String,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    icon: Ic? = null,
    onClick: () -> Unit
) {
    val t = LocalMeow.current
    val bg = if (filled) t.accent else t.card
    val fg = if (filled) t.onAccent else t.text
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            MIcon(icon, fg, 18.dp)
            Spacer(Modifier.width(8.dp))
        }
        MText(text, color = fg, weight = FontWeight.Bold)
    }
}

@Composable
fun IconBtn(
    ic: Ic,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    box: Dp = 48.dp,
    icon: Dp = 26.dp,
    tint: Color = LocalMeow.current.text,
    bg: Color = Color.Transparent
) {
    Box(
        modifier
            .size(box)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        MIcon(ic, tint, icon)
    }
}

fun fmtTime(sec: Int): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
}

fun fmtSize(b: Long): String = when {
    b <= 0 -> ""
    b < 1024L * 1024 -> "${b / 1024} KB"
    b < 1024L * 1024 * 1024 -> String.format("%.1f MB", b / 1048576.0)
    else -> String.format("%.2f GB", b / 1073741824.0)
}

@Composable
fun Thumb(e: MediaEntry, modifier: Modifier = Modifier, iconSize: Dp = 28.dp) {
    val t = LocalMeow.current
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, e.id) {
        value = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    ctx.contentResolver.loadThumbnail(e.uri, ASize(480, 480), null).asImageBitmap()
                } else null
            } catch (ex: Exception) {
                null
            }
        }
    }
    Box(modifier.background(t.side), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            MIcon(kindIcon(e.kind), t.accent, iconSize)
        }
    }
}

// ============================================================ app shell

@Composable
fun MeowCastApp(vm: CastViewModel) {
    val t = MeowThemes[vm.themeIndex]
    MeowTheme(t) {
        var tab by rememberSaveable { mutableStateOf(0) }

        LaunchedEffect(vm.goDevices) {
            if (vm.goDevices) {
                tab = 2
                vm.goDevices = false
            }
        }
        LaunchedEffect(vm.status) {
            if (vm.status != null) {
                delay(4500)
                vm.clearStatus()
            }
        }

        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) {
                vm.addUris(uris)
                tab = 0
            }
        }
        val openPicker: () -> Unit = { pick.launch(arrayOf("video/*", "audio/*", "image/*")) }

        Column(Modifier.fillMaxSize().background(t.bg)) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> CastScreen(vm, openPicker) { tab = 2 }
                    1 -> QueueScreen(vm, openPicker) { tab = 0 }
                    2 -> DevicesScreen(vm)
                    else -> SettingsScreen(vm)
                }
            }
            val msg = vm.status
            if (msg != null) {
                MCard(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    border = t.accent2
                ) {
                    MText(msg, Modifier.padding(14.dp), maxLines = 3, size = 13)
                }
            }
            NavBar(tab) { tab = it }
        }
    }
}

@Composable
fun NavBar(tab: Int, onTab: (Int) -> Unit) {
    val t = LocalMeow.current
    val items = listOf(Ic.Cast to "Cast", Ic.List to "Queue", Ic.Tv to "Devices", Ic.Tune to "Settings")
    Row(Modifier.fillMaxWidth().background(t.side).padding(vertical = 6.dp)) {
        items.forEachIndexed { i, (ic, label) ->
            val on = i == tab
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onTab(i) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MIcon(ic, if (on) t.accent else t.muted, 24.dp)
                Spacer(Modifier.height(3.dp))
                MText(
                    label,
                    color = if (on) t.accent else t.muted,
                    size = 11,
                    weight = if (on) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun Header(subtitle: String, trailing: @Composable () -> Unit = {}) {
    val t = LocalMeow.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            MText("MEOW CAST", color = t.accent, size = 24, weight = FontWeight.Black, spacing = 1f)
            MText(subtitle, color = t.muted, size = 12)
        }
        trailing()
    }
}

// ============================================================ Cast (now playing)

@Composable
fun CastScreen(vm: CastViewModel, onAdd: () -> Unit, onDevices: () -> Unit) {
    val t = LocalMeow.current
    val e = vm.queue.getOrNull(vm.index)
    val target = vm.targetName

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Header("by Gr8Meow") {
            MButton(
                text = target ?: "Pick TV",
                filled = false,
                icon = Ic.Tv,
                modifier = Modifier.width(150.dp),
                onClick = onDevices
            )
        }
        Spacer(Modifier.height(18.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.6f)
                .clip(RoundedCornerShape(18.dp))
                .background(t.card),
            contentAlignment = Alignment.Center
        ) {
            if (e != null) {
                Thumb(e, Modifier.fillMaxSize(), 64.dp)
            } else {
                MIcon(Ic.Cast, t.accent, 72.dp)
            }
        }
        Spacer(Modifier.height(16.dp))

        MText(
            e?.name ?: "Nothing to cast yet",
            size = 20, weight = FontWeight.Bold, maxLines = 2
        )
        Spacer(Modifier.height(2.dp))
        val sub = when {
            e == null -> "Add videos, music or photos"
            target == null -> "Pick a TV to start casting"
            vm.playing -> "Casting to $target"
            else -> "Ready on $target"
        }
        MText(sub, color = t.muted, size = 13)
        Spacer(Modifier.height(12.dp))

        var dragging by remember { mutableStateOf(false) }
        var drag by remember { mutableFloatStateOf(0f) }
        val dur = vm.duration.coerceAtLeast(1)
        val canSeek = vm.duration > 0 && e?.kind != Kind.IMAGE
        val shown = if (dragging) drag else vm.position.toFloat().coerceIn(0f, dur.toFloat())
        Slider(
            value = shown,
            onValueChange = { dragging = true; drag = it },
            onValueChangeFinished = { dragging = false; vm.seek(drag.toInt()) },
            valueRange = 0f..dur.toFloat(),
            enabled = canSeek,
            colors = SliderDefaults.colors(
                thumbColor = t.accent,
                activeTrackColor = t.accent,
                inactiveTrackColor = t.card,
                disabledThumbColor = t.muted,
                disabledActiveTrackColor = t.muted,
                disabledInactiveTrackColor = t.card
            )
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            MText(fmtTime(shown.toInt()), color = t.muted, size = 12)
            Spacer(Modifier.weight(1f))
            MText(if (vm.duration > 0) fmtTime(vm.duration) else "--:--", color = t.muted, size = 12)
        }
        Spacer(Modifier.height(10.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn(Ic.Prev, { vm.prev() })
            IconBtn(
                if (vm.playing) Ic.Pause else Ic.Play,
                { vm.togglePlay() },
                box = 72.dp, icon = 34.dp, tint = t.onAccent, bg = t.accent
            )
            IconBtn(Ic.Next, { vm.next() })
            IconBtn(Ic.Stop, { vm.stop() })
        }
        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            MIcon(Ic.Volume, t.muted, 22.dp)
            Slider(
                value = vm.volume,
                onValueChange = { vm.setVolumeLocal(it) },
                onValueChangeFinished = { vm.applyVolume() },
                valueRange = 0f..100f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                colors = SliderDefaults.colors(
                    thumbColor = t.accent2,
                    activeTrackColor = t.accent2,
                    inactiveTrackColor = t.card
                )
            )
            MText(vm.volume.toInt().toString(), color = t.muted, size = 12, modifier = Modifier.width(28.dp))
        }
        Spacer(Modifier.height(16.dp))

        MButton("Add media", Modifier.fillMaxWidth(), icon = Ic.Plus, onClick = onAdd)
    }
}

// ============================================================ Queue

@Composable
fun QueueScreen(vm: CastViewModel, onAdd: () -> Unit, onPlayed: () -> Unit) {
    val t = LocalMeow.current
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Header("Queue (${vm.queue.size})") {
            MButton("Add", icon = Ic.Plus, onClick = onAdd)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val rep = when (vm.repeat) {
                1 -> "Repeat: all"
                2 -> "Repeat: one"
                else -> "Repeat: off"
            }
            MButton(rep, filled = vm.repeat != 0, onClick = { vm.cycleRepeat() })
            MButton("Clear", filled = false, icon = Ic.Trash, onClick = { vm.clearQueue() })
        }
        Spacer(Modifier.height(12.dp))

        if (vm.queue.isEmpty()) {
            MCard(Modifier.fillMaxWidth()) {
                MText(
                    "Your queue is empty. Tap Add to pick videos, songs or photos from your phone.",
                    Modifier.padding(16.dp), color = t.muted, maxLines = 4
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(vm.queue, key = { _, e -> e.id }) { i, e ->
                    val current = i == vm.index
                    MCard(
                        Modifier.fillMaxWidth(),
                        onClick = { vm.play(i); onPlayed() },
                        border = if (current) t.accent else null
                    ) {
                        Row(
                            Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Thumb(e, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)), 24.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                MText(
                                    e.name, weight = FontWeight.Bold,
                                    color = if (current) t.accent else t.text
                                )
                                MText(
                                    listOf(e.kind.name.lowercase().replaceFirstChar { it.uppercase() }, fmtSize(e.size))
                                        .filter { it.isNotEmpty() }.joinToString(" • "),
                                    color = t.muted, size = 12
                                )
                            }
                            IconBtn(Ic.Trash, { vm.remove(i) }, box = 40.dp, icon = 20.dp, tint = t.muted)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================ Devices

@Composable
fun DevicesScreen(vm: CastViewModel) {
    val t = LocalMeow.current
    val ctx = LocalContext.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Header(if (vm.scanning) "Looking for TVs…" else "TVs on your Wi-Fi") {
            IconBtn(Ic.Refresh, { vm.scan() }, tint = t.accent)
        }
        Spacer(Modifier.height(14.dp))

        if (vm.gAvailable) {
            MText("Google Cast (Android TV / Chromecast)", weight = FontWeight.Bold, size = 16)
            Spacer(Modifier.height(2.dp))
            MText("Best choice for Android TVs", color = t.muted, size = 12)
            Spacer(Modifier.height(8.dp))
            if (vm.gDevices.isEmpty()) {
                MCard(Modifier.fillMaxWidth()) {
                    MText(
                        "No Cast TVs found yet. Check that the phone and TV are on the same Wi-Fi, allow the permission if asked, then tap refresh.",
                        Modifier.padding(16.dp), color = t.muted, maxLines = 5
                    )
                }
            }
            for (d in vm.gDevices) {
                val on = vm.mode == 1 && vm.gName == d.name
                MCard(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    onClick = { vm.selectGoogle(d) },
                    border = if (on) t.accent else null
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        MIcon(Ic.Cast, if (on) t.accent else t.muted, 28.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            MText(d.name, weight = FontWeight.Bold, size = 16)
                            MText("Google Cast", color = t.muted, size = 12)
                        }
                        if (on) MText(
                            if (vm.gReady) "Connected" else "Connecting…",
                            color = t.accent, size = 12, weight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        MText("DLNA TVs (Samsung, LG, Sony…)", weight = FontWeight.Bold, size = 16)
        Spacer(Modifier.height(8.dp))
        if (vm.devices.isEmpty()) {
            MCard(Modifier.fillMaxWidth()) {
                MText(
                    if (vm.scanning) "Searching…" else "No DLNA TVs found.",
                    Modifier.padding(16.dp), color = t.muted, maxLines = 3
                )
            }
        }
        for (d in vm.devices) {
            val on = vm.mode == 0 && vm.selected?.usn == d.usn
            MCard(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                onClick = { vm.select(d) },
                border = if (on) t.accent else null
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    MIcon(Ic.Tv, if (on) t.accent else t.muted, 28.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        MText(d.name, weight = FontWeight.Bold, size = 16)
                        MText(d.host, color = t.muted, size = 12)
                    }
                    if (on) MText("Connected", color = t.accent, size = 12, weight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        MText("Mirror whole screen", weight = FontWeight.Bold, size = 16)
        Spacer(Modifier.height(4.dp))
        MText(
            "Games, apps and websites can't be sent as a file. Use your phone's built-in screen cast for those.",
            color = t.muted, size = 12, maxLines = 3
        )
        Spacer(Modifier.height(10.dp))
        MButton("Open phone screen cast", Modifier.fillMaxWidth(), filled = false, icon = Ic.Cast) {
            try {
                ctx.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
            } catch (e: Exception) {
                try {
                    ctx.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                } catch (_: Exception) {
                }
            }
        }
    }
}

// ============================================================ Settings

@Composable
fun SettingsScreen(vm: CastViewModel) {
    val t = LocalMeow.current
    val ctx = LocalContext.current
    val ver = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Header("Settings")
        Spacer(Modifier.height(18.dp))
        MText("Theme", weight = FontWeight.Bold, size = 16)
        Spacer(Modifier.height(10.dp))

        MeowThemes.chunked(3).forEachIndexed { row, group ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEachIndexed { col, th ->
                    val i = row * 3 + col
                    val on = i == vm.themeIndex
                    MCard(
                        Modifier.weight(1f),
                        onClick = { vm.setTheme(i) },
                        border = if (on) t.accent else null
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(16.dp).clip(CircleShape).background(th.accent))
                            Spacer(Modifier.width(8.dp))
                            MText(th.name, size = 13, weight = if (on) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        MCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                MText("How it works", weight = FontWeight.Bold, size = 15)
                Spacer(Modifier.height(6.dp))
                MText(
                    "Your phone shares the chosen files over Wi-Fi and your TV plays them (DLNA / UPnP). " +
                        "Keep the phone and the TV on the same Wi-Fi. Works with most smart TVs " +
                        "(Samsung, LG, Sony, Philips, Android TV…). If your TV isn't found, turn on " +
                        "\"Media sharing\" / \"DLNA\" in the TV settings.",
                    color = t.muted, size = 13, maxLines = 10
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        MText("Meow Cast $ver  •  Gr8Meow", color = t.muted, size = 12)
    }
}
