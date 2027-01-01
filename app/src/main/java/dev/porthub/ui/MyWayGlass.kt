package dev.porthub.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// Cache the two lights at the size of the viewport. No screen captures, offscreen blur or idle animation.
internal fun Modifier.arcShiftSky() = drawWithCache {
    val a = Brush.radialGradient(listOf(Color(0xFF163B53), Color.Transparent),
        Offset(size.width * .08f, -size.height * .05f), size.maxDimension * .72f)
    val b = Brush.radialGradient(listOf(Color(0xAC493087), Color.Transparent),
        Offset(size.width, size.height * .62f), size.maxDimension * .64f)
    onDrawBehind {
        drawRect(Color(0xFF070D19))
        drawRect(a)
        drawRect(b)
    }
}

private val Ice = Brush.linearGradient(listOf(Color(0xB5304664), Color(0xD4152038), Color(0xBD262344)))
private val Rim = Brush.linearGradient(listOf(Color(0x837CEDE8), Color(0x20FFFFFF), Color(0x527F86EB)))
internal val Current = Brush.horizontalGradient(listOf(Color(0xFF74F0DB), Color(0xFF8FCAFF)))
internal fun Modifier.glass(shape: RoundedCornerShape = Corner) =
    background(Ice, shape).border(1.dp, Rim, shape)

@Composable
internal fun ArcShiftDock(
    items: List<Pair<String, ImageVector>>, active: String, busy: Int, navigate: (String) -> Unit,
) {
    val capsule = RoundedCornerShape(28.dp)
    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp).widthIn(max = 520.dp)
        .fillMaxWidth().glass(capsule).padding(5.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (name, icon) ->
            val selected = name == active
            val wide by animateDpAsState(if (selected) 48.dp else 22.dp, tween(210), label = "Selection")
            val count = if (name == "Activity") busy else 0
            Column(Modifier.weight(1f).clip(capsule).selectable(selected, role = Role.Tab) {
                if (!selected) navigate(name)
            }.heightIn(min = 52.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(wide, 30.dp).then(if (selected) Modifier.background(Current, capsule) else Modifier))
                    Icon(icon, if (count > 0) "$name, $count tasks" else name, Modifier.size(20.dp),
                        tint = if (selected) Color(0xFF091728) else Color.White)
                    if (count > 0) Box(Modifier.align(Alignment.TopEnd).size(7.dp).background(Color(0xFFFFB260), capsule))
                }
                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else PanelColors.subtle)
            }
        }
    }
}
