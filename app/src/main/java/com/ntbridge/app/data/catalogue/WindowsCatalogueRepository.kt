package com.ntbridge.app.data.catalogue

import com.ntbridge.app.data.model.CpuArch
import com.ntbridge.app.data.model.DownloadSourceStatus
import com.ntbridge.app.data.model.NTBridgeCompatStatus
import com.ntbridge.app.data.model.WindowsCatalogueItem

/**
 * Multi-version Windows catalogue.
 * Strict honesty policy: displaying an entry does NOT mean it is downloadable.
 * Zero invented URLs, zero unauthorized mirrors, zero fake hashes or sizes.
 */
class WindowsCatalogueRepository {

    private val items: List<WindowsCatalogueItem> by lazy { buildCatalogue() }

    fun getAll(): List<WindowsCatalogueItem> = items

    fun getGenerations(): List<String> = items.map { it.generation }.distinct()

    fun getEditions(generation: String? = null): List<String> =
        (if (generation.isNullOrBlank()) items else items.filter { it.generation == generation })
            .map { it.edition }
            .distinct()

    fun findById(id: String): WindowsCatalogueItem? = items.firstOrNull { it.id == id }

    private fun buildCatalogue(): List<WindowsCatalogueItem> {
        val list = mutableListOf<WindowsCatalogueItem>()
        val langsModern = listOf("en-US", "ms-MY", "en-GB", "zh-CN", "ja-JP")
        val langsLegacy = listOf("en-US", "en-GB")

        // Windows 11 (24H2) — prioritizes ARM64 for Xiaomi Pad 6
        listOf("Home", "Pro", "Enterprise", "Education", "IoT Enterprise").forEach { ed ->
            list += WindowsCatalogueItem(
                id = "win11-${slug(ed)}-arm64",
                generation = "Windows 11",
                edition = ed,
                release = "24H2",
                buildNumber = "26100",
                architecture = CpuArch.ARM64,
                supportedLanguages = langsModern,
                fileFormat = "ISO / ESD",
                verifiedSizeLabel = "Belum disahkan dalam aplikasi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = DownloadSourceStatus.REQUIRES_OFFICIAL_ENDPOINT,
                supportLifecycle = "Disokong (Saluran Umum)",
                compatibility = NTBridgeCompatStatus.PRIMARY_ARM64_TARGET,
                notesMs = "Keutamaan utama untuk Xiaomi Pad 6 (Snapdragon 870 ARM64). Muat turun dalam aplikasi memerlukan pautan HTTPS rasmi Microsoft yang dibenarkan.",
                notesEn = "Primary target for Xiaomi Pad 6 (Snapdragon 870 ARM64). In-app download requires an authorized official Microsoft HTTPS distribution endpoint."
            )
            list += WindowsCatalogueItem(
                id = "win11-${slug(ed)}-x64",
                generation = "Windows 11",
                edition = ed,
                release = "24H2",
                buildNumber = "26100",
                architecture = CpuArch.X64,
                supportedLanguages = langsModern,
                fileFormat = "ISO / ESD",
                verifiedSizeLabel = "Belum disahkan dalam aplikasi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = DownloadSourceStatus.REQUIRES_OFFICIAL_ENDPOINT,
                supportLifecycle = "Disokong (Saluran Umum)",
                compatibility = NTBridgeCompatStatus.TRANSLATION_REQUIRED,
                notesMs = "Binaan x64 tidak boleh dilaksanakan secara natif pada CPU ARM64 tanpa lapisan terjemahan.",
                notesEn = "x64 builds cannot execute natively on ARM64 CPUs without a translation layer."
            )
        }

        // Windows 10 (22H2)
        listOf("Home", "Pro", "Enterprise", "Education", "IoT Enterprise").forEach { ed ->
            list += WindowsCatalogueItem(
                id = "win10-${slug(ed)}-arm64",
                generation = "Windows 10",
                edition = ed,
                release = "22H2",
                buildNumber = "19045",
                architecture = CpuArch.ARM64,
                supportedLanguages = langsModern,
                fileFormat = "ISO / ESD",
                verifiedSizeLabel = "Belum disahkan dalam aplikasi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = DownloadSourceStatus.REQUIRES_OFFICIAL_ENDPOINT,
                supportLifecycle = "ESU / IoT LTSC",
                compatibility = NTBridgeCompatStatus.COMPAT_RUNTIME_EXPERIMENTAL,
                notesMs = "Sasaran keserasian ARM64 sekunder. Tidak tersedia tanpa saluran pengedaran rasmi.",
                notesEn = "Secondary ARM64 compatibility target. Unavailable without an authorized distribution channel."
            )
            list += WindowsCatalogueItem(
                id = "win10-${slug(ed)}-x64",
                generation = "Windows 10",
                edition = ed,
                release = "22H2",
                buildNumber = "19045",
                architecture = CpuArch.X64,
                supportedLanguages = langsModern,
                fileFormat = "ISO",
                verifiedSizeLabel = "Belum disahkan dalam aplikasi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = DownloadSourceStatus.REQUIRES_OFFICIAL_ENDPOINT,
                supportLifecycle = "ESU / IoT LTSC",
                compatibility = NTBridgeCompatStatus.TRANSLATION_REQUIRED,
                notesMs = "Memerlukan terjemahan x64 — bukan natif ARM64.",
                notesEn = "Requires x64 translation — not native ARM64."
            )
            if (ed != "IoT Enterprise") {
                list += WindowsCatalogueItem(
                    id = "win10-${slug(ed)}-x86",
                    generation = "Windows 10",
                    edition = ed,
                    release = "22H2",
                    buildNumber = "19045",
                    architecture = CpuArch.X86,
                    supportedLanguages = langsLegacy,
                    fileFormat = "ISO",
                    verifiedSizeLabel = "Belum disahkan dalam aplikasi",
                    expectedSha256 = null,
                    officialHttpsUrl = null,
                    sourceStatus = DownloadSourceStatus.REQUIRES_OFFICIAL_ENDPOINT,
                    supportLifecycle = "ESU",
                    compatibility = NTBridgeCompatStatus.TRANSLATION_REQUIRED,
                    notesMs = "Binaan x86 32-bit sahaja — bukan ARM64 natif.",
                    notesEn = "32-bit x86 only — not native ARM64."
                )
            }
        }

        // Windows 8.1
        listOf("Standard", "Pro", "Enterprise").forEach { ed ->
            list += WindowsCatalogueItem(
                id = "win81-${slug(ed)}-x64",
                generation = "Windows 8.1",
                edition = ed,
                release = "Update 3",
                buildNumber = "9600",
                architecture = CpuArch.X64,
                supportedLanguages = langsLegacy,
                fileFormat = "ISO",
                verifiedSizeLabel = "Tiada data rasmi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = DownloadSourceStatus.RETIRED_UNAVAILABLE,
                supportLifecycle = "Tamat sokongan (2023)",
                compatibility = NTBridgeCompatStatus.UNSUPPORTED,
                notesMs = "Tamat sokongan. Bukan binaan ARM64 desktop.",
                notesEn = "End of support. Not an ARM64 desktop build."
            )
        }
        list += WindowsCatalogueItem(
            id = "win81-rt-arm32",
            generation = "Windows 8.1",
            edition = "Standard",
            release = "RT 8.1",
            buildNumber = "9600",
            architecture = CpuArch.ARM32,
            supportedLanguages = langsLegacy,
            fileFormat = "WIM",
            verifiedSizeLabel = "Tiada data rasmi",
            expectedSha256 = null,
            officialHttpsUrl = null,
            sourceStatus = DownloadSourceStatus.RETIRED_UNAVAILABLE,
            supportLifecycle = "Tamat sokongan (2023)",
            compatibility = NTBridgeCompatStatus.UNSUPPORTED,
            notesMs = "ARM32 (AArch32) bukan ARM64 natif dan tidak mempunyai saluran muat turun awam rasmi.",
            notesEn = "ARM32 (AArch32) is not native ARM64 and has no public official download channel."
        )

        // Windows 8
        listOf("Standard", "Pro", "Enterprise").forEach { ed ->
            list += WindowsCatalogueItem(
                id = "win8-${slug(ed)}-x64",
                generation = "Windows 8",
                edition = ed,
                release = "RTM",
                buildNumber = "9200",
                architecture = CpuArch.X64,
                supportedLanguages = langsLegacy,
                fileFormat = "ISO",
                verifiedSizeLabel = "Tiada data rasmi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = DownloadSourceStatus.RETIRED_UNAVAILABLE,
                supportLifecycle = "Tamat sokongan (2016)",
                compatibility = NTBridgeCompatStatus.UNSUPPORTED,
                notesMs = "Tamat sokongan. Arkib x64 sahaja.",
                notesEn = "End of support. x64 only."
            )
        }

        // Windows 7
        listOf("Starter", "Home Basic", "Home Premium", "Professional", "Ultimate", "Enterprise").forEach { ed ->
            val arch = if (ed == "Starter") CpuArch.X86 else CpuArch.X64
            list += WindowsCatalogueItem(
                id = "win7-${slug(ed)}-${arch.name.lowercase()}",
                generation = "Windows 7",
                edition = ed,
                release = "SP1",
                buildNumber = "7601",
                architecture = arch,
                supportedLanguages = langsLegacy,
                fileFormat = "ISO",
                verifiedSizeLabel = "Tiada data rasmi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = DownloadSourceStatus.RETIRED_UNAVAILABLE,
                supportLifecycle = "Tamat sokongan (2020)",
                compatibility = NTBridgeCompatStatus.UNSUPPORTED,
                notesMs = "Windows 7 hanya dikeluarkan untuk x86/x64, bukan ARM64 natif.",
                notesEn = "Windows 7 was released only for x86/x64, not native ARM64."
            )
        }

        // Windows Vista
        listOf("Home Basic", "Home Premium", "Business", "Ultimate").forEach { ed ->
            list += WindowsCatalogueItem(
                id = "vista-${slug(ed)}-x64",
                generation = "Windows Vista",
                edition = ed,
                release = "SP2",
                buildNumber = "6002",
                architecture = CpuArch.X64,
                supportedLanguages = langsLegacy,
                fileFormat = "ISO",
                verifiedSizeLabel = "Tiada data rasmi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = DownloadSourceStatus.RETIRED_UNAVAILABLE,
                supportLifecycle = "Tamat sokongan (2017)",
                compatibility = NTBridgeCompatStatus.UNSUPPORTED,
                notesMs = "Tiada binaan ARM64 atau muat turun awam rasmi.",
                notesEn = "No ARM64 build or public official download."
            )
        }

        // Windows XP
        listOf(
            "Home Edition" to CpuArch.X86,
            "Professional" to CpuArch.X86,
            "Professional x64 Edition" to CpuArch.X64,
        ).forEach { (ed, arch) ->
            list += WindowsCatalogueItem(
                id = "xp-${slug(ed)}",
                generation = "Windows XP",
                edition = ed,
                release = if (arch == CpuArch.X64) "SP2" else "SP3",
                buildNumber = if (arch == CpuArch.X64) "3790" else "2600",
                architecture = arch,
                supportedLanguages = langsLegacy,
                fileFormat = "ISO",
                verifiedSizeLabel = "Tiada data rasmi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = DownloadSourceStatus.RETIRED_UNAVAILABLE,
                supportLifecycle = "Tamat sokongan (2014)",
                compatibility = NTBridgeCompatStatus.UNSUPPORTED,
                notesMs = "x86/x64 legasi sahaja; tidak disokong sebagai pelaksanaan ARM64 natif.",
                notesEn = "Legacy x86/x64 only; unsupported for native ARM64 execution."
            )
        }

        // Windows Server
        listOf(
            Triple("Windows Server 2025", "24H2", "26100"),
            Triple("Windows Server 2022", "21H2", "20348"),
            Triple("Windows Server 2019", "1809", "17763"),
            Triple("Windows Server 2016", "1607", "14393"),
            Triple("Windows Server 2012 R2", "R2", "9600"),
        ).forEach { (name, rel, build) ->
            list += WindowsCatalogueItem(
                id = slug(name) + "-x64",
                generation = "Windows Server",
                edition = name,
                release = rel,
                buildNumber = build,
                architecture = CpuArch.X64,
                supportedLanguages = langsLegacy,
                fileFormat = "ISO / VHDX",
                verifiedSizeLabel = "Belum disahkan dalam aplikasi",
                expectedSha256 = null,
                officialHttpsUrl = null,
                sourceStatus = if (build == "9600") DownloadSourceStatus.RETIRED_UNAVAILABLE else DownloadSourceStatus.REQUIRES_OFFICIAL_ENDPOINT,
                supportLifecycle = if (build == "9600") "Tamat sokongan" else "Sokongan Pelayan Microsoft",
                compatibility = if (build == "9600") NTBridgeCompatStatus.UNSUPPORTED else NTBridgeCompatStatus.TRANSLATION_REQUIRED,
                notesMs = "Imej pelayan x64 memerlukan saluran rasmi Evaluation/VLSC dan terjemahan seni bina.",
                notesEn = "x64 server image requires an authorized Evaluation/VLSC channel and architecture translation."
            )
        }

        return list
    }

    private fun slug(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
}
