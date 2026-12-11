package io.github.nike442.despotifuck.ui.theme

import android.graphics.Bitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The cover's main colours, most telling first (vibrant, dark vibrant, dominant, muted, dark muted), with empty
 * ones and repeats dropped. Worked out off the main thread.
 */
suspend fun coverSwatches(bitmap: Bitmap): List<Int> = withContext(Dispatchers.Default) {
    val p = Palette.from(bitmap).maximumColorCount(16).generate()
    listOfNotNull(p.vibrantSwatch, p.darkVibrantSwatch, p.dominantSwatch, p.mutedSwatch, p.darkMutedSwatch)
        .map { it.rgb }
        .distinct()
}
