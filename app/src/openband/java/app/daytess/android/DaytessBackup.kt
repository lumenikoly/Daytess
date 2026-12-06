package app.daytess.android

import app.daytess.ui.l
import app.daytess.ui.R as UiR

import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.AtomicFile
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.entities.DaoMaster
import nodomain.freeyourgadget.gadgetbridge.externalevents.notifications.apps.NotificationAppRepository
import nodomain.freeyourgadget.gadgetbridge.util.FileUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Complete app-state archive. Only staged, validated files can reach apply(). */
internal object DaytessBackup {
    private const val MAX_BYTES = 8L * 1024 * 1024 * 1024
    private const val MAX_ENTRIES = 50_000
    private const val MANIFEST = "daytess.json"
    private const val DB = "database/Gadgetbridge"
    private const val RECOVERY = "daytess-recovery.zip"
    private const val JOURNAL = "daytess-restore-pending"
    private val gate = Any()
    private val cleanup = java.util.concurrent.Executors.newSingleThreadExecutor { task -> Thread(task, "daytess-backup-cleanup") }
    fun discard(backup: Prepared) { cleanup.execute { backup.close() } }
    private fun app(context: Context) = context.applicationContext as GBApplication
    fun recoveryFile(context: Context) = File(context.noBackupFilesDir, RECOVERY)
    fun pending(context: Context) = File(context.noBackupFilesDir, JOURNAL).exists()
    private fun temp(context: Context) = File(context.cacheDir, "daytess-backup-${UUID.randomUUID()}").apply { check(mkdirs()) }
    class Prepared(val directory: File, val manifest: JSONObject, val payload: Map<String, File>) : Closeable {
        val date: String get() = manifest.getString("created")
        override fun close() { directory.deleteRecursively() }
    }

    private fun validPath(name: String): Boolean = name.isNotEmpty() && !name.contains('\\') && !name.contains('\u0000') &&
        name.split('/').all { it.isNotEmpty() && it != "." && it != ".." } &&
        (name == DB || name.startsWith("preferences/") && name.count { it == '/' } == 1 && name.endsWith(".json") ||
            name.startsWith("files/internal/") || name.startsWith("files/external/"))

    private fun files(root: File): Map<String, File> {
        val base = root.canonicalFile
        if (!base.exists()) return emptyMap()
        val result = linkedMapOf<String, File>()
        base.walkTopDown().onEnter { it.canonicalFile == it.absoluteFile && it.canonicalPath.startsWith(base.path) }.forEach { file ->
            if (file.isFile && file.canonicalFile == file.absoluteFile && !file.name.endsWith(".log") && !file.name.endsWith(".log.zip")) {
                check(result.size < MAX_ENTRIES) { l(UiR.string.daytess_too_many_files) }
                result[file.relativeTo(base).invariantSeparatorsPath] = file
            }
        }
        return result
    }
    private fun prefsDirectory(context: Context) = File(context.applicationInfo.dataDir, "shared_prefs")
    private fun preferenceNames(context: Context) = prefsDirectory(context).listFiles().orEmpty()
        .filter { it.isFile && it.name.endsWith(".xml") }.map { it.name.removeSuffix(".xml") }.plus(listOf(context.packageName + "_preferences", "daytess_appearance", "daytess_travel", "daytess_training", "daytess_demo_band", "daytess_demo_notification_apps")).distinct().sorted()

