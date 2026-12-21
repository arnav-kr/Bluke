package dev.arnv.bluke.sound

import dev.arnv.bluke.R
import android.content.Context
import androidx.core.content.edit
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

const val CUSTOM_SOUND_PACK_PREFERENCE = "custom_sound_pack_id"

data class CustomSoundPack(
    val id: String,
    val name: String,
    val directory: File,
    val defaultPressFiles: List<File>,
    val defaultReleaseFiles: List<File>,
    val pressFiles: Map<Int, List<File>>,
    val releaseFiles: Map<Int, List<File>>,
)

sealed interface SoundPackImportResult {
    data class Success(val pack: CustomSoundPack) : SoundPackImportResult
    data class Duplicate(val pack: CustomSoundPack) : SoundPackImportResult
    data class Failure(val message: String) : SoundPackImportResult
}

internal class CustomSoundPackRepository(
    private val context: Context,
    private val audioSpriteConverter: AudioSpriteConverter = AndroidAudioSpriteConverter(context),
) {
    private companion object {
        const val MAX_ARCHIVE_ENTRIES = 512
        const val MAX_UNCOMPRESSED_BYTES = 64L * 1024L * 1024L
        const val MAX_ENTRY_BYTES = 16L * 1024L * 1024L
        private val installLock = Any()
        val AUDIO_EXTENSIONS = setOf("mp3", "ogg", "wav", "m4a", "aac", "flac")
    }

    private val packsDirectory = File(context.filesDir, "soundpacks")
    private val preferences = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    fun selectedPackId(): String? = preferences.getString(CUSTOM_SOUND_PACK_PREFERENCE, null)

    fun select(packId: String?) {
        preferences.edit {
            if (packId == null) remove(CUSTOM_SOUND_PACK_PREFERENCE)
            else putString(CUSTOM_SOUND_PACK_PREFERENCE, packId)
        }
    }

    fun selectedPack(): CustomSoundPack? {
        val selectedId = selectedPackId() ?: return null
        return findPack(selectedId) ?: run {
            select(null)
            null
        }
    }

    private fun recover(id: String) {
        val destination = File(packsDirectory, id)
        val backup = File(packsDirectory, ".restore-$id")
        if (!destination.exists() && backup.isDirectory) backup.renameTo(destination)
    }

    fun listPacks(): List<CustomSoundPack> = synchronized(installLock) {
        packsDirectory.listFiles().orEmpty().filter { it.name.startsWith(".restore-") }
            .forEach { recover(safePackId(it.name.removePrefix(".restore-"))) }
        packsDirectory.listFiles()
        .orEmpty()
        .filter { it.isDirectory && !it.name.startsWith(".") }
        .mapNotNull { directory -> runCatching { parsePack(directory) }.getOrNull() }
        .sortedBy { it.name.lowercase() }
    }

    fun findPack(id: String): CustomSoundPack? = synchronized(installLock) {
        recover(safePackId(id))
        val directory = File(packsDirectory, safePackId(id))
        if (!directory.isDirectory) return null
        return runCatching { parsePack(directory) }.getOrNull()
    }

    fun renamePack(id: String, label: String) = synchronized(installLock) {
        val name = label.trim()
        require(name.isNotEmpty() && name.codePointCount(0, name.length) <= 48 && name.none { it.isISOControl() })
        // Keep the archive and stable ID untouched, including when the ID uses the config hash.
        preferences.edit { putString("sound_label_$id", name) }
    }

    fun deletePack(id: String): Boolean = synchronized(installLock) {
        val pack = findPack(id) ?: return false
        val wasSelected = selectedPackId() == pack.id
        val deleted = pack.directory.deleteRecursively()
        if (deleted) preferences.edit { remove("sound_label_$id") }
        if (deleted && wasSelected) select(null)
        return deleted
    }

    fun importZip(input: InputStream): SoundPackImportResult {
        packsDirectory.mkdirs()
        val staging = File(packsDirectory, ".import-${System.nanoTime()}")
        return try {
            staging.mkdirs()
            extractZip(input, staging)
            val configFile = staging.walkTopDown()
                .firstOrNull { it.isFile && it.name.equals("config.json", ignoreCase = true) &&
                    "__MACOSX" !in it.relativeTo(staging).invariantSeparatorsPath.split('/') }
                ?: return SoundPackImportResult.Failure(context.getString(R.string.ui_the_archive_does_not_contain_a_config_json_file))
                    .also { staging.deleteRecursively() }
            val root = configFile.parentFile ?: staging
            val canonicalConfig = File(root, "config.json")
            if (configFile != canonicalConfig) check(configFile.renameTo(canonicalConfig))
            val parsed = preparePack(root)
            synchronized(installLock) {
                findPack(parsed.id)?.let { existing ->
                    staging.deleteRecursively()
                    return SoundPackImportResult.Duplicate(existing)
                }
                val destination = File(packsDirectory, safePackId(parsed.id))
                // Keep a damaged installation recoverable until the replacement is in place.
                val backup = File(packsDirectory, ".restore-${destination.name}")
                if (backup.exists()) check(backup.deleteRecursively())
                if (destination.exists()) check(destination.renameTo(backup))
                if (!root.renameTo(destination)) {
                    if (backup.exists()) check(backup.renameTo(destination))
                    error("Could not install sound pack.")
                }
                val installed = try {
                    parsePack(destination)
                } catch (failure: Exception) {
                    if (destination.deleteRecursively() && backup.exists()) backup.renameTo(destination)
                    throw failure
                }
                if (backup.exists()) backup.deleteRecursively()
                staging.deleteRecursively()
                // Keep the cycle and active selection in a single preferences transaction
                // even if the importing Activity is recreated during conversion.
                val cycle = preferences.getStringSet(CYCLE_KEY_SOUNDS_PREFERENCE, null)
                preferences.edit {
                    putString(CUSTOM_SOUND_PACK_PREFERENCE, installed.id)
                    if (cycle != null) putStringSet(CYCLE_KEY_SOUNDS_PREFERENCE, cycle + customSoundProfileId(installed.id))
                }
                SoundPackImportResult.Success(installed)
            }
        } catch (error: UnsupportedSoundPackException) {
            staging.deleteRecursively()
            SoundPackImportResult.Failure(error.message ?: context.getString(R.string.ui_unsupported_sound_pack))
        } catch (error: Exception) {
            staging.deleteRecursively()
            SoundPackImportResult.Failure(error.message ?: context.getString(R.string.ui_could_not_import_this_sound_pack))
        }
    }

    private fun preparePack(root: File): CustomSoundPack {
        val configFile = File(root, "config.json")
        require(configFile.isFile) { context.getString(R.string.ui_the_sound_pack_config_json_must_be_at_the_pack_root) }
        val config = JSONObject(configFile.readText())
        val definitions = config.optJSONObject("definitions") ?: config.optJSONObject("defs")
        if (definitions != null) {
            convertNamedPack(root, configFile, config, definitions)
        } else {
            val legacy = config.optJSONObject("defines")
            val sprite = legacy?.keys()?.asSequence()?.any { legacy.optJSONArray(it) != null } == true
            val type = config.optString("key_define_type").lowercase().ifEmpty { if (sprite) "single" else "multi" }
            if (type == "single") convertAudioSpritePack(root, configFile, config)
            else if (type == "multi") configFile.writeText(config.put("key_define_type", type).toString())
        }
        return parsePack(root)
    }

    // V2 uses W3C key names and end times. Legacy defines use scan codes and durations.
    private fun convertNamedPack(root: File, file: File, config: JSONObject, definitions: JSONObject) {
        val method = config.optString("definition_method", "single").lowercase()
        require(method in setOf("single", "multi") && config.optInt("config_version", 2) <= 2 &&
            !config.optString("soundpack_type").equals("mouse", true)) {
            context.getString(R.string.keyboard_sound_pack_required)
        }
        val sources = linkedMapOf<File, MutableList<AudioSpriteSlice>>()
        for (name in definitions.keys()) {
            val key = namedSoundKeys[name] ?: continue
            val definition = definitions.optJSONObject(name) ?: continue
            val own = if (method == "multi") definition.optString("audio_file") else ""
            val path = own.ifBlank { config.optString("audio_file") }
            val source = resolveAudioPattern(root, path).singleOrNull()?.canonicalFile ?: continue
            val timing = definition.optJSONArray("timing")
            val clips = mutableListOf<AudioSpriteSlice>()
            if (timing == null && !definition.has("timing") && method == "multi") {
                clips.add(AudioSpriteSlice(key.toString(), 0.0, Double.MAX_VALUE))
            } else if (timing != null && timing.length() in 1..2) {
                for (index in 0 until timing.length()) {
                    val pair = timing.optJSONArray(index) ?: break
                    val start = pair.optDouble(0)
                    val end = pair.optDouble(1)
                    if (!start.isFinite() || !end.isFinite() || start < 0 || end <= start) break
                    clips.add(AudioSpriteSlice(if (index == 0) "$key" else "$key-up", start, end - start))
                }
            }
            if (clips.isNotEmpty()) sources.getOrPut(source) { mutableListOf() }.addAll(clips)
        }
        val converted = JSONObject()
        var total = 0L
        for ((index, entry) in sources.entries.withIndex()) {
            val destination = File(root, ".bluke-samples/$index")
            val files = try {
                audioSpriteConverter.convert(entry.key, destination, entry.value)
            } catch (error: Exception) {
                if (sources.size == 1) throw error
                destination.deleteRecursively()
                continue
            }
            total += files.values.distinct().sumOf { it.length() }
            require(total <= MAX_UNCOMPRESSED_BYTES) { context.getString(R.string.ui_the_sound_pack_is_too_large) }
            for ((key, output) in files) {
                if (key.endsWith("-up") && key.removeSuffix("-up") !in files) continue
                converted.put(key, output.relativeTo(root).invariantSeparatorsPath)
            }
        }
        require(converted.length() > 0) { context.getString(R.string.ui_no_audio_sprite_samples_could_be_converted) }
        File(root, "config.original.json").writeText(config.toString())
        config.put("key_define_type", "multi").put("defines", converted).put("sound", "").put("soundup", "")
        file.writeText(config.toString())
    }

    private fun convertAudioSpritePack(root: File, configFile: File, config: JSONObject) {
        val sourceFiles = resolveAudioPattern(root, config.optString("sound"))
        require(sourceFiles.size == 1) { context.getString(R.string.ui_the_audio_sprite_pack_must_reference_one_playable_sound_file) }
        val definitions = config.optJSONObject("defines")
            ?: error(context.getString(R.string.ui_the_audio_sprite_pack_has_no_key_definitions))
        val slices = definitions.keys().asSequence().mapNotNull { key ->
            val range = definitions.optJSONArray(key) ?: return@mapNotNull null
            if (range.length() < 2) return@mapNotNull null
            AudioSpriteSlice(
                key = key,
                startMillis = range.optDouble(0, -1.0),
                durationMillis = range.optDouble(1, -1.0),
            ).takeIf { it.startMillis >= 0 && it.durationMillis > 0 }
        }.toList()
        require(slices.isNotEmpty()) { context.getString(R.string.ui_the_audio_sprite_pack_has_no_valid_key_ranges) }

        val generatedDirectory = File(root, ".bluke-samples")
        val converted = audioSpriteConverter.convert(sourceFiles.single(), generatedDirectory, slices)
        require(converted.isNotEmpty()) { context.getString(R.string.ui_no_audio_sprite_samples_could_be_converted) }
        val convertedDefinitions = JSONObject()
        converted.forEach { (key, file) ->
            convertedDefinitions.put(key, file.relativeTo(root).invariantSeparatorsPath)
        }
        val defaultFile = converted["30"] ?: converted.values.first()
        if (!File(root, "config.original.json").exists()) {
            File(root, "config.original.json").writeText(config.toString(2))
        }
        config.put("key_define_type", "multi")
        config.put("sound", defaultFile.relativeTo(root).invariantSeparatorsPath)
        config.put("soundup", "")
        config.put("defines", convertedDefinitions)
        config.put("version", 2)
        configFile.writeText(config.toString(2))
    }

    private fun extractZip(input: InputStream, destination: File) {
        var entryCount = 0
        var totalBytes = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ARCHIVE_ENTRIES) { context.getString(R.string.ui_the_archive_contains_too_many_files) }
                val relativePath = validatedArchivePath(entry.name, context)
                if (relativePath.isEmpty()) continue
                val output = File(destination, relativePath)
                val destinationPath = destination.canonicalPath + File.separator
                require(output.canonicalPath.startsWith(destinationPath)) { context.getString(R.string.ui_unsafe_path_in_sound_pack_archive) }
                if (entry.isDirectory) {
                    output.mkdirs()
                } else {
                    output.parentFile?.mkdirs()
                    output.outputStream().buffered().use { target ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var entryBytes = 0L
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            entryBytes += count
                            totalBytes += count
                            require(entryBytes <= MAX_ENTRY_BYTES) { context.getString(R.string.ui_a_sound_pack_file_is_too_large) }
                            require(totalBytes <= MAX_UNCOMPRESSED_BYTES) { context.getString(R.string.ui_the_sound_pack_is_too_large) }
                            target.write(buffer, 0, count)
                        }
                    }
                }
                zip.closeEntry()
            }
        }
    }

    private fun parsePack(root: File): CustomSoundPack {
        val configFile = File(root, "config.json")
        require(configFile.isFile) { context.getString(R.string.ui_the_sound_pack_config_json_must_be_at_the_pack_root) }
        val config = JSONObject(configFile.readText())
        val type = config.optString("key_define_type")
        if (type == "single") {
            throw UnsupportedSoundPackException(
                context.getString(R.string.ui_this_audio_sprite_pack_has_not_been_converted_for_low_latency_playback)
            )
        }
        require(type == "multi") { context.getString(R.string.keyboard_sound_pack_required) }

        val name = config.optString("name").trim().ifEmpty { context.getString(R.string.ui_imported_sound_pack) }
        val configuredId = config.optString("id").trim()
        val id = safePackId(configuredId.ifEmpty { stableId(config.optString("name").trim().ifEmpty { "Imported sound pack" }, configFile.readText()) })
        val defaultPress = resolveAudioPattern(root, config.optString("sound"))
        val defaultRelease = resolveAudioPattern(root, config.optString("soundup"))
        val press = mutableMapOf<Int, List<File>>()
        val release = mutableMapOf<Int, List<File>>()
        val definitions = config.optJSONObject("defines") ?: JSONObject()
        definitions.keys().forEach { rawKey ->
            val isRelease = rawKey.endsWith("-up")
            val keyCode = rawKey.removeSuffix("-up").toIntOrNull() ?: return@forEach
            val files = resolveAudioPattern(root, definitions.optString(rawKey))
            if (files.isNotEmpty()) {
                if (isRelease) release[keyCode] = files else press[keyCode] = files
            }
        }
        require(defaultPress.isNotEmpty() || press.isNotEmpty()) {
            context.getString(R.string.ui_the_pack_does_not_contain_any_playable_key_down_audio_files)
        }
        return CustomSoundPack(
            id = id,
            name = preferences.getString("sound_label_$id", null) ?: name,
            directory = root,
            defaultPressFiles = defaultPress,
            defaultReleaseFiles = defaultRelease,
            pressFiles = press,
            releaseFiles = release,
        )
    }

    private fun resolveAudioPattern(root: File, pattern: String): List<File> {
        if (pattern.isBlank()) return emptyList()
        val candidates = expandNumberRange(pattern, context)
        return candidates.mapNotNull { relativePath ->
            val safePath = runCatching { validatedArchivePath(relativePath) }.getOrNull() ?: return@mapNotNull null
            val file = File(root, safePath)
            val rootPath = root.canonicalPath + File.separator
            val supported = file.extension.lowercase() in AUDIO_EXTENSIONS
            file.takeIf { supported && it.isFile && it.length() > 0 && it.canonicalPath.startsWith(rootPath) }
        }
    }

    private fun stableId(name: String, config: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$name\n$config".toByteArray())
            .take(8)
            .joinToString("") { byte -> "%02x".format(byte) }
        return "pack-$digest"
    }

    private fun safePackId(value: String): String = value
        .lowercase()
        .replace(Regex("[^a-z0-9._-]+"), "-")
        .trim('-', '.')
        .take(80)
        .ifEmpty { "imported-pack" }
}

