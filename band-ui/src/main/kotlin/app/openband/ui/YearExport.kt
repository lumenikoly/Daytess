package app.openband.ui

import android.content.*
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun yearPng(context: Context, layer: GraphicsLayer, year: Int, page: Int): File {
    val bitmap = layer.toImageBitmap().asAndroidBitmap()
    return withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "images").apply { check(isDirectory || mkdirs()) }
        val file = File(directory, "daytess_${year}_${page}_story_${System.currentTimeMillis()}.png")
        try {
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            file
        } catch (failure: Exception) { file.delete(); throw failure }
    }
}

internal fun shareYearPng(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.screenshot_provider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("Daytess", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, l(R.string.daytess_share_year_recap)))
}

/** Publishes only a complete image and removes an unfinished MediaStore item on failure. */
internal suspend fun saveYearPng(context: Context, file: File) = withContext(Dispatchers.IO) {
    check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Daytess")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        checkNotNull(resolver.openOutputStream(uri)).use { output -> file.inputStream().use { it.copyTo(output) } }
        check(resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) > 0)
    } catch (failure: Exception) { resolver.delete(uri, null, null); throw failure }
}

internal suspend fun saveYearDocument(context: Context, file: File, uri: Uri) = withContext(Dispatchers.IO) {
    checkNotNull(context.contentResolver.openOutputStream(uri)).use { output -> file.inputStream().use { it.copyTo(output) } }
}
