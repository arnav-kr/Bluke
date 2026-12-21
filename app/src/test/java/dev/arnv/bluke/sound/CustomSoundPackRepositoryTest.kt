package dev.arnv.bluke.sound

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CustomSoundPackRepositoryTest {
    @Test fun namedMultiKeepsSeparateFilesAndFractionalReleaseBoundaries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val seen = mutableListOf<AudioSpriteSlice>()
        val repo = CustomSoundPackRepository(context, AudioSpriteConverter { source, output, slices ->
            output.mkdirs()
            seen.addAll(slices)
            slices.associate { clip ->
                clip.key to output.resolve("same.wav").apply { writeBytes(source.readBytes()) }
            }
        })
        val config = """{"id":"split","name":"Split","config_version":"2","definition_method":"multi",
            "audio_file":"main.ogg","defs":{
                "KeyA":{"timing":[[10,15.5],[15.5,30]]},"NumpadEnter":{"audio_file":"./other.wav"},
                "KeyB":{"audio_file":"missing.wav"},"KeyC":{"timing":[[2,1]]},
                "KeyD":{"timing":[[0,1],[1,2],[2,3]]},"MouseLeft":{"timing":[[0,1]]}
            }}"""
        val result = repo.importZip(zip("test/config.json" to config.toByteArray(),
            "test/main.ogg" to byteArrayOf(3), "test/other.wav" to byteArrayOf(8)).inputStream())
        val pack = (result as SoundPackImportResult.Success).pack
        assertEquals(setOf(30, 3612), pack.pressFiles.keys)
        assertEquals(setOf(30), pack.releaseFiles.keys)
        assertEquals(5.5, seen.first { it.key == "30" }.durationMillis, 0.0)
        assertEquals(15.5, seen.first { it.key == "30-up" }.startMillis, 0.0)
        assertEquals(8, pack.pressFiles.getValue(3612).single().readBytes().first().toInt())
        assertEquals(3, pack.pressFiles.getValue(30).single().readBytes().first().toInt())
    }

    @Test fun unsupportedAndBrokenDefinitionsLeaveSelectionAlone() {
        val repo = CustomSoundPackRepository(ApplicationProvider.getApplicationContext())
        val existing = repo.importZip(multiFileArchive("original", "Original").inputStream())
        assertTrue(existing is SoundPackImportResult.Success)
        for (config in listOf(
            """{"definitions":{"MouseLeft":{"timing":[[0,1]]}}}""",
            """{"config_version":3,"defs":{"KeyA":{"timing":[[0,1]]}}}""",
            """{"definitions":{"Space":{"timing":[[-1,1]]}}}""",
            """{"definitions":{"Space":{"timing":[[0,30]]}},"audio_file":"missing.wav"}""",
        )) {
            assertTrue(repo.importZip(zip("config.json" to config.toByteArray()).inputStream()) is SoundPackImportResult.Failure)
            assertEquals("original", repo.selectedPackId())
        }
    }

    @Test fun unfinishedImportsAreNeverSelectable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directory = java.io.File(context.filesDir, "soundpacks/.import-1")
        directory.mkdirs()
        java.io.File(directory, "config.json").writeText(
            """{"name":"Ghost","id":"ghost","version":2,"sound":"press.ogg"}"""
        )
        java.io.File(directory, "press.ogg").writeBytes(byteArrayOf(1))
        assertTrue(CustomSoundPackRepository(context).listPacks().none { it.id == "ghost" })
    }

    @Test
    fun importsAndSelectsV2MultiFilePack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = CustomSoundPackRepository(context)
        val archive = zip(
            "pack/config.json" to """
                {
                  "id": "test-multi-pack",
                  "name": "Test Multi",
                  "version": 2,
                  "key_define_type": "multi",
                  "sound": "press_{0-1}.ogg",
                  "soundup": "release.ogg",
                  "defines": { "30": "a.ogg" }
                }
            """.trimIndent().toByteArray(),
            "pack/press_0.ogg" to byteArrayOf(1),
            "pack/press_1.ogg" to byteArrayOf(2),
            "pack/release.ogg" to byteArrayOf(3),
            "pack/a.ogg" to byteArrayOf(4),
        )

        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet(CYCLE_KEY_SOUNDS_PREFERENCE, setOf("previous")).apply()
        val result = repository.importZip(ByteArrayInputStream(archive))

        assertTrue(result is SoundPackImportResult.Success)
        val pack = (result as SoundPackImportResult.Success).pack
        assertEquals("test-multi-pack", repository.selectedPackId())
        assertEquals(setOf("previous", customSoundProfileId(pack.id)), prefs.getStringSet(CYCLE_KEY_SOUNDS_PREFERENCE, null))
        repository.renamePack(pack.id, "  Daily  ")
        assertEquals("Daily", CustomSoundPackRepository(context).selectedPack()?.name)
        assertTrue(runCatching { repository.renamePack(pack.id, " ") }.isFailure)
        assertTrue(runCatching { repository.renamePack(pack.id, "a".repeat(49)) }.isFailure)
        assertEquals(pack.id, repository.selectedPackId())
        val backup = java.io.File(pack.directory.parentFile, ".restore-${pack.directory.name}")
        assertTrue(pack.directory.renameTo(backup))
        assertEquals(pack.id, CustomSoundPackRepository(context).selectedPack()?.id)
        assertTrue(pack.directory.isDirectory)
        assertEquals(2, pack.defaultPressFiles.size)
        assertEquals(1, pack.pressFiles.getValue(30).size)
    }

    @Test
    fun rejectsTraversalAndConvertsSpritePacks() {
        try {
            validatedArchivePath("../outside.ogg")
            fail("Traversal path should be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected.
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = CustomSoundPackRepository(
            context = context,
            audioSpriteConverter = AudioSpriteConverter { _, outputDirectory, slices ->
                outputDirectory.mkdirs()
                slices.associate { slice ->
                    val output = outputDirectory.resolve("${slice.key}.wav")
                    output.writeBytes(byteArrayOf(1, 2, 3))
                    slice.key to output
                }
            },
        )
        val archive = zip(
            "config.json" to """
                {
                  "name": "Sprite Pack",
                  "key_define_type": "single",
                  "sound": "sound.ogg",
                  "defines": { "30": [0, 100] }
                }
            """.trimIndent().toByteArray(),
            "sound.ogg" to byteArrayOf(1),
        )

        val result = repository.importZip(ByteArrayInputStream(archive))

        assertTrue(result is SoundPackImportResult.Success)
        val pack = (result as SoundPackImportResult.Success).pack
        assertTrue(pack.defaultPressFiles.isNotEmpty())
        assertTrue(pack.pressFiles.containsKey(30))
    }

    @Test
    fun mapsHidUsagesToMechvibesStandardKeycodes() {
        assertEquals(30, mechvibesKeyCodeForHid(0x04))
        assertEquals(16, mechvibesKeyCodeForHid(0x14))
        assertEquals(57, mechvibesKeyCodeForHid(0x2c))
        assertEquals(57416, mechvibesKeyCodeForHid(0x52))
    }

    @Test
    fun staleSelectedPackIsClearedForBuiltInFallback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = CustomSoundPackRepository(context)
        repository.select("pack-that-does-not-exist")

        assertNull(repository.selectedPack())
        assertNull(repository.selectedPackId())
    }

    @Test
    fun duplicateImportDoesNotOverwriteOrSelectTheInstalledPack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = CustomSoundPackRepository(context)
        val original = multiFileArchive(id = "duplicate-test-pack", name = "Original")
        val duplicate = multiFileArchive(id = "duplicate-test-pack", name = "Replacement")
        assertTrue(repository.importZip(ByteArrayInputStream(original)) is SoundPackImportResult.Success)
        repository.select(null)

        val result = repository.importZip(ByteArrayInputStream(duplicate))

        assertTrue(result is SoundPackImportResult.Duplicate)
        assertEquals("Original", repository.findPack("duplicate-test-pack")?.name)
        assertNull(repository.selectedPackId())
    }

    @Test
    fun deletingAnImportedPackRemovesItAndClearsItsSelection() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = CustomSoundPackRepository(context)
        val archive = multiFileArchive(id = "delete-test-pack", name = "Delete Me")
        assertTrue(repository.importZip(ByteArrayInputStream(archive)) is SoundPackImportResult.Success)

        assertTrue(repository.deletePack("delete-test-pack"))

        assertNull(repository.findPack("delete-test-pack"))
        assertNull(repository.selectedPackId())
    }

    private fun multiFileArchive(id: String, name: String): ByteArray = zip(
        "config.json" to """
            {
              "id": "$id",
              "name": "$name",
              "version": 2,
              "key_define_type": "multi",
              "sound": "press.ogg"
            }
        """.trimIndent().toByteArray(),
        "press.ogg" to byteArrayOf(1, 2, 3),
    )

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
