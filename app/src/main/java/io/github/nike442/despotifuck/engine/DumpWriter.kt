package io.github.nike442.despotifuck.engine

import android.content.Context
import java.io.File

/**
 * Saves raw API answers from an API trace into the app's own external folder
 * (/sdcard/Android/data/io.github.nike442.despotifuck/files/dumps), where `adb pull` can fetch them.
 * They can contain account data: they never go into git.
 */
object DumpWriter {
    private val UNSAFE = Regex("[^A-Za-z0-9._-]")

    fun safeName(name: String): String =
        name.replace(UNSAFE, "_").trimStart('.', '_').take(60).ifEmpty { "dump" }

    private fun dir(context: Context): File? = context.getExternalFilesDir("dumps")

    fun write(context: Context, name: String, body: String): File? =
        dir(context)?.let { File(it, safeName(name) + ".json").apply { writeText(body) } }

    /** Returns how many files were deleted. */
    fun clear(context: Context): Int = dir(context)?.listFiles()?.count { it.delete() } ?: 0
}
