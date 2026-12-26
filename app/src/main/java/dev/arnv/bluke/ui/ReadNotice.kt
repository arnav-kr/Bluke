package dev.arnv.bluke.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.arnv.bluke.R

/** For instructions, paths and errors that must stay readable until dismissed. */
@Composable
internal fun rememberReadNotice(@StringRes title: Int): (String) -> Unit {
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    message?.let { body ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text(stringResource(title)) },
            text = {
                SelectionContainer {
                    Text(body, Modifier.verticalScroll(rememberScrollState()))
                }
            },
            confirmButton = {
                TextButton(onClick = { message = null }) { Text(stringResource(R.string.ui_close)) }
            }
        )
    }
    return { message = it }
}
