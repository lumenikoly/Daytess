package app.daytess.android

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import app.daytess.ui.DaytessStrings

/** Initializes text resources for direct activity launches and background backup work too. */
class DaytessResourcesProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        context?.let { appContext ->
            DaytessStrings.initialize(appContext)
            // Providers run before Application.onCreate. Post until preferences, device manager
            // and WorkManager initialization are ready; UPDATE preserves the persisted cadence.
            android.os.Handler(android.os.Looper.getMainLooper()).post { DaytessAutoSync.schedule(appContext) }
        }
        return true
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
