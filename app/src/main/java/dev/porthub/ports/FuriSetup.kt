package dev.porthub.ports

import android.app.PendingIntent
import androidx.core.net.toUri
import java.util.zip.ZipInputStream
import kotlinx.coroutines.ensureActive
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dev.porthub.store.GameFiles
import dev.porthub.store.LibraryGame
import dev.porthub.store.Store
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FuriFiles : FileProvider()

/** Keep the pinned runtime and the game data out of PortHub's own APK. */
internal object FuriSetup {
    const val APP = 423230
    const val ID = "furi-mak340"
    const val PACKAGE = "dev.porthub.furi"
    private const val MARKER = "Furi_Data/globalgamemanagers"
    private const val INDEX = "17f5f14e196671170585a5b53a6d40731dbf2ef403cc0caffae7c9796e382475"

    private const val RUNTIME = "59c173c1418aa9b51dfcdd7ba92766c8b7e91ee6a144b6ed73c5163269a5258a"

    fun incompatibility(): String? = when {
        android.os.Build.VERSION.SDK_INT < 29 -> "Furi requires Android 10 or later."
        "arm64-v8a" !in android.os.Build.SUPPORTED_ABIS -> "Furi requires ARM64."
        android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE) != 4096L ->
            "Furi requires 4 KB memory pages."
        else -> null
    }

    internal fun checkPaths(paths: List<String>) {
        require(paths.isNotEmpty() && paths.toSet().size == paths.size && paths.all { path ->
            path.startsWith("Furi_Data/") && path.none { it == '\\' || it.isISOControl() } &&
                path.split('/').none { it.isEmpty() || it == "." || it == ".." }
        }) { "Invalid Furi game paths." }
    }

    internal fun validateIndex(index: File) {
        require(PortBridge.sha256(index) == INDEX) {
            "Expected the complete unmodified Furi Windows Steam build 8943087 (1.7.224s)."
        }
    }

    internal fun validateRuntime(apk: File) {
        check(PortBridge.sha256(apk) == RUNTIME) { "The Furi runtime does not match MAK340 v0.1.2." }
    }

    suspend fun build(ctx: Context, recipe: Recipe, files: List<Pair<File, String>>,
                      builder: EmbedBuilder, progress: (Float?, String) -> Unit): File = withContext(Dispatchers.IO) {
        require(recipe.id == ID && recipe.apk.packageName == PACKAGE && recipe.steamAppIds == listOf(APP))
        validateRuntime(builder.baseApk(recipe))
        checkPaths(files.map { it.second })
        val work = File(ctx.cacheDir, "furi-build").apply { mkdirs() }
        val index = File(work, "index.txt")
        val replacements = mutableMapOf<String, File>()
        try {
            index.bufferedWriter().use { out ->
                files.sortedBy { it.second }.forEachIndexed { i, (file, name) ->
                    ensureActive()
                    if (i % 10 == 0) progress(i.toFloat() / files.size, "Checking Furi files…")
                    out.write(PortBridge.sha256(file) + " " + name + "\n")
                }
            }
            validateIndex(index)
            // Unity looks up resources by package name. Use the template's matching manifest and table
            // together. Keep the upstream classes.dex and add the adapter as classes2.dex.
            val entries = mapOf("AndroidManifest.xml" to "AndroidManifest.xml",
                "resources.arsc" to "resources.arsc", "classes.dex" to "classes2.dex")
            ZipInputStream(ctx.assets.open("furi/template.apk")).use { apk ->
                while (true) {
                    val entry = apk.nextEntry ?: break
                    val dest = entries[entry.name] ?: continue
                    val file = File(work, dest)
                    replacements[dest] = file
                    file.outputStream().use { apk.copyTo(it) }
                }
            }
            check(replacements.size == entries.size) { "Incomplete Furi template." }
            builder.build(recipe, listOf(index to "index.txt"), extraFiles = replacements, progress = progress)
        } finally {
            index.delete()
            replacements.values.forEach { it.delete() }
        }
    }

    fun grant(ctx: Context, launch: Intent, root: File, zip: String?) {
        if (zip != null && !File(root, MARKER).isFile) {
            val uri = zip.toUri()
            require(uri.scheme == "content")
            launch.clipData = ClipData.newRawUri("Furi", uri)
            launch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            launch.putExtra("sourceZip", true)
            return
        }
        val marker = File(root, MARKER)
        if (!marker.isFile) return
        val file = FileProvider.getUriForFile(ctx, ctx.packageName + ".furifiles", marker)
        require(file.pathSegments == listOf("game", "Furi_Data", "globalgamemanagers"))
        val folder = file.buildUpon().path("/game/").build()
        launch.clipData = ClipData.newRawUri("Furi", folder)
        launch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        launch.putExtra("importComplete", PendingIntent.getBroadcast(ctx, APP, Intent(ctx, FuriImported::class.java),
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT))
    }
}

/** Private receipt. Only the signed runner receives this one-shot intent. */
class FuriImported : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        Thread {
            try {
                val game = LibraryGame(Store.STEAM, FuriSetup.APP.toString(), "Furi")
                val files = GameFiles(context)
                val local = files.record(game)?.request?.local == true
                files.markPlaced(game)
                if (local || files.deleteAfterSetup) files.delete(game)
                android.util.Log.i("FuriSetup", "Private import confirmed. Local source = $local")
            } finally {
                result.finish()
            }
        }.start()
    }
}
