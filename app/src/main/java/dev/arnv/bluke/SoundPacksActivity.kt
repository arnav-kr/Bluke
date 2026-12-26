@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke

import dev.arnv.bluke.R
import androidx.compose.ui.res.stringResource
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.SettingsSegment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import dev.arnv.bluke.sound.toFolderName
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import dev.arnv.bluke.sound.CustomSoundPack
import dev.arnv.bluke.sound.CustomSoundPackRepository
import dev.arnv.bluke.sound.SELECTED_BUILT_IN_SOUND_PREFERENCE
import dev.arnv.bluke.sound.SoundPackImportResult
import dev.arnv.bluke.sound.SwitchType
import dev.arnv.bluke.sound.builtInSoundProfileId
import dev.arnv.bluke.sound.customSoundProfileId
import dev.arnv.bluke.sound.selectedBuiltInSound
import dev.arnv.bluke.sound.saveSoundCycleSelection
import dev.arnv.bluke.sound.soundCycleSelection
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import dev.arnv.bluke.ui.normalizedCycleSelection
import dev.arnv.bluke.ui.selectedOrFirstEnabled
import dev.arnv.bluke.ui.toggledCycleSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SoundPacksActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        val repository = CustomSoundPackRepository(applicationContext)
        val preferences = getSharedPreferences("app_prefs", MODE_PRIVATE)

        setContent {
            val uiResources = androidx.compose.ui.platform.LocalResources.current
            MyApplicationTheme {
                val loadedPacks by androidx.compose.runtime.produceState<List<CustomSoundPack>?>(null, repository) {
                    value = withContext(Dispatchers.IO) { repository.listPacks() }
                }
                val initialPacks = loadedPacks ?: return@MyApplicationTheme
                var packs by remember { mutableStateOf(initialPacks) }
                var preview by remember { mutableStateOf<SoundChoice?>(null) }
                androidx.lifecycle.compose.LifecycleStartEffect(Unit) {
                    onStopOrDispose { preview = null }
                }
                LaunchedEffect(preview) {
                    val sample = preview ?: return@LaunchedEffect
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(3500L) { previewSound(sample) }
                            ?: error("Sample timed out")
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(this@SoundPacksActivity,
                            R.string.sound_preview_failed, android.widget.Toast.LENGTH_SHORT).show()
                    } finally {
                        if (preview === sample) preview = null
                    }
                }
                val initialProfileIds = remember {
                    SwitchType.entries.map(::builtInSoundProfileId) + packs.map { customSoundProfileId(it.id) }
                }
                val initialCycleSelection = remember {
                    soundCycleSelection(preferences, packs.map { it.id })
                }
                var cycleSelection by remember {
                    mutableStateOf(initialCycleSelection)
                }
                val storedProfileId = remember {
                    packs.firstOrNull { it.id == repository.selectedPackId() }?.let { customSoundProfileId(it.id) }
                        ?: builtInSoundProfileId(selectedBuiltInSound(preferences))
                }
                var selectedProfileId by remember {
                    mutableStateOf(selectedOrFirstEnabled(storedProfileId, initialCycleSelection, initialProfileIds)!!)
                }
                var importing by remember { mutableStateOf(false) }
                var pendingDeletion by remember { mutableStateOf<CustomSoundPack?>(null) }
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val snackbarHostState = remember { SnackbarHostState() }

                fun selectProfile(profileId: String) {
                    val builtIn = SwitchType.entries.firstOrNull { builtInSoundProfileId(it) == profileId }
                    if (builtIn != null) {
                        repository.select(null)
                        preferences.edit { putString(SELECTED_BUILT_IN_SOUND_PREFERENCE, builtIn.name) }
                        selectedProfileId = profileId
                        return
                    }
                    val custom = packs.firstOrNull { customSoundProfileId(it.id) == profileId }
                    if (custom != null) {
                        repository.select(custom.id)
                        selectedProfileId = profileId
                    }
                }

                LaunchedEffect(Unit) {
                    if (selectedProfileId != storedProfileId) selectProfile(selectedProfileId)
                }
                val importer = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        importing = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                try {
                                    contentResolver.openInputStream(uri)?.use(repository::importZip)
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    null
                                }
                                    ?: SoundPackImportResult.Failure(uiResources.getString(R.string.ui_could_not_read_the_selected_file))
                            }
                            importing = false
                            when (result) {
                                is SoundPackImportResult.Success -> {
                                    packs = withContext(Dispatchers.IO) { repository.listPacks() }
                                    selectedProfileId = customSoundProfileId(result.pack.id)
                                    cycleSelection = cycleSelection + customSoundProfileId(result.pack.id)
                                    saveSoundCycleSelection(preferences, cycleSelection)
                                    snackbarHostState.showSnackbar(uiResources.getString(R.string.ui_imported_and_selected_s, result.pack.name))
                                }
                                is SoundPackImportResult.Duplicate -> {
                                    snackbarHostState.showSnackbar(uiResources.getString(R.string.ui_s_is_already_imported, result.pack.name))
                                }
                                is SoundPackImportResult.Failure -> {
                                    snackbarHostState.showSnackbar(result.message)
                                }
                            }
                        }
                    }
                }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

                var renaming by remember { mutableStateOf<CustomSoundPack?>(null) }
                renaming?.let { pack ->
                    var name by remember(pack.id) { mutableStateOf(pack.name) }
                    val label = name.trim()
                    val valid = label.isNotEmpty() && label.codePointCount(0, label.length) <= 48 && label.none { it.isISOControl() }
                    AlertDialog(onDismissRequest = { renaming = null },
                        title = { Text(stringResource(R.string.pack_rename)) },
                        text = {
                            androidx.compose.material3.OutlinedTextField(value = name, onValueChange = { name = it },
                                singleLine = true, label = { Text(stringResource(R.string.pack_name)) }, isError = !valid,
                                supportingText = { Text("${label.codePointCount(0, label.length)} / 48") })
                        },
                        confirmButton = {
                            TextButton(enabled = valid, onClick = {
                                repository.renamePack(pack.id, label)
                                packs = packs.map { if (it.id == pack.id) it.copy(name = label) else it }
                                renaming = null
                            }) { Text(stringResource(R.string.ui_save)) }
                        },
                        dismissButton = { TextButton(onClick = { renaming = null }) { Text(stringResource(R.string.ui_cancel)) } })
                }
                pendingDeletion?.let { pack ->
                    AlertDialog(
                        onDismissRequest = { pendingDeletion = null },
                        title = { Text(stringResource(R.string.ui_delete_s, pack.name)) },
                        text = { Text(stringResource(R.string.ui_this_removes_the_imported_pack_from_bluke_built_in_sounds_are_not_affect)) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    pendingDeletion = null
                                    scope.launch {
                                        val deleted = withContext(Dispatchers.IO) {
                                            repository.deletePack(pack.id)
                                        }
                                        if (deleted) {
                                            val updatedPacks = withContext(Dispatchers.IO) { repository.listPacks() }
                                            packs = updatedPacks
                                            val profileIds = SwitchType.entries.map(::builtInSoundProfileId) +
                                                updatedPacks.map { customSoundProfileId(it.id) }
                                            val nextCycle = normalizedCycleSelection(
                                                cycleSelection - customSoundProfileId(pack.id),
                                                profileIds,
                                            )
                                            val nextSelected = selectedOrFirstEnabled(selectedProfileId, nextCycle, profileIds)!!
                                            cycleSelection = nextCycle
                                            saveSoundCycleSelection(preferences, nextCycle)
                                            selectProfile(nextSelected)
                                            snackbarHostState.showSnackbar(uiResources.getString(R.string.ui_deleted_s, pack.name))
                                        } else {
                                            snackbarHostState.showSnackbar(uiResources.getString(R.string.ui_could_not_delete_s, pack.name))
                                        }
                                    }
                                },
                            ) { Text(stringResource(R.string.ui_delete)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingDeletion = null }) { Text(stringResource(R.string.ui_cancel)) }
                        },
                    )
                }

                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        androidx.compose.material3.LargeFlexibleTopAppBar(
                            title = { Text(stringResource(R.string.ui_key_sounds)) },
                            navigationIcon = {
                                IconButton(onClick = ::finish) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = uiResources.getString(R.string.ui_back))
                                }
                            },
                            scrollBehavior = scrollBehavior,
                        )
                    },
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        var enabled by remember { mutableStateOf(preferences.getBoolean("key_sound_enabled", true)) }
                        dev.arnv.bluke.ui.SettingsSegment(dev.arnv.bluke.ui.SettingsItemData(
                            title = stringResource(R.string.ui_key_sounds),
                            subtitle = stringResource(R.string.key_sound_media),
                            checked = enabled, onCheckedChange = {
                                enabled = it
                                preferences.edit { putBoolean("key_sound_enabled", enabled) }
                            }), 0, 1)
                        var help by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                        val browser = androidx.compose.ui.platform.LocalUriHandler.current
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Button(onClick = {
                                importer.launch(arrayOf("application/zip", "application/octet-stream"))
                            }, enabled = !importing) {
                                if (importing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(uiResources.getString(if (importing) R.string.ui_importing else R.string.ui_import_pack))
                            }
                            androidx.compose.material3.FilledTonalButton(onClick = {
                                preview = null
                                try {
                                    browser.openUri("https://mechvibes.com/sound-packs/")
                                } catch (_: IllegalArgumentException) {
                                    scope.launch { snackbarHostState.showSnackbar("mechvibes.com/sound-packs/") }
                                }
                            }) {
                                Text("Mechvibes")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                            }
                            IconButton(onClick = { help = true }) {
                                Icon(Icons.Default.Info, stringResource(R.string.pack_help))
                            }
                        }
                        if (help) AlertDialog(
                            onDismissRequest = { help = false },
                            title = { Text(stringResource(R.string.pack_help)) },
                            text = { Text(stringResource(R.string.pack_instructions)) },
                            confirmButton = {
                                TextButton(onClick = { help = false }) { Text(stringResource(R.string.ui_got_it)) }
                            },
                        )
                        Text(
                            uiResources.getString(R.string.ui_sound_profiles),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        val choices = SwitchType.entries.map { SoundChoice.BuiltIn(it) } +
                            packs.map { SoundChoice.Imported(it) }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            choices.forEachIndexed { index, choice ->
                                SoundProfileChoice(
                                    title = choice.title,
                                    playing = preview?.id == choice.id,
                                    onPreview = { preview = if (preview?.id == choice.id) null else choice },
                                    subtitle = uiResources.getString(choice.subtitle),
                                    selected = selectedProfileId == choice.id,
                                    includedInCycle = choice.id in cycleSelection,
                                    canRemoveFromCycle = choice.id !in cycleSelection || cycleSelection.size > 1,
                                    index = index,
                                    count = choices.size,
                                    onRename = (choice as? SoundChoice.Imported)?.let {
                                        { preview = null; renaming = it.pack }
                                    },
                                    onDelete = (choice as? SoundChoice.Imported)?.let {
                                        { preview = null; pendingDeletion = it.pack }
                                    },
                                    onSelect = {
                                        val nextCycle = cycleSelection + choice.id
                                        cycleSelection = nextCycle
                                        saveSoundCycleSelection(preferences, nextCycle)
                                        selectProfile(choice.id)
                                    },
                                    onCycleToggle = {
                                        if (choice.id !in cycleSelection || cycleSelection.size > 1) {
                                            val profileIds = choices.map { it.id }
                                            val nextCycle = toggledCycleSelection(cycleSelection, choice.id)
                                            val nextSelected = selectedOrFirstEnabled(selectedProfileId, nextCycle, profileIds)!!
                                            cycleSelection = nextCycle
                                            saveSoundCycleSelection(preferences, nextCycle)
                                            selectProfile(nextSelected)
                                        }
                                    },
                                )
                            }
                        }
                        if (packs.isEmpty()) {
                            Text(
                                uiResources.getString(R.string.ui_imported_packs_will_appear_in_this_same_list),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

private sealed interface SoundChoice {
    val id: String
    val title: String
    val subtitle: Int

    data class BuiltIn(val switchType: SwitchType) : SoundChoice {
        override val id = builtInSoundProfileId(switchType)
        override val title = switchType.displayName
        override val subtitle = R.string.ui_built_in
    }

    data class Imported(val pack: CustomSoundPack) : SoundChoice {
        override val id = customSoundProfileId(pack.id)
        override val title = pack.name
        override val subtitle = R.string.ui_imported_mechvibes_pack
    }
}

@Composable
private fun SoundProfileChoice(
    playing: Boolean,
    onPreview: () -> Unit,
    title: String,
    subtitle: String,
    selected: Boolean,
    includedInCycle: Boolean,
    canRemoveFromCycle: Boolean,
    index: Int,
    count: Int,
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onSelect: () -> Unit,
    onCycleToggle: () -> Unit,
) {
    val uiResources = androidx.compose.ui.platform.LocalResources.current
    SettingsSegment(SettingsItemData(
        title = if (title.length > 48) title.take(47).trimEnd { it.isHighSurrogate() } + "…" else title,
        subtitle = subtitle,
        selected = selected,
        onClick = onSelect,
        icon = {
            IconButton(onClick = onPreview) {
                Icon(if (playing) Icons.Default.Stop else Icons.Default.PlayArrow,
                    stringResource(if (playing) R.string.stop_sound_preview else R.string.sound_preview, title))
            }
        },
        action = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val include = stringResource(R.string.ui_include_in_toolbar_cycle) + ", " + title
                Checkbox(
                    colors = dev.arnv.bluke.ui.cycleColors(selected),
                    modifier = Modifier.semantics { contentDescription = include },
                    checked = includedInCycle,
                    enabled = canRemoveFromCycle,
                    onCheckedChange = { onCycleToggle() },
                )
                if (onDelete != null && onRename != null) {
                    var open by remember { mutableStateOf(false) }
                    androidx.compose.foundation.layout.Box {
                        IconButton(onClick = { open = true }) {
                            Icon(Icons.Default.MoreVert, uiResources.getString(R.string.ui_more_options_for_s, title))
                        }
                        dev.arnv.bluke.ui.SettingsMenu(open, { open = false }) {
                            androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.pack_rename)) },
                                onClick = { open = false; onRename() })
                            androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.ui_delete)) },
                                onClick = { open = false; onDelete() })
                        }
                    }
                }
            }
        },
    ), index, count)
}

