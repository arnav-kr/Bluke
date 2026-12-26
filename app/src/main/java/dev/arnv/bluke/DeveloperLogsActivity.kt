@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke

import androidx.compose.ui.res.stringResource
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import dev.arnv.bluke.utils.DeveloperLogManager
import dev.arnv.bluke.utils.LogType
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DeveloperLogsActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            MyApplicationTheme {
                val showNotice = dev.arnv.bluke.ui.rememberReadNotice(R.string.ui_developer_logs)
                val context = LocalContext.current
                val sharedPrefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                val scope = rememberCoroutineScope()

                val logs by DeveloperLogManager.logs.collectAsState()
                var searchQuery by remember { mutableStateOf("") }
                var isAutoSaveEnabled by remember { mutableStateOf(sharedPrefs.getBoolean("dev_auto_save_logs", false)) }

                val filteredLogs = remember(logs, searchQuery) {
                    if (searchQuery.isBlank()) logs
                    else logs.filter { it.message.contains(searchQuery, ignoreCase = true) || it.tag.contains(searchQuery, ignoreCase = true) }
                }

                val listState = rememberLazyListState()

                // Auto-scroll to bottom when new logs arrive if already near bottom
                LaunchedEffect(filteredLogs.size) {
                    if (filteredLogs.isNotEmpty()) {
                        listState.animateScrollToItem(filteredLogs.size - 1)
                    }
                }

                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        androidx.compose.material3.LargeFlexibleTopAppBar(
                            title = { Text(stringResource(R.string.ui_developer_logs)) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiResources.getString(R.string.ui_back))
                                }
                            },
                            actions = {
                                IconButton(onClick = { DeveloperLogManager.clearLogs() }) {
                                    Icon(Icons.Default.Delete, contentDescription = uiResources.getString(R.string.ui_clear_logs))
                                }
                                IconButton(onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val logText = filteredLogs.joinToString("\n") { "[${it.timestamp}] [${it.type}] [${it.tag}] ${it.message}" }
                                    val clip = ClipData.newPlainText(uiResources.getString(R.string.ui_developer_logs), logText)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, uiResources.getString(R.string.ui_copied_to_clipboard), Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = uiResources.getString(R.string.ui_copy))
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        try {
                                            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                                            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                            val file = File(downloadsDir, "bluke_logs_$timeStamp.txt")
                                            val logText = filteredLogs.joinToString("\n") { "[${it.timestamp}] [${it.type}] [${it.tag}] ${it.message}" }
                                            FileWriter(file).use { it.write(logText) }
                                            showNotice(uiResources.getString(R.string.ui_saved_to_downloads_s, file.name))
                                        } catch (e: Exception) {
                                            showNotice(uiResources.getString(R.string.ui_failed_to_save_s, e.message ?: e.javaClass.simpleName))
                                        }
                                    }
                                }) {
                                    Icon(Icons.Default.Save, contentDescription = uiResources.getString(R.string.ui_save_to_file))
                                }
                            },
                            scrollBehavior = scrollBehavior
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        // Settings bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.ui_autosave_for_adb_files_bluke_dev_logs_txt), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = isAutoSaveEnabled,
                                onCheckedChange = {
                                    isAutoSaveEnabled = it
                                    sharedPrefs.edit { putBoolean("dev_auto_save_logs", it) }
                                    DeveloperLogManager.updateAutoSaveConfig(context)
                                }
                            )
                        }

                        // Search bar
                        TextField(
                            shape = MaterialTheme.shapes.extraLarge,
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            placeholder = { Text(stringResource(R.string.ui_filter_logs)) },
                            singleLine = true
                        )

                        Spacer(Modifier.height(8.dp))

                        // Log list
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            items(filteredLogs) { logEntry ->
                                val color = when (logEntry.type) {
                                    LogType.ERROR -> MaterialTheme.colorScheme.error
                                    LogType.BLUETOOTH_PACKET -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Text(
                                    text = "[${logEntry.tag}] ${logEntry.message}",
                                    color = color,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
