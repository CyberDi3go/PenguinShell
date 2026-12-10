package io.github.cyberdi3go.penguinshell.full.linux

/**
 * Rootfs arm64 fijados en el APK (F3). Valores sacados tal cual de `native/DISTROS-SHA256.md` (BUILD).
 * Solo se descargan cuando el usuario lo pide; la SHA-256 se comprueba antes de extraer.
 *
 * Debian: imagen de Docker hecha con debuerreotype, fijada a un commit (excepción heredada: sin GPG).
 * solo Debian. Ubuntu y Fedora salen del APK (quedan en el historial de git, tag stable/).
 */
object RootfsSpec {
 /** Formato del archivo descargado. */
    enum class Format { TAR_GZ }

 /** Familia del alta de primer arranque: gestor de paquetes y grupo de administración. */
    enum class Family(val adminGroup: String, val policyRc: Boolean) {
        APT("sudo", policyRc = true),
    }

    data class Distro(
        val id: String,
        val name: String,
        val version: String,
        val url: String,
        val sizeBytes: Long,
        val sha256: String,
 /** Lista cerrada de hosts HTTPS de esta distro. */
        val allowedHosts: Set<String>,
        val format: Format = Format.TAR_GZ,
        val family: Family = Family.APT,
    )

    const val DEBIAN_VERSION = "13.8"
    const val COMMIT = "657d5664bd8e7d6833fa48225b8110774cc17666"
    const val URL =
        "https://raw.githubusercontent.com/debuerreotype/docker-debian-artifacts/" +
            COMMIT + "/stable/oci/blobs/rootfs.tar.gz"
    const val SIZE_BYTES = 49_770_087L
    const val SHA256 = "63ba5aa70d470a096482f66a07910982a200272b2853a56198a0d1df543c7be2"

 /** Hosts de Debian (se mantiene por compatibilidad). */
    val ALLOWED_HOSTS: Set<String> = setOf("raw.githubusercontent.com")

    val DEBIAN = Distro(
        id = "debian", name = "Debian", version = DEBIAN_VERSION,
        url = URL, sizeBytes = SIZE_BYTES, sha256 = SHA256, allowedHosts = ALLOWED_HOSTS,
    )

 /** Distros instalables en esta versión. */
    val ALL: List<Distro> = listOf(DEBIAN)

    const val DEFAULT_ID = "debian"

    fun byId(id: String?): Distro? = ALL.firstOrNull { it.id == id }

 /** distros que hubo antes. Solo para avisar; nunca se arrancan. */
    val LEGACY: Map<String, String> = mapOf("ubuntu" to "Ubuntu", "fedora" to "Fedora")
}
