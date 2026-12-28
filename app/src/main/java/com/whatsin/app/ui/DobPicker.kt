package com.whatsin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.whatsin.app.ui.components.PopButton
import com.whatsin.app.ui.components.PopCard
import java.util.Calendar

val MONTH_NAMES = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

private val ROW_HEIGHT = 46.dp
private const val VISIBLE_ROWS = 5

/**
 * Date-of-birth picker built for birthdays: three scrolling lists (day, month, year)
 * so nobody has to tap "previous month" fifty times.
 */
@Composable
fun DobPickerDialog(
    initialYear: Int?,
    initialMonth: Int?,
    initialDay: Int?,
    onDismiss: () -> Unit,
    onConfirm: (year: Int, month: Int, day: Int) -> Unit
) {
    val today = remember { Calendar.getInstance() }
    val thisYear = today.get(Calendar.YEAR)
    val thisMonth = today.get(Calendar.MONTH)
    val thisDay = today.get(Calendar.DAY_OF_MONTH)

    var year by remember { mutableIntStateOf(initialYear ?: (thisYear - 20)) }
    var month by remember { mutableIntStateOf(initialMonth ?: 0) }
    var day by remember { mutableIntStateOf(initialDay ?: 1) }

    val years = remember { (thisYear downTo thisYear - 110).toList() }
    val monthCount = if (year == thisYear) thisMonth + 1 else 12
    val safeMonth = month.coerceAtMost(monthCount - 1)

    val daysInMonth = remember(year, safeMonth) {
        Calendar.getInstance().apply { clear(); set(year, safeMonth, 1) }
            .getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val dayCount = if (year == thisYear && safeMonth == thisMonth) minOf(daysInMonth, thisDay) else daysInMonth
    val safeDay = day.coerceAtMost(dayCount)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        PopCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(26.dp),
            contentPadding = 18.dp
        ) {
            Text(
                text = "When were you born?",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Scroll each list and tap your day, month and year.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WheelColumn(
                    title = "Day",
                    items = (1..dayCount).map { it.toString() },
                    selectedIndex = safeDay - 1,
                    onSelect = { day = it + 1 },
                    modifier = Modifier.weight(0.8f)
                )
                WheelColumn(
                    title = "Month",
                    items = MONTH_NAMES.take(monthCount),
                    selectedIndex = safeMonth,
                    onSelect = { month = it },
                    modifier = Modifier.weight(1.5f)
                )
                WheelColumn(
                    title = "Year",
                    items = years.map { it.toString() },
                    selectedIndex = years.indexOf(year).coerceAtLeast(0),
                    onSelect = { year = years[it] },
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "$safeDay ${MONTH_NAMES[safeMonth]} $year",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 14.dp)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PopButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    container = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    height = 50.dp
                )
                PopButton(
                    text = "Done",
                    onClick = { onConfirm(year, safeMonth, safeDay) },
                    modifier = Modifier.weight(1f),
                    height = 50.dp
                )
            }
        }
    }
}

@Composable
private fun WheelColumn(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val listState = rememberLazyListState()

    // Bring the current choice to the middle row when the list first appears / changes length.
    LaunchedEffect(items.size) {
        listState.scrollToItem((selectedIndex - VISIBLE_ROWS / 2).coerceAtLeast(0))
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(ROW_HEIGHT * VISIBLE_ROWS)
                .clip(RoundedCornerShape(16.dp))
                .background(cs.surfaceVariant)
        ) {
            itemsIndexed(items) { i, label ->
                val selected = i == selectedIndex
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ROW_HEIGHT)
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) cs.primary else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = if (selected) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge,
                        color = if (selected) cs.onPrimary else cs.onSurface
                    )
                }
            }
        }
    }
}
