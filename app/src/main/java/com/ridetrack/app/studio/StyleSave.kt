package com.ridetrack.app.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridetrack.app.ui.appContainer
import com.ridetrack.app.ui.theme.RtColors
import com.ridetrack.app.ui.theme.RtType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Asks before a style changes for good ([after] over the style with its id): for new Reels only, or
 * also the Reels already made in it (made again; posted ones keep their look). Then a few seconds
 * of Undo. [title] says what's happening ("Update Bold", "Restore Bold's original").
 */
@Composable
internal fun UpdateStyleDialog(after: StudioStyle, title: String, onClose: () -> Unit) {
    val c = appContainer()
    val reels by c.reels.reels.collectAsStateWithLifecycle()
    val now = c.styles.get(after.id) ?: after
    val made = remember(reels, now) { StyleWork.changeable(now, reels) }
    var done by remember { mutableStateOf<StyleWork.Done?>(null) }
    var undone by remember { mutableStateOf(false) }
    LaunchedEffect(done) { if (done != null) { delay(6_000); onClose() } }
    fun go(also: Boolean) { c.appScope.launch { done = StyleWork.update(c, after, also) } }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.SurfaceRaised).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val d = done
            if (d == null) {
                Text(title, style = RtType.bodyStrong, color = RtColors.TextPrimary)
                Text(
                    if (made.isEmpty()) "“${after.name}” changes for the Reels you make in it from now on."
                    else "“${after.name}” changes for new Reels. ${made.size} Reel${if (made.size == 1) " was" else "s were"} made in it: change ${if (made.size == 1) "it" else "them"} too? Posted Reels keep their look.",
                    style = RtType.caption, color = RtColors.TextSecondary,
                )
                DialogChoice("New Reels only") { go(false) }
                if (made.isNotEmpty()) DialogChoice("Also the ${made.size} made in it (made again)") { go(true) }
                DialogChoice("Cancel", quiet = true, onClick = onClose)
            } else {
                Text(if (undone) "Put back as it was" else "“${after.name}” updated" + if (d.reels.isNotEmpty()) " · making ${d.reels.size} again" else "", style = RtType.bodyStrong, color = RtColors.TextPrimary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!undone) DialogChoice("Undo") { undone = true; c.appScope.launch { StyleWork.undo(c, d) } }
                    DialogChoice("Close", quiet = true, onClick = onClose)
                }
            }
        }
    }
}

/**
 * Save this Reel's look: as a new style (named, one of yours), over the style it was made in
 * (asks first; that style's original can always be restored), or not at all (just this Reel).
 */
@Composable
internal fun SaveLookDialog(vm: StudioViewModel, s: StudioState, onClose: () -> Unit) {
    val c = appContainer()
    val plan = s.timeline ?: s.plan ?: return onClose()
    val from = remember(s.options.styleId, s.options.vibe) { s.options.styleId?.let(c.styles::get) ?: Styles.builtInFor(s.options.vibe)?.let { c.styles.get(it.id) } }
    var name by remember { mutableStateOf(s.title.take(30).ifBlank { "My look" }) }
    var updating by remember { mutableStateOf<StudioStyle?>(null) }
    updating?.let { after -> UpdateStyleDialog(after, "Update “${after.name}”?", onClose); return }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(RtColors.SurfaceRaised).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Save this look", style = RtType.bodyStrong, color = RtColors.TextPrimary)
            Text("Its captions, text, colour, transitions and pace. What's on the video stays with each Reel.", style = RtType.caption, color = RtColors.TextSecondary)
            Text("AS A NEW STYLE", style = RtType.label, color = RtColors.TextTertiary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                    textStyle = RtType.body.copy(color = RtColors.TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = RtColors.Primary, unfocusedBorderColor = RtColors.Hairline, cursorColor = RtColors.Primary),
                    modifier = Modifier.weight(1f),
                )
                Text("Save", style = RtType.button, color = RtColors.Primary, modifier = Modifier.clickable(role = Role.Button) { vm.saveLookAsStyle(name); onClose() }.padding(10.dp))
            }
            from?.let { st ->
                DialogChoice("Update “${st.name}”" + if (st.builtIn) " (its original stays: Restore original)" else "") {
                    updating = Styles.fromReel(plan, s.options, st.id, st.name).copy(builtIn = st.builtIn, favourite = st.favourite, version = st.version, about = st.about)
                }
            }
            DialogChoice("Just this Reel", quiet = true, onClick = onClose)
        }
    }
}

@Composable
internal fun DialogChoice(label: String, quiet: Boolean = false, onClick: () -> Unit) {
    Text(
        label, style = RtType.button, color = if (quiet) RtColors.TextSecondary else RtColors.Primary,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
    )
}
