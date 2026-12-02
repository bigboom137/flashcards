package com.flashcards.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flashcards.data.DeckSummary

/**
 * Picks the decks for one study session. Cards from everything ticked are shuffled
 * together, so related decks can be revised in one go instead of one after another.
 */
@Composable
fun StudyDecksDialog(
    decks: List<DeckSummary>,
    initialReverse: Boolean,
    onDismiss: () -> Unit,
    onStart: (deckIds: List<Long>, reverse: Boolean, onlyDue: Boolean) -> Unit,
) {
    // Decks with something due are the ones you usually want, so they start ticked.
    // Null means untouched: the default follows the deck list, which may still be
    // loading when the dialog opens. The first tick freezes it into a real choice.
    var picked by remember { mutableStateOf<Set<Long>?>(null) }
    val selected = picked ?: decks.filter { it.due > 0 }.map { it.deck.id }.toSet()
    fun toggle(id: Long) {
        picked = if (id in selected) selected - id else selected + id
    }
    var reverse by remember { mutableStateOf(initialReverse) }

    val chosen = decks.filter { it.deck.id in selected }
    val due = chosen.sumOf { it.due }
    val total = chosen.sumOf { it.total }
    // Nothing due anywhere in the selection: offer the whole pile rather than a dead end.
    val onlyDue = due > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Study several decks") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            selected.isEmpty() -> "Pick at least one deck"
                            due > 0 -> "$due card${if (due == 1) "" else "s"} due in ${chosen.size} deck${if (chosen.size == 1) "" else "s"}"
                            else -> "Nothing due · $total card${if (total == 1) "" else "s"} to study anyway"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            picked = if (selected.size == decks.size) emptySet()
                            else decks.map { it.deck.id }.toSet()
                        },
                    ) { Text(if (selected.size == decks.size) "None" else "All") }
                }

                LazyColumn(
                    Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(decks, key = { it.deck.id }) { summary ->
                        val id = summary.deck.id
                        val checked = id in selected
                        Row(
                            Modifier.fillMaxWidth().clickable { toggle(id) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { toggle(id) })
                            Column(Modifier.weight(1f)) {
                                Text(
                                    summary.deck.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                summary.deck.folder?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (summary.due > 0) "${summary.due} due" else "—",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (summary.due > 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                DirectionPicker(reverse) { reverse = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected.isNotEmpty() && total > 0,
                // Keep the deck order stable so returning to the screen resumes the
                // same session instead of starting a new one.
                onClick = { onStart(decks.map { it.deck.id }.filter { it in selected }, reverse, onlyDue) },
            ) { Text("Start") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
