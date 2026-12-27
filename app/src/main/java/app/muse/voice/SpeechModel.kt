package app.muse.voice

import android.content.Context
import org.vosk.Model
import java.io.File

/** Модель лежит внутри APK. Vosk читает её только из обычной папки, поэтому при первом запуске распаковываем. */
object SpeechModel {
    private const val ASSET = "model-ru"

    fun load(context: Context): Model {
        val dir = File(context.filesDir, ASSET)
        val ready = File(context.filesDir, "$ASSET.ready")
        val stamp = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
        if (!ready.exists() || ready.readText() != stamp) {
            ready.delete()
            dir.deleteRecursively()
            copy(context, ASSET, dir)
            ready.writeText(stamp)
        }
        return Model(dir.path)
    }

    private fun copy(context: Context, asset: String, to: File) {
        val children = context.assets.list(asset).orEmpty()
        if (children.isEmpty()) {
            context.assets.open(asset).use { input -> to.outputStream().use { input.copyTo(it) } }
        } else {
            to.mkdirs()
            children.forEach { copy(context, "$asset/$it", File(to, it)) }
        }
    }
}
