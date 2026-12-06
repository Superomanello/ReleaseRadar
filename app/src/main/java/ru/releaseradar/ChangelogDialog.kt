package ru.releaseradar

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Окно «Что изменилось».
 *
 * [fullHistory] = false — короткая сводка после обновления (одна или несколько
 * новых версий), [fullHistory] = true — вся история из настроек.
 */
@Composable
fun ChangelogDialog(
    entries: List<Changelog.Entry>,
    fullHistory: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = Changelog.language(context)
    val title = if (fullHistory) {
        stringResource(R.string.changelog_history)
    } else {
        stringResource(R.string.whats_new_title)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(title, fontWeight = FontWeight.Bold)
        },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 430.dp)) {
                entries.forEach { entry ->
                    item {
                        Text(
                            text = stringResource(R.string.changelog_version, entry.version),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    items(Changelog.items(entry, lang)) { line ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Text(
                                text = "•",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    item {
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.whats_new_close))
            }
        }
    )
}
