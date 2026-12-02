package com.satish.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.satish.musicplayer.data.db.SongEntity
import com.satish.musicplayer.data.db.SortOption
import kotlinx.coroutines.launch

private val ALPHABET_CHARS: List<Char> = listOf('#') + ('A'..'Z').toList()

/**
 * High-speed alphabetical thumb-scroller for 7,000+ track lists.
 * Maps A–Z (and #) directly to precomputed list indices for Title/Artist/Album sorts,
 * and scrubs proportionally by year when sorted by Release Year.
 */
@Composable
fun AlphabetFastScroller(
    songs: List<SongEntity>,
    sortOption: SortOption,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    if (songs.size < 25) return

    val coroutineScope = rememberCoroutineScope()
    var railHeightPx by remember { mutableIntStateOf(1) }
    var activeIndicator by remember { mutableStateOf<String?>(null) }

    val sectionIndexMap = remember(songs, sortOption) {
        if (sortOption == SortOption.YEAR_DESC || sortOption == SortOption.YEAR_ASC) {
            emptyMap()
        } else {
            val map = HashMap<Char, Int>(28)
            songs.forEachIndexed { idx, song ->
                val raw = when (sortOption) {
                    SortOption.TITLE_ASC, SortOption.TITLE_DESC -> song.title
                    SortOption.ARTIST_ASC -> song.artist
                    SortOption.ALBUM_ASC -> song.album
                    SortOption.YEAR_DESC, SortOption.YEAR_ASC -> song.title
                }
                val ch = raw.firstOrNull()?.uppercaseChar() ?: '#'
                val key = if (ch in 'A'..'Z') ch else '#'
                map.putIfAbsent(key, idx)
            }
            map
        }
    }

    val isAlphabetical = sortOption != SortOption.YEAR_DESC && sortOption != SortOption.YEAR_ASC

    fun jumpToFraction(yPx: Float) {
        val fraction = (yPx / railHeightPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        if (isAlphabetical) {
            val slot = (fraction * (ALPHABET_CHARS.size - 1)).toInt().coerceIn(0, ALPHABET_CHARS.lastIndex)
            val targetChar = ALPHABET_CHARS[slot]
            activeIndicator = targetChar.toString()

            val exactIdx = sectionIndexMap[targetChar]
            val targetIdx = exactIdx ?: run {
                if (sortOption == SortOption.TITLE_DESC) {
                    var found: Int? = null
                    for (offset in slot downTo 0) {
                        found = sectionIndexMap[ALPHABET_CHARS[offset]]
                        if (found != null) break
                    }
                    found ?: (fraction * songs.lastIndex).toInt()
                } else {
                    var found: Int? = null
                    for (offset in slot until ALPHABET_CHARS.size) {
                        found = sectionIndexMap[ALPHABET_CHARS[offset]]
                        if (found != null) break
                    }
                    found ?: (fraction * songs.lastIndex).toInt()
                }
            }
            coroutineScope.launch {
                listState.scrollToItem(targetIdx.coerceIn(0, songs.lastIndex))
            }
        } else {
            val targetIdx = (fraction * songs.lastIndex).toInt().coerceIn(0, songs.lastIndex)
            val yr = songs[targetIdx].year
            activeIndicator = if (yr > 0) yr.toString() else "—"
            coroutineScope.launch {
                listState.scrollToItem(targetIdx)
            }
        }
    }

    Box(modifier = modifier) {
        val indicatorText = activeIndicator
        if (indicatorText != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 36.dp)
                    .size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = indicatorText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(26.dp)
                .padding(vertical = 8.dp)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(13.dp),
                )
                .onSizeChanged { railHeightPx = it.height }
                .pointerInput(songs, sortOption) {
                    detectTapGestures(
                        onPress = { offset ->
                            jumpToFraction(offset.y)
                            tryAwaitRelease()
                            activeIndicator = null
                        },
                    )
                }
                .pointerInput(songs, sortOption) {
                    detectVerticalDragGestures(
                        onDragStart = { offset -> jumpToFraction(offset.y) },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            jumpToFraction(change.position.y)
                        },
                        onDragEnd = { activeIndicator = null },
                        onDragCancel = { activeIndicator = null },
                    )
                },
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val displayLetters = if (isAlphabetical) {
                ALPHABET_CHARS
            } else {
                listOf('★', '•', '•', '•', '•', '•', '•', '•', '•', '★')
            }
            displayLetters.forEach { ch ->
                val isSelected = activeIndicator == ch.toString()
                Text(
                    text = ch.toString(),
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}
