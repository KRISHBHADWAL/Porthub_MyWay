package dev.porthub.ports

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class DishonoredFiles : FileProvider()

internal object DishonoredSetup {
    const val APP = 205100
    const val ID = "dishonored-karasuchan"
    const val PACKAGE = "dev.porthub.dishonored"
    private const val RUNTIME = "d7572b4aedccf4508aaba9bafef14d3f5fa9e2b9a0837ada95e72bf0703909c8"

    // The system driver on the Thor renders the river and HUD as magenta noise.
    internal fun usesTurnip(gpu: String?) =
        gpu != null && Regex("""(?i)\badreno(?:\s*\(tm\))?\s*740\b""").containsMatchIn(gpu)

    private val turnip = ResolvedApk(
        "https://github.com/K11MCH1/AdrenoToolsDrivers/releases/download/v26.0.0-rc07/Turnip_v26.0.0_R7.zip",
        "turnip-r7.driver", "26.0.0 R7",
        "e6e10ef71c31b6117ba5163f48a873b7d32e66a687e8c2d06c407cc740d97387",
    )

    private fun archive(ctx: Context) = File(ctx.filesDir, "dishonored/game.zip")

    private fun source(ctx: Context, zip: String?) = if (zip != null) {
        require(zip.none { it.isISOControl() })
        zip.toUri().also { require(it.scheme == "content" && !it.authority.isNullOrBlank()) }
    } else FileProvider.getUriForFile(ctx, ctx.packageName + ".dishonored", archive(ctx))

    fun grant(ctx: Context, launch: Intent, zip: String?) {
        launch.clipData = ClipData.newRawUri("Dishonored", source(ctx, zip))
        launch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    internal fun checkArchive(missing: List<String>) {
        require(missing.isEmpty()) { "Select the complete Windows DX9 installation. Missing " + missing.joinToString() }
    }

    internal fun validateRuntime(apk: File) {
        check(PortBridge.sha256(apk) == RUNTIME) { "Unexpected Dishonored release. Expected v0.1.13." }
    }

    suspend fun build(ctx: Context, recipe: Recipe, plan: DataPlacer.Plan?, bytes: Long, root: String, zip: String?,
                      gpu: String?, installer: ApkInstaller, builder: EmbedBuilder, progress: (Float?, String) -> Unit): File = withContext(Dispatchers.IO) {
        require(recipe.id == ID && recipe.apk.packageName == PACKAGE && recipe.steamAppIds == listOf(APP))
        validateRuntime(builder.baseApk(recipe))
        if (zip == null) {
            requireNotNull(plan)
            val target = archive(ctx)
            target.parentFile!!.mkdirs()
            check(target.parentFile!!.usableSpace > plan.totalBytes + (200L shl 20)) { "Free space for the Dishonored ZIP first." }
            DataPlacer.writeZip(plan, target) { n ->
                ensureActive()
                progress(n.toFloat() / plan.totalBytes.coerceAtLeast(1), "Preparing Dishonored…")
            }
        }
        val work = File(ctx.cacheDir, "dishonored-build").apply { mkdirs() }
        val link = File(work, "source.txt")
        val replacements = mutableMapOf<String, File>()
        try {
            require(root.none { it.isISOControl() })
            link.writeText(source(ctx, zip).toString() + "\n" + bytes + "\n" + java.util.UUID.randomUUID() + "\n" + root)
            val entries = mapOf("AndroidManifest.xml" to "AndroidManifest.xml", "classes.dex" to "classes3.dex")
            ZipInputStream(ctx.assets.open("dishonored/template.apk")).use { apk ->
                while (true) {
                    val entry = apk.nextEntry ?: break
                    val dest = entries[entry.name] ?: continue
                    val file = File(work, dest)
                    replacements[dest] = file
                    file.outputStream().use { apk.copyTo(it) }
                }
            }
            check(replacements.size == entries.size) { "Incomplete Dishonored template." }
            if (usesTurnip(gpu)) {
                val driver = File(work, "libvulkan_turnip.so")
                replacements["lib/arm64-v8a/libvulkan_turnip.so"] = driver
                val download = installer.download(turnip, work) { progress(it, "Preparing Mesa Turnip for Adreno 740…") }
                try {
                    java.util.zip.ZipFile(download).use { zipFile ->
                        val lib = requireNotNull(zipFile.getEntry("vulkan.ad07xx.so"))
                        zipFile.getInputStream(lib).use { input -> driver.outputStream().use { input.copyTo(it) } }
                    }
                } finally {
                    download.delete()
                }
            }
            builder.build(recipe, listOf(link to "source.txt"), extraFiles = replacements, progress = progress)
        } finally {
            link.delete()
            replacements.values.forEach { it.delete() }
        }
    }
}
