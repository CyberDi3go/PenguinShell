package org.nivoshell.penguinshell.full.linux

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
    private val assetsProvider: (() -> android.content.res.AssetManager?)? = null,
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
        if (isInstalled) throw IOException("ya está instalado")
        linuxDir.mkdirs(); cacheDir.mkdirs()
        ownerOnly(linuxDir)
        distroDir.mkdirs()
        LinuxUser.clear(distroDir); LinuxUser.clearSetup(distroDir)
        cleanupPartial()
        downloader.cancelled = false
        try {
            var lastPct = -1
            // download() solo deja el fichero si el tamaño y la SHA-256 cuadran: nada se extrae sin verificar.
            val assets = assetsProvider?.invoke()
            val bundled = assets?.list("")?.contains("debian.tgz") == true
            if (assets != null && !bundled) throw IOException("Falta la imagen de Debian en este APK.")
            val verifiedHash = if (assets != null && bundled) {
                val expected = assets.open("debian.tgz.sha256").bufferedReader().use { it.readText().trim() }
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                assets.openFd("debian.tgz").use { fd ->
                    val total = fd.length
                    if (total <= 0L || cacheDir.usableSpace < (3L shl 30))
                        throw IOException("Debian necesita 3 GiB libres después de instalar la APK.")
                    fd.createInputStream().use { input ->
                        val buf = ByteArray(262144)
                        var done = 0L
                        while (true) {
                            if (downloader.cancelled) throw IOException("cancelled")
                            val n = input.read(buf)
                            if (n < 0) break
                            digest.update(buf, 0, n)
                            done += n
                            val pct = (done * 100 / total).toInt()
                            if (pct != lastPct) { lastPct = pct; listener?.onProgress(Phase.DOWNLOAD, pct) }
                        }
                        if (done != total) throw IOException("Imagen de Debian incompleta")
                    }
                }
                val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                if (actual != expected) throw IOException("El SHA-256 de la imagen de Debian no coincide")
                actual
            } else {
            downloader.download(url, size, sha256, archive) { done, total ->
                val pct = (done * 100 / total).toInt()
                if (pct != lastPct) { lastPct = pct; listener?.onProgress(Phase.DOWNLOAD, pct) }
            }
            sha256
            }
            listener?.onProgress(Phase.VERIFY, 100)
            listener?.onProgress(Phase.EXTRACT, 0)
            val ex = SafeTarExtractor()
            extractor = ex
            if (downloader.cancelled) throw IOException("cancelled")
            val source = if (bundled && assets != null) assets.open("debian.tgz", android.content.res.AssetManager.ACCESS_STREAMING)
                         else archive.inputStream()
            source.buffered(256 * 1024).use { ex.extract(it, staging.toPath(), backup = false) }
            extractor = null
            listener?.onProgress(Phase.EXTRACT, 100)
            listener?.onProgress(Phase.CONFIGURE, 0)
            Bootstrap.apply(staging, family = spec.family)
            if (bundled) {
                val id = File(staging, "etc/machine-id")
                if (java.nio.file.Files.exists(id.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                    throw IOException("La identidad del equipo se tiene que crear en el móvil")
                id.writeText(java.util.UUID.randomUUID().toString().replace("-", "") + "\n")
            }
            if (!staging.renameTo(rootfs)) throw IOException("no se puede mover el sistema de ficheros")
            marker.writeText(verifiedHash + "\n")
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
        detachForRemoval()
        LinuxUser.clear(distroDir); LinuxUser.clearSetup(distroDir)
        FileTree.deleteRecursively(rootfs)
        cleanupPartial()
    }

    /**
     * Aparta el sistema de una vez, antes de borrarlo. Si Android cierra la app a mitad del borrado,
     * [DistroStore.heal] no puede tomar los restos por un Debian completo.
     */
    internal fun detachForRemoval() {
        cleanupPartial()
        rootfs.renameTo(staging)
        marker.delete()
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
