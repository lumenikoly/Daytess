package app.daytess.android

import app.daytess.ui.DaytessStrings
import app.daytess.ui.R as UiR
import app.daytess.ui.l
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.test.TestBase
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class DaytessBackupTest : TestBase() {
    @Before fun initializeResources() {
        DaytessStrings.initialize(app)
    }

    @Test fun legacyBackupMapsDefaultPreferencesToDaytess() {
        checkBackup("app.openband.android")
    }

    @Test fun currentBackupKeepsDefaultPreferences() {
        checkBackup(BuildConfig.APPLICATION_ID)
    }

    @Test fun unrelatedApplicationBackupIsRejected() {
        val archive = archive("example.other.app")
        val failure = assertThrows(IllegalStateException::class.java) {
            DaytessBackup.prepare(app, Uri.fromFile(archive)) {}
        }
        assertEquals(l(UiR.string.daytess_this_backup_was_created_by_another_app), failure.message)
    }

    private fun checkBackup(sourceApplicationId: String) {
        val archive = archive(sourceApplicationId)
        DaytessBackup.prepare(app, Uri.fromFile(archive)) {}.use { prepared ->
            val preferences = checkNotNull(prepared.payload[
                "preferences/${BuildConfig.APPLICATION_ID}_preferences.json"
            ])
            assertEquals("ru", JSONArray(preferences.readText()).getJSONObject(0).getString("value"))
            if (sourceApplicationId != BuildConfig.APPLICATION_ID) {
                assertFalse(prepared.payload.containsKey("preferences/${sourceApplicationId}_preferences.json"))
            }
        }
    }

    private fun archive(sourceApplicationId: String): File {
        val directory = File(app.cacheDir, "backup-fixture").apply { mkdirs() }
        val database = File(directory, "history")
        SQLiteDatabase.openOrCreateDatabase(database, null).use {
            it.execSQL("CREATE TABLE IF NOT EXISTS DEVICE (ID INTEGER PRIMARY KEY)")
            it.execSQL("CREATE TABLE IF NOT EXISTS USER (ID INTEGER PRIMARY KEY)")
            it.version = 1
        }
        val preferences = JSONArray().put(JSONObject()
            .put("key", "language").put("type", "string").put("value", "ru"))
        val files = linkedMapOf(
            "database/Gadgetbridge" to database.readBytes(),
            "preferences/${sourceApplicationId}_preferences.json" to preferences.toString().toByteArray(),
        )
        val descriptors = JSONArray()
        val archive = File(directory, "daytess.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
                val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
                    .joinToString("") { "%02x".format(it) }
                descriptors.put(JSONObject().put("name", name).put("size", bytes.size).put("sha256", hash))
            }
            val metadata = JSONObject().put("format", "daytess-backup").put("version", 1)
                .put("created", Instant.now().toString()).put("app", sourceApplicationId)
                .put("schema", 1).put("entries", descriptors)
            zip.putNextEntry(ZipEntry("daytess.json"))
            zip.write(metadata.toString().toByteArray())
            zip.closeEntry()
        }
        return archive
    }
}