    private fun preferences(prefs: SharedPreferences): ByteArray {
        val array = JSONArray()
        prefs.all.toSortedMap().forEach { (key, value) ->
            val row = JSONObject().put("key", key)
            when (value) {
                is Boolean -> row.put("type", "boolean").put("value", value)
                is Int -> row.put("type", "int").put("value", value)
                is Long -> row.put("type", "long").put("value", value.toString())
                is Float -> { check(value.isFinite()); row.put("type", "float").put("value", value.toString()) }
                is String -> row.put("type", "string").put("value", value)
                is Set<*> -> { check(value.all { it is String }); row.put("type", "set").put("value", JSONArray(value.toList().sortedBy { it.toString() })) }
                null -> return@forEach
                else -> error(l(UiR.string.daytess_unknown_preference_type))
            }
            array.put(row)
        }
        return array.toString().toByteArray(Charsets.UTF_8)
    }
    private fun decode(file: File): Map<String, Any> {
        check(file.length() <= 16L * 1024 * 1024) { l(UiR.string.daytess_preferences_file_is_too_large) }
        val array = JSONArray(file.readText())
        val result = linkedMapOf<String, Any>()
        for (i in 0 until array.length()) {
            val row = array.getJSONObject(i); val key = row.getString("key")
            check(key !in result) { l(UiR.string.daytess_duplicate_preference) }
            val value: Any = when (row.getString("type")) {
                "boolean" -> row.get("value").also { check(it is Boolean) }
                "int" -> row.getString("value").toInt()
                "long" -> row.getString("value").toLong()
                "float" -> row.getString("value").toFloat().also { check(it.isFinite()) }
                "string" -> row.get("value").also { check(it is String) }
                "set" -> row.getJSONArray("value").let { values -> (0 until values.length()).map { n -> values.get(n).also { check(it is String) } as String }.toSet() }
                else -> error(l(UiR.string.daytess_unknown_preference_type))
            }
            result[key] = value
        }
        return result
    }
    private fun writePreferences(prefs: SharedPreferences, values: Map<String, Any>) {
        val editor = prefs.edit().clear()
        values.forEach { (key, value) -> when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is String -> editor.putString(key, value)
            is Set<*> -> editor.putStringSet(key, value.map { it as String }.toSet())
        } }
        check(editor.commit()) { l(UiR.string.daytess_could_not_save_settings) }
    }
    private fun copy(input: InputStream, output: OutputStream, limit: Long, digest: MessageDigest? = null): Long {
        val buffer = ByteArray(64 * 1024); var total = 0L
        while (true) {
            val count = input.read(buffer); if (count < 0) break
            total += count; check(total <= limit) { l(UiR.string.daytess_file_is_too_large) }
            output.write(buffer, 0, count); digest?.update(buffer, 0, count)
        }
        return total
    }
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    fun export(context: Context, target: File, progress: (String) -> Unit) = synchronized(gate) {
        val stage = temp(context)
        try {
            progress(l(UiR.string.daytess_collecting_history))
            val database = File(stage, "database")
            app(context).databaseManager.exportDB(database)
            val descriptors = JSONArray(); var total = 0L
            ZipOutputStream(BufferedOutputStream(FileOutputStream(target))).use { zip ->
                fun entry(name: String, input: InputStream) {
                    check(validPath(name)); check(descriptors.length() < MAX_ENTRIES)
                    zip.putNextEntry(ZipEntry(name))
                    val digest = MessageDigest.getInstance("SHA-256")
                    val size = input.use { copy(it, zip, MAX_BYTES - total, digest) }; total += size
                    zip.closeEntry()
                    descriptors.put(JSONObject().put("name", name).put("size", size).put("sha256", hex(digest.digest())))
                }
                entry(DB, database.inputStream())
                progress(l(UiR.string.daytess_saving_settings))
                preferenceNames(context).forEach { name -> entry("preferences/${name}.json", preferences(context.getSharedPreferences(name, 0)).inputStream()) }
                progress(l(UiR.string.daytess_collecting_files))
                listOf("internal" to context.filesDir, "external" to FileUtils.getExternalFilesDir()).forEach { (kind, root) ->
                    files(root).forEach { (path, file) -> entry("files/${kind}/${path}", file.inputStream()) }
                }
                val metadata = JSONObject().put("format", "daytess-backup").put("version", 1).put("created", Instant.now().toString())
                    .put("app", BuildConfig.APPLICATION_ID).put("schema", DaoMaster.SCHEMA_VERSION).put("entries", descriptors)
                val manifestBytes = metadata.toString().toByteArray(Charsets.UTF_8)
                check(manifestBytes.size <= 8 * 1024 * 1024) { l(UiR.string.daytess_too_many_files_for_one_backup) }
                zip.putNextEntry(ZipEntry(MANIFEST)); zip.write(manifestBytes); zip.closeEntry()
            }
        } catch (failure: Exception) { target.delete(); throw failure }
        finally { stage.deleteRecursively() }
    }

    fun prepare(context: Context, uri: Uri, progress: (String) -> Unit): Prepared {
        val root = temp(context)
        try {
            progress(l(UiR.string.daytess_checking_file))
            val archive = File(root, "input.zip")
            context.contentResolver.openInputStream(uri).use { input ->
                checkNotNull(input); archive.outputStream().use { copy(input, it, MAX_BYTES) }
            }
            return prepareFile(root, archive, progress)
        } catch (failure: Exception) { root.deleteRecursively(); throw failure }
    }
    private fun prepareFile(root: File, archive: File, progress: (String) -> Unit): Prepared {
        val payload = linkedMapOf<String, File>()
        ZipFile(archive).use { zip ->
            val entries = zip.entries().toList()
            check(entries.size in 2..MAX_ENTRIES + 1 && entries.map { it.name }.toSet().size == entries.size) { l(UiR.string.daytess_invalid_backup_structure) }
            val metaEntry = checkNotNull(zip.getEntry(MANIFEST)) { l(UiR.string.daytess_this_is_not_a_daytess_backup) }
            val metaBytes = ByteArrayOutputStream().also { out -> zip.getInputStream(metaEntry).use { copy(it, out, 8L * 1024 * 1024) } }.toByteArray()
            val metadata = JSONObject(metaBytes.toString(Charsets.UTF_8))
            check(metadata.getString("format") == "daytess-backup" && metadata.getInt("version") == 1) { l(UiR.string.daytess_this_backup_version_is_not_supported) }
            val sourceApplicationId = metadata.getString("app")
            check(sourceApplicationId == BuildConfig.APPLICATION_ID || sourceApplicationId == "app.openband.android") {
                l(UiR.string.daytess_this_backup_was_created_by_another_app)
            }
            check(metadata.getInt("schema") in 1..DaoMaster.SCHEMA_VERSION) { l(UiR.string.daytess_this_backup_needs_a_newer_app_version) }
            Instant.parse(metadata.getString("created"))
            val descriptions = metadata.getJSONArray("entries")
            check(descriptions.length() == entries.size - 1) { l(UiR.string.daytess_backup_is_incomplete) }
            var total = 0L
            for (i in 0 until descriptions.length()) {
                val description = descriptions.getJSONObject(i); val name = description.getString("name")
                check(validPath(name) && name !in payload) { l(UiR.string.daytess_invalid_path_in_backup) }
                val size = description.getLong("size"); val hash = description.getString("sha256")
                check(size >= 0 && size <= MAX_BYTES - total && hash.matches(Regex("[0-9a-f]{64}"))) { l(UiR.string.daytess_invalid_file_size) }
                total += size
                check(size < root.usableSpace) { l(UiR.string.daytess_not_enough_storage_to_restore) }
                val entry = checkNotNull(zip.getEntry(name)); check(!entry.isDirectory && entry.size == size) { l(UiR.string.daytess_backup_is_damaged) }
                val file = File(root, "payload/${name}"); check(file.parentFile!!.mkdirs() || file.parentFile!!.isDirectory)
                val digest = MessageDigest.getInstance("SHA-256")
                val actual = file.outputStream().use { out -> zip.getInputStream(entry).use { copy(it, out, size, digest) } }
                check(actual == size && hex(digest.digest()) == hash) { l(UiR.string.daytess_backup_is_damaged) }
                if (name.startsWith("preferences/")) decode(file)
                payload[name] = file
            }
            val sourcePreferences = "preferences/${sourceApplicationId}_preferences.json"
            check(payload.containsKey(sourcePreferences)) { l(UiR.string.daytess_app_settings_are_missing_from_the_backup) }
            if (sourceApplicationId != BuildConfig.APPLICATION_ID) {
                val targetPreferences = "preferences/${BuildConfig.APPLICATION_ID}_preferences.json"
                check(targetPreferences !in payload) { l(UiR.string.daytess_invalid_backup_structure) }
                payload[targetPreferences] = checkNotNull(payload.remove(sourcePreferences))
            }
            val database = checkNotNull(payload[DB]) { l(UiR.string.daytess_history_is_missing_from_the_backup) }
            SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                check(db.version == metadata.getInt("schema")) { l(UiR.string.daytess_invalid_history_version) }
                db.rawQuery("PRAGMA quick_check", null).use { cursor -> check(cursor.moveToFirst() && cursor.getString(0) == "ok") { l(UiR.string.daytess_history_is_damaged) } }
                db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('DEVICE','USER')", null).use { check(it.count == 2) { l(UiR.string.daytess_invalid_history_format) } }
            }
            progress(l(UiR.string.daytess_backup_is_ready_to_restore))
            return Prepared(root, metadata, payload)
        }
    }

    private fun apply(context: Context, backup: Prepared, progress: (String) -> Unit) {
        progress(l(UiR.string.daytess_restoring_history))
        app(context).databaseManager.importDB(checkNotNull(backup.payload[DB]))
        progress(l(UiR.string.daytess_restoring_files))
        listOf("internal" to context.filesDir, "external" to FileUtils.getExternalFilesDir()).forEach { (kind, root) ->
            val prefix = "files/${kind}/"
            val restored = backup.payload.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
            restored.forEach { (path, source) ->
                val target = File(root.canonicalFile, path)
                check(target.canonicalFile == target.absoluteFile && target.canonicalPath.startsWith(root.canonicalPath + File.separator)) { l(UiR.string.daytess_invalid_path) }
                check(target.parentFile!!.mkdirs() || target.parentFile!!.isDirectory)
                val atomic = AtomicFile(target); val output = atomic.startWrite()
                try { source.inputStream().use { copy(it, output, MAX_BYTES) }; atomic.finishWrite(output) }
                catch (failure: Exception) { atomic.failWrite(output); throw failure }
            }
            files(root).filterKeys { it !in restored }.values.forEach { check(it.delete()) { l(UiR.string.daytess_could_not_replace_file) } }
        }
        progress(l(UiR.string.daytess_restoring_settings))
        val restored = backup.payload.filterKeys { it.startsWith("preferences/") }
            .mapKeys { it.key.removePrefix("preferences/").removeSuffix(".json") }
        preferenceNames(context).filter { it !in restored }.forEach { name -> check(context.getSharedPreferences(name, 0).edit().clear().commit()) }
        restored.forEach { (name, file) -> writePreferences(context.getSharedPreferences(name, 0), decode(file)) }
        NotificationAppRepository.reload()
    }
    suspend fun disconnect(context: Context) {
        val application = app(context)
        if (application.deviceManager.devices.any { it.isConnected || it.isConnecting }) {
            application.deviceServiceInstance.disconnect()
            repeat(60) {
                if (application.deviceManager.devices.none { it.isConnected || it.isConnecting }) return
                kotlinx.coroutines.delay(250)
            }
            error(l(UiR.string.daytess_could_not_disconnect_your_band_disconnect_it_before_restoring))
        }
    }
    fun restore(context: Context, backup: Prepared, progress: (String) -> Unit) = synchronized(gate) {
        check(!pending(context)) { l(UiR.string.daytess_finish_the_previous_restore_first) }
        progress(l(UiR.string.daytess_saving_current_data))
        val recovery = File(context.noBackupFilesDir, RECOVERY)
        val fresh = File(context.noBackupFilesDir, "${RECOVERY}.new")
        export(context, fresh, progress)
        check(fresh.renameTo(recovery)) { l(UiR.string.daytess_could_not_save_current_data) }
        val journal = AtomicFile(File(context.noBackupFilesDir, JOURNAL))
        val marker = journal.startWrite(); marker.write("1".toByteArray()); journal.finishWrite(marker)
        try {
            apply(context, backup, progress)
            journal.delete()
            check(!pending(context)) { l(UiR.string.daytess_could_not_finish_restoring) }
        } catch (failure: Exception) {
            try { recover(context, progress) }
            catch (rollback: Exception) { throw IOException(l(UiR.string.daytess_restore_interrupted_your_previous_backup_is_safe_retry_on_the_nex), rollback) }
            throw IOException(l(UiR.string.daytess_could_not_restore_file_previous_data_has_been_recovered), failure)
        }
    }
    fun recover(context: Context, progress: (String) -> Unit): Boolean = synchronized(gate) {
        if (!pending(context)) return@synchronized false
        val root = temp(context)
        try {
            val backup = prepareFile(root, File(context.noBackupFilesDir, RECOVERY), progress)
            apply(context, backup, progress)
            AtomicFile(File(context.noBackupFilesDir, JOURNAL)).delete()
            check(!pending(context)) { l(UiR.string.daytess_could_not_finish_restoring) }
            true
        } finally { root.deleteRecursively() }
    }
}