// A short, isolated audition never changes the keyboard, cycle or mute preference.
private suspend fun SoundPacksActivity.previewSound(choice: SoundChoice) {
    val pool = android.media.SoundPool.Builder().setMaxStreams(4)
        .setAudioAttributes(dev.arnv.bluke.sound.keySoundAttributes()).build()
    try {
        // Use the same physical key for both samples. A down-only pack stays down-only.
        val pack = (choice as? SoundChoice.Imported)?.pack
        val code = pack?.pressFiles?.keys?.sorted()?.let { keys ->
            keys.firstOrNull { it in pack.releaseFiles } ?: keys.firstOrNull()
        }
        suspend fun load(down: Boolean): Int? {
            val ready = kotlinx.coroutines.CompletableDeferred<Boolean>()
            pool.setOnLoadCompleteListener { _, _, status -> ready.complete(status == 0) }
            val id = withContext(Dispatchers.IO) {
                if (choice is SoundChoice.BuiltIn) {
                    val path = if (down) "press/GENERIC_R0.wav" else "release/GENERIC.wav"
                    assets.openFd("audio/${choice.switchType.toFolderName()}/$path").use { pool.load(it, 1) }
                } else {
                    val p = checkNotNull(pack)
                    val samples = if (down) p.pressFiles[code] ?: p.defaultPressFiles
                        else p.releaseFiles[code] ?: p.defaultReleaseFiles
                    samples.firstOrNull()?.let { pool.load(it.absolutePath, 1) }
                }
            } ?: return null
            check(id != 0 && ready.await())
            return id
        }
        val press = checkNotNull(load(true))
        val lift = load(false)
        repeat(3) {
            check(pool.play(press, .8f, .8f, 1, 0, 1f) != 0)
            kotlinx.coroutines.delay(95)
            if (lift != null) check(pool.play(lift, .8f, .8f, 1, 0, 1f) != 0)
            kotlinx.coroutines.delay(if (it == 2) 420L else 90L)
        }
    } finally {
        pool.release()
    }
}
