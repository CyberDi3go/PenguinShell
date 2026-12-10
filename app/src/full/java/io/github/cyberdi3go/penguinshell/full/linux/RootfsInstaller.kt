package io.github.cyberdi3go.penguinshell.full.linux

import java.io.File
import java.io.IOException

/**
 * Instala, reinstala y borra una distro en filesDir/linux/distros/<id>/rootfs (F3).
 * Orden: descarga con tamaño y SHA-256 fijados (se verifica ANTES de extraer) → extracción con las
 * reglas de BackupRules en rootfs.new → bootstrap → renombrar → marca «installed».
 * Si algo falla, no queda nada a medias. [linuxDir] es el común (red, log, distro activa).
 */
class RootfsInstaller(
    baseDir: File,
    private val cacheDir: File,
    private val downloader: SecureDownloader,
    val spec: RootfsSpec.Distro = RootfsSpec.DEBIAN,
    private val url: String = spec.url,
    private val size: Long = spec.sizeBytes,
    private val sha256: String = spec.sha256,
) {
    enum class Phase { DOWNLOAD, VERIFY, EXTRACT, CONFIGURE }

    fun interface Listener { fun onProgress(phase: Phase, percent: Int) }

    val linuxDir = File(baseDir, "linux")
    val store = DistroStore(linuxDir)
    val distroDir = store.dir(spec.id)
    val rootfs = store.rootfs(spec.id)
    private val staging = File(distroDir, "rootfs.new")
    private val marker = store.marker(spec.id)
    private val archive get() = File(cacheDir, "${spec.id}-rootfs.tar.gz")

    @Volatile private var extractor: SafeTarExtractor? = null

    val isInstalled: Boolean get() = store.isInstalled(spec.id)

    fun install(listener: Listener? = null) {
        if (isInstalled) throw IOException("already installed")
        linuxDir.mkdirs(); cacheDir.mkdirs()
        ownerOnly(linuxDir)
        distroDir.mkdirs()
        LinuxUser.clear(distroDir); LinuxUser.clearSetup(distroDir)
        cleanupPartial()
        downloader.cancelled = false
        try {
            var lastPct = -1
            // download() solo deja el fichero si el tamaño y la SHA-256 cuadran: nada se extrae sin verificar.
            downloader.download(url, size, sha256, archive) { done, total ->
                val pct = (done * 100 / total).toInt()
                if (pct != lastPct) { lastPct = pct; listener?.onProgress(Phase.DOWNLOAD, pct) }
            }
            listener?.onProgress(Phase.VERIFY, 100)
            listener?.onProgress(Phase.EXTRACT, 0)
            val ex = SafeTarExtractor()
            extractor = ex
            archive.inputStream().buffered(256 * 1024).use { ex.extract(it, staging.toPath(), backup = false) }
            extractor = null
            listener?.onProgress(Phase.EXTRACT, 100)
            listener?.onProgress(Phase.CONFIGURE, 0)
            Bootstrap.apply(staging, family = spec.family)
            if (!staging.renameTo(rootfs)) throw IOException("cannot move rootfs")
            marker.writeText(sha256 + "\n")
            listener?.onProgress(Phase.CONFIGURE, 100)
        } catch (e: Exception) {
            extractor = null
            cleanupPartial()
            if (!marker.isFile) FileTree.deleteRecursively(rootfs)
            throw e
        } finally {
            archive.delete()
        }
    }

    fun cancel() {
        downloader.cancelled = true
        extractor?.cancelled = true
    }

    fun remove() {
        marker.delete()
        LinuxUser.clear(distroDir); LinuxUser.clearSetup(distroDir)
        FileTree.deleteRecursively(rootfs)
        cleanupPartial()
    }

    private fun cleanupPartial() {
        FileTree.deleteRecursively(staging)
        archive.delete()
        File(cacheDir, archive.name + ".part").delete()
    }

    /** El directorio base de Linux queda en 0700: lo de dentro no es accesible para otras apps. */
    private fun ownerOnly(dir: File) {
        try {
            java.nio.file.Files.setPosixFilePermissions(dir.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"))
        } catch (_: UnsupportedOperationException) {
            dir.setReadable(false, false); dir.setWritable(false, false); dir.setExecutable(false, false)
            dir.setReadable(true, true); dir.setWritable(true, true); dir.setExecutable(true, true)
        }
    }
}
