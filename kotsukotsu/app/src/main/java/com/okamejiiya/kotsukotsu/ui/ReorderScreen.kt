package com.okamejiiya.kotsukotsu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.stringResource
import com.okamejiiya.kotsukotsu.R
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.domain.AppState
import kotlin.math.roundToInt

/** P4: long-press and drag to reorder (arrow buttons as an alternative). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReorderScreen(state: AppState, onBack: () -> Unit) {
    val rowHeight = 68.dp
    val gap = 8.dp
    val stepPx = with(LocalDensity.current) { (rowHeight + gap).toPx() }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val habits by rememberUpdatedState(state.habits)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.menu_reorder)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Text(
                stringResource(R.string.reorder_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.habits.forEachIndexed { index, h -> androidx.compose.runtime.key(h.id) {
                val dragging = draggingId == h.id
                Row(
                    Modifier.fillMaxWidth().height(rowHeight)
                        .zIndex(if (dragging) 1f else 0f)
                        .offset { IntOffset(0, if (dragging) dragOffset.roundToInt() else 0) }
                        .then(if (dragging) Modifier.shadow(6.dp, RoundedCornerShape(14.dp)) else Modifier)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(14.dp))
                        .pointerInput(h.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { draggingId = h.id; dragOffset = 0f },
                                onDragEnd = { draggingId = null; dragOffset = 0f },
                                onDragCancel = { draggingId = null; dragOffset = 0f },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    val list = habits
                                    val from = list.indexOfFirst { it.id == h.id }
                                    val steps = (dragOffset / stepPx).roundToInt()
                                    val to = (from + steps).coerceIn(0, list.lastIndex)
                                    if (from >= 0 && to != from) {
                                        HabitRepository.move(from, to)
                                        dragOffset -= (to - from) * stepPx
                                    }
                                },
                            )
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Menu, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    HSpace(10.dp)
                    HabitIcon(h, 36.dp)
                    HSpace(10.dp)
                    Text(h.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { HabitRepository.move(index, index - 1) }, enabled = index > 0) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.move_up))
                    }
                    IconButton(onClick = { HabitRepository.move(index, index + 1) }, enabled = index < state.habits.lastIndex) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.move_down))
                    }
                }
            } }
        }
    }
}
