package app.otrplayer.data

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Copies the bundled catalog to [directory], because SQLite cannot open a file inside the app
 * package. The file name contains a hash of the content, so a new catalog never mixes with an old
 * one, and it appears under that name only once it is complete.
 */
class CatalogInstaller(
    private val directory: File,
    private val contentHash: String,
    private val source: () -> InputStream,
) {
    fun install(): File {
        val target = File(directory, "$PREFIX${contentHash.take(16)}.db")
        if (!target.exists()) {
            directory.mkdirs()
            val partial = File(directory, "$PREFIX.partial")
            FileOutputStream(partial).use { output ->
                source().use { it.copyTo(output, 1 shl 16) }
                output.fd.sync()
            }
            check(partial.renameTo(target)) { "Could not install the catalog" }
        }
        directory.listFiles { file -> file.name.startsWith(PREFIX) && file != target }?.forEach(File::delete)
        return target
    }

    private companion object {
        const val PREFIX = "catalog-"
    }
}
