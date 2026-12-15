package com.ridetrack.app.ui.moments

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridetrack.app.moments.Moment
import com.ridetrack.app.moments.MomentFiles
import com.ridetrack.app.moments.MomentKind
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.format.Format
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * The ride page's moments: every clip and photo of the ride as a grid, with how much space they
 * take and whether each is on Google Drive. Tap one to watch it; long-press (or Select) to pick
 * several and delete them, or back them up now. Nothing is ever deleted on its own.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RideMoments(rideId: String, moments: List<Moment>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    if (moments.isEmpty()) return
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsState(initial = null)
    val connected = settings?.backup?.connected == true
    val onDrive by c.backup.onDrive.collectAsState()
    val status by c.backup.status.collectAsState()
    LaunchedEffect(Unit) { c.backup.loadOnDrive() }

    // Each moment's own files on the phone (name → bytes).
    var local by remember { mutableStateOf<Map<String, Map<String, Long>>>(emptyMap()) }
    LaunchedEffect(moments) {
        local = withContext(Dispatchers.IO) {
            moments.associate { m ->
                val dir = m.file.parentFile
                m.id to MomentFiles.all(m.file.name, m.thumb?.name).mapNotNull { n -> File(dir, n).takeIf { it.isFile }?.let { n to it.length() } }.toMap()
            }
        }
    }
    val drive = c.backup.driveFiles(onDrive, rideId)
    fun bytes(m: Moment) = local[m.id]?.values?.sum() ?: 0L
    fun up(m: Moment) = if (!connected) MomentFiles.OnDrive.NONE else MomentFiles.onDrive(local[m.id].orEmpty(), drive)

    var picking by remember(rideId) { mutableStateOf(false) }
    var picked by remember(rideId) { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf(false) }
    // A moment deleted elsewhere leaves the selection.
    val ids = moments.map { it.id }.toSet()
    if (!picked.all { it in ids }) picked = picked.intersect(ids)

    val total = moments.sumOf(::bytes)
    val upCount = moments.count { up(it) == MomentFiles.OnDrive.ALL }

    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.Surface).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!picking) {
                Text("Moments", style = RtType.bodyStrong, color = RtColors.TextPrimary)
                Text("  ·  ${moments.size} · ${size(total)}", style = RtType.body, color = RtColors.TextTertiary, modifier = Modifier.weight(1f))
                Action("Select") { picking = true }
            } else {
                Text(
                    if (picked.isEmpty()) "Tap to pick" else "${picked.size} picked · ${size(moments.filter { it.id in picked }.sumOf(::bytes))}",
                    style = RtType.bodyStrong, color = RtColors.TextPrimary, modifier = Modifier.weight(1f),
                )
                Action(if (picked.size == moments.size) "None" else "All") { picked = if (picked.size == moments.size) emptySet() else ids }
                Action("Done") { picking = false; picked = emptySet() }
            }
        }
        // Where they're kept.
        Row(Modifier.padding(top = 2.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val line = when {
                !connected -> "On this phone only · turn on backup in Profile › Backup"
                status.working != null -> status.working!!
                upCount == moments.size -> "All on Google Drive"
                else -> "$upCount of ${moments.size} on Google Drive"
            }
            Text(line, style = RtType.caption, color = RtColors.TextSecondary, modifier = Modifier.weight(1f))
            if (connected && status.working == null && upCount < moments.size) Action("Back up now") { c.appScope.launch { c.backup.backUp() } }
        }
        // The grid, three across, in ride order.
        moments.chunked(COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { m ->
                    val on = m.id in picked
                    Tile(
                        m, up(m), connected, picking, on,
                        onClick = { if (picking) picked = if (on) picked - m.id else picked + m.id else onOpen(m.id) },
                        onLongClick = { picking = true; picked = picked + m.id },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (picking && picked.isNotEmpty()) {
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (connected) {
                    Button("Back up", Modifier.weight(1f), RtColors.TextPrimary) { c.appScope.launch { c.backup.backUp() } }
                }
                Button("Delete ${picked.size}", Modifier.weight(1f), RtColors.Error) { confirm = true }
            }
        }
    }

    if (confirm) {
        val n = picked.size
        val notUp = moments.count { it.id in picked && up(it) != MomentFiles.OnDrive.ALL }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(if (n == 1) "Delete this moment?" else "Delete $n moments?") },
            text = {
                Text(
                    "They move to Recently deleted, where you can restore them for 30 days." +
                        if (connected && notUp > 0) " $notUp aren't on Google Drive yet." else if (!connected) " They aren't backed up." else "",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val gone = picked
                    confirm = false
                    picked = emptySet()
                    picking = false
                    scope.launch { gone.forEach { c.trash.deleteMoment(it) } }
                }) { Text("Delete", color = RtColors.Error) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(
    m: Moment,
    up: MomentFiles.OnDrive,
    connected: Boolean,
    picking: Boolean,
    on: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    val drive = when {
        !connected -> "phone only"
        up == MomentFiles.OnDrive.ALL -> "on Google Drive"
        else -> "not backed up yet"
    }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(RtColors.Background)
            .border(if (on) 2.dp else 0.dp, if (on) RtColors.Primary else Color.Transparent, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, role = Role.Button, onLongClickLabel = "Pick")
            .semantics { contentDescription = "${momentTitle(m)}, ${Format.timeOfDay(m.timeMillis)}, $drive" + if (picking) (if (on) ", picked" else ", not picked") else "" },
    ) {
        Thumb(m.thumb, Modifier.fillMaxSize())
        if (picking && !on) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
        // What happened, and the time.
        Row(
            Modifier.align(Alignment.TopStart).padding(5.dp).background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).background(momentColor(m), CircleShape))
            Spacer(Modifier.width(3.dp))
            Text(Format.timeOfDay(m.timeMillis), color = Color.White, fontSize = 10.sp, style = RtType.caption)
        }
        if (picking) {
            Icon(
                if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, contentDescription = null,
                tint = if (on) RtColors.Primary else Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp),
            )
        } else if (m.starred) {
            Icon(Icons.Rounded.Star, contentDescription = null, tint = RtColors.Warning, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(14.dp))
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (m.kind == MomentKind.CLIP) {
                Row(
                    Modifier.background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                    Text(Format.clock(m.durationMillis ?: 0) + if (m.hasPair) " · 2 cams" else "", color = Color.White, fontSize = 10.sp, style = RtType.caption)
                }
            }
            Spacer(Modifier.weight(1f))
            if (connected) {
                Icon(
                    if (up == MomentFiles.OnDrive.ALL) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue, contentDescription = null,
                    tint = if (up == MomentFiles.OnDrive.ALL) Color.White else Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape).padding(3.dp).size(12.dp),
                )
            }
        }
    }
}

@Composable
private fun Action(text: String, onClick: () -> Unit) = Text(
    text, style = RtType.caption, color = RtColors.Primary,
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
)

@Composable
private fun Button(text: String, modifier: Modifier, color: Color, onClick: () -> Unit) = Box(
    modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).border(1.dp, RtColors.Outline, RoundedCornerShape(22.dp))
        .clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Text(text, style = RtType.button, color = color) }

private const val COLUMNS = 3

/** Bytes for people: "0 MB", "640 MB", "1.4 GB". */
internal fun size(b: Long): String = when {
    b < 1_000_000_000 -> "${b / 1_000_000} MB"
    else -> String.format(Locale.US, "%.1f GB", b / 1e9)
}
