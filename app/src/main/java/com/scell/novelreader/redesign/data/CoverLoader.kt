package com.scell.novelreader.redesign.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File

/**
 * A novel's cover picture: the same file choice as MainActivity.loadNovelCoverBytes (cover / folder / front /
 * poster ... then the first picture by name), decoded at a size that suits a library card.
 */
class CoverLoader(private val novelRoot: File, private val maxSide: Int = 480) {
    private val cache = object : LruCache<String, Bitmap>(24) {}
    private val none = HashSet<String>()

    fun cached(novel: String): Bitmap? = cache.get(novel)
    fun knownMissing(novel: String): Boolean = novel in none

    /** Blocking: call from a background thread. Null when the novel has no picture. */
    fun load(novel: String): Bitmap? {
        cache.get(novel)?.let { return it }
        val file = pick(File(novelRoot, File(novel).name)) ?: run { none.add(novel); return null }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) { none.add(novel); return null }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide && bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        if (bmp == null) { none.add(novel); return null }
        cache.put(novel, bmp)
        return bmp
    }

    private fun pick(dir: File): File? {
        if (!dir.isDirectory) return null
        val exts = setOf("jpg", "jpeg", "png", "webp")
        val images = dir.listFiles { f -> f.isFile && f.extension.lowercase() in exts } ?: return null
        if (images.isEmpty()) return null
        val preferred = listOf("cover", "folder", "front", "poster", "thumbnail", "thumb", "art", "image")
        return preferred.firstNotNullOfOrNull { n -> images.firstOrNull { it.nameWithoutExtension.equals(n, ignoreCase = true) } }
            ?: images.sortedBy { it.name.lowercase() }.first()
    }
}
