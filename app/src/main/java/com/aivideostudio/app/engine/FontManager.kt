package com.aivideostudio.app.engine

import android.content.Context
import java.io.File

/** Copies bundled viral fonts out of assets so FFmpeg/libass can read them from disk. */
object FontManager {

    @Volatile private var ready = false

    fun fontsDir(context: Context): File {
        val dir = File(context.filesDir, "fonts")
        if (!ready) {
            synchronized(this) {
                if (!ready) {
                    dir.mkdirs()
                    val assets = context.assets.list("fonts") ?: emptyArray()
                    for (name in assets) {
                        val target = File(dir, name)
                        if (!target.exists() || target.length() == 0L) {
                            context.assets.open("fonts/$name").use { input ->
                                target.outputStream().use { input.copyTo(it) }
                            }
                        }
                    }
                    ready = true
                }
            }
        }
        return dir
    }

    fun fontFile(context: Context, assetName: String?): String? {
        if (assetName == null) return null
        return File(fontsDir(context), assetName).absolutePath
    }
}