internal fun validatedArchivePath(path: String, context: Context? = null): String {
    val normalized = path.replace('\\', '/').trimStart('/')
    require(normalized.isNotBlank()) { context?.getString(R.string.ui_empty_path_in_sound_pack_archive) ?: "Empty path in sound pack archive." }
    require(!Regex("^[A-Za-z]:").containsMatchIn(normalized)) { "Unsafe path in sound pack archive." }
    require(normalized.split('/').none { it == ".." }) { "Unsafe path in sound pack archive." }
    return normalized
}

internal fun expandNumberRange(pattern: String, context: Context? = null): List<String> {
    val match = Regex("\\{(-?\\d+)-(-?\\d+)\\}").find(pattern) ?: return listOf(pattern)
    val start = match.groupValues[1].toInt()
    val end = match.groupValues[2].toInt()
    require(end >= start && end.toLong() - start <= 64) { context?.getString(R.string.ui_invalid_or_excessive_audio_file_range) ?: "Invalid or excessive audio-file range." }
    return (start..end).map { value -> pattern.replaceRange(match.range, value.toString()) }
}

private class UnsupportedSoundPackException(message: String) : IllegalArgumentException(message)

internal fun mechvibesKeyCodeForHid(hidCode: Int): Int? = when (hidCode) {
    in 0x04..0x1d -> intArrayOf(
        30, 48, 46, 32, 18, 33, 34, 35, 23, 36, 37, 38, 50,
        49, 24, 25, 16, 19, 31, 20, 22, 47, 17, 45, 21, 44,
    )[hidCode - 0x04]
    in 0x1e..0x26 -> hidCode - 0x1c
    0x27 -> 11
    0x28 -> 28
    0x29 -> 1
    0x2a -> 14
    0x2b -> 15
    0x2c -> 57
    0x2d -> 12
    0x2e -> 13
    0x2f -> 26
    0x30 -> 27
    0x31 -> 43
    0x33 -> 39
    0x34 -> 40
    0x35 -> 41
    0x36 -> 51
    0x37 -> 52
    0x38 -> 53
    0x39 -> 58
    in 0x3a..0x43 -> 59 + (hidCode - 0x3a)
    0x44 -> 87
    0x45 -> 88
    0x46 -> 3639
    0x47 -> 70
    0x48 -> 3653
    0x49 -> 3666
    0x4a -> 3655
    0x4b -> 3657
    0x4c -> 3667
    0x4d -> 3663
    0x4e -> 3665
    0x4f -> 57421
    0x50 -> 57419
    0x51 -> 57424
    0x52 -> 57416
    0x53 -> 69
    in 0x54..0x65 -> intArrayOf(3637, 55, 74, 78, 3612, 79, 80, 81, 75, 76, 77, 71, 72, 73, 82, 83, 86, 3677)[hidCode - 0x54]
    0xe0 -> 29
    0xe1 -> 42
    0xe2 -> 56
    0xe3 -> 3675
    0xe4 -> 3613
    0xe5 -> 54
    0xe6 -> 3640
    0xe7 -> 3676
    else -> null
}

