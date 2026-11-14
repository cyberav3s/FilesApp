package com.cyberav3s.core.model

enum class ArchiveFormat(val label: String, val extension: String, val canCreate: Boolean) {
    Zip("ZIP", "zip", true),
    SevenZ("7z", "7z", true),
    Rar("RAR", "rar", false),
    Tar("TAR", "tar", true),
    TarGz("GZ", "tar.gz", true),
    TarBz2("BZ2", "tar.bz2", true),
    TarXz("XZ", "tar.xz", true),
    TarZst("ZST", "tar.zst", false),
    TarLz4("LZ4", "tar.lz4", false),
    TarLzma("LZMA", "tar.lzma", false),
    TarLz("LZ", "tar.lz", false),
    TarZ("Z", "tar.Z", false),
    Gz("GZ", "gz", true),
    Bz2("BZ2", "bz2", true),
    Xz("XZ", "xz", true),
    Zst("ZST", "zst", false),
    Lz4("LZ4", "lz4", false),
    Lzma("LZMA", "lzma", false),
    Lz("LZ", "lz", false),
    CompressZ("Z", "Z", false),
    Iso("ISO", "iso", false),
    Img("IMG", "img", false),
    Dmg("DMG", "dmg", false),
    Udf("UDF", "udf", false),
    Wim("WIM", "wim", false),
    Cab("CAB", "cab", false),
    Arj("ARJ", "arj", false),
    Lzh("LZH", "lzh", false),
    Cpio("CPIO", "cpio", false),
    Rpm("RPM", "rpm", false),
    Deb("DEB", "deb", false),
    Xar("XAR", "xar", false),
    Vhd("VHD", "vhd", false);

    val singleFile: Boolean get() = this in SINGLE

    val isTar: Boolean get() = this in TARS

    val native: Boolean get() = this in NATIVE

    companion object {
        private val SINGLE = setOf(Gz, Bz2, Xz, Zst, Lz4, Lzma, Lz, CompressZ)
        private val TARS = setOf(Tar, TarGz, TarBz2, TarXz, TarZst, TarLz4, TarLzma, TarLz, TarZ)
        private val NATIVE = setOf(Img, Dmg, Udf, Wim, Cab, Arj, Lzh, Cpio, Rpm, Deb, Xar, Vhd)

        fun forName(name: String): ArchiveFormat? {
            val n = name.lowercase()
            return when {
                n.endsWith(".tar.gz") || n.endsWith(".tgz") -> TarGz
                n.endsWith(".tar.bz2") || n.endsWith(".tbz2") || n.endsWith(".tbz") -> TarBz2
                n.endsWith(".tar.xz") || n.endsWith(".txz") -> TarXz
                n.endsWith(".tar.zst") || n.endsWith(".tzst") -> TarZst
                n.endsWith(".tar.lz4") -> TarLz4
                n.endsWith(".tar.lzma") || n.endsWith(".tlz") -> TarLzma
                n.endsWith(".tar.lz") -> TarLz
                n.endsWith(".tar.z") || n.endsWith(".taz") -> TarZ
                n.endsWith(".tar") -> Tar
                n.endsWith(".zip") || n.endsWith(".zipx") || n.endsWith(".jar") || n.endsWith(".war") || n.endsWith(".ear") || n.endsWith(".aar") || n.endsWith(".apk") -> Zip
                Regex(".*\\.z\\d{2}").matches(n) -> Zip
                Regex(".*\\.r\\d{2}").matches(n) -> Rar
                n.endsWith(".7z") -> SevenZ
                n.endsWith(".rar") -> Rar
                n.endsWith(".gz") -> Gz
                n.endsWith(".bz2") -> Bz2
                n.endsWith(".xz") -> Xz
                n.endsWith(".zst") -> Zst
                n.endsWith(".lz4") -> Lz4
                n.endsWith(".lzma") -> Lzma
                n.endsWith(".lz") -> Lz
                n.endsWith(".z") -> CompressZ
                n.endsWith(".iso") -> Iso
                n.endsWith(".img") -> Img
                n.endsWith(".dmg") -> Dmg
                n.endsWith(".udf") -> Udf
                n.endsWith(".wim") -> Wim
                n.endsWith(".cab") -> Cab
                n.endsWith(".arj") -> Arj
                n.endsWith(".lzh") || n.endsWith(".lha") -> Lzh
                n.endsWith(".cpio") -> Cpio
                n.endsWith(".rpm") -> Rpm
                n.endsWith(".deb") -> Deb
                n.endsWith(".xar") -> Xar
                n.endsWith(".vhd") -> Vhd
                else -> null
            }
        }
    }
}

enum class CompressionLevel { Fast, Normal, Maximum }

enum class ZipMethod { Deflate, Store }
enum class ZipEncryption { Aes256, ZipCrypto }

enum class SevenZipMethod(val label: String) { Lzma2("LZMA2"), Lzma("LZMA"), Bzip2("BZip2"), Deflate("Deflate") }

data class ArchiveOptions(
    val zipMethod: ZipMethod = ZipMethod.Deflate,
    val zipEncryption: ZipEncryption = ZipEncryption.Aes256,
    val sevenZMethod: SevenZipMethod = SevenZipMethod.Lzma2,
    val solid: Boolean = false,
    val encryptNames: Boolean = false,
    val preservePermissions: Boolean = true,
    val followSymlinks: Boolean = false,
    val keepOriginal: Boolean = true,
    val numericLevel: Int? = null,
    val xzExtreme: Boolean = false,
)

enum class ConflictDecision { Skip, Replace, KeepBoth }