// The HID names follow the usage table from A (0x04) through Application (0x65).
private val namedSoundKeys = buildMap {
    val names = ('A'..'Z').map { "Key$it" } + "1234567890".map { "Digit$it" } +
        listOf("Enter", "Escape", "Backspace", "Tab", "Space", "Minus", "Equal", "BracketLeft", "BracketRight",
            "Backslash", "", "Semicolon", "Quote", "Backquote", "Comma", "Period", "Slash", "CapsLock") +
        (1..12).map { "F$it" } +
        listOf("PrintScreen", "ScrollLock", "Pause", "Insert", "Home", "PageUp", "Delete", "End", "PageDown",
            "ArrowRight", "ArrowLeft", "ArrowDown", "ArrowUp", "NumLock", "NumpadDivide", "NumpadMultiply",
            "NumpadSubtract", "NumpadAdd", "NumpadEnter") +
        "1234567890".map { "Numpad$it" } + listOf("NumpadDecimal", "IntlBackslash", "ContextMenu")
    names.forEachIndexed { i, name -> mechvibesKeyCodeForHid(i + 4)?.let { put(name, it) } }
    listOf("ControlLeft", "ShiftLeft", "AltLeft", "MetaLeft", "ControlRight", "ShiftRight", "AltRight",
        "MetaRight").forEachIndexed { i, name -> put(name, checkNotNull(mechvibesKeyCodeForHid(i + 0xe0))) }
}
