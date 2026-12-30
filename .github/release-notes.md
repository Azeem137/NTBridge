## NTBridge — Android ARM64

Aplikasi Android natif (**Kotlin + Jetpack Compose + C++20/NDK + Vulkan**) sebagai asas platform keserasian Windows ARM64 tanpa root.

### Muat Turun & Pengesahan
- **Fail:** `NTBridge-arm64-release.apk`
- **Seni bina:** `arm64-v8a` sahaja (dioptimumkan untuk **Xiaomi Pad 6 — Snapdragon 870 / Adreno 650**)
- **Tandatangan:** APK Signature Scheme v3 (sedia dipasang terus / sideload)
- **Penjajaran ELF:** 16 KB page-size aligned
- **SHA-256:** Lihat `NTBridge-arm64-release.apk.sha256` di bahagian Assets.

### Kandungan Utama
- **Enjin Natif C++20 (`libntbridge_core.so`):** Pengurus objek/handle NT, enjin keserasian kernel userspace, pengesah PE32+ ARM64, pengesan format ISO/WIM/ESD/VHDX, enjin memori maya disokong storan dengan pemampatan & had penulisan, serta probe perkakasan/Vulkan sebenar.
- **UI Bahasa Melayu (+ pilihan English):** Tema gelap Liquid Glass & tema cerah, susun atur adaptif tablet (`NavigationRail`), 10 skrin termasuk Pustaka Windows, Pusat Muat Turun HTTPS/TLS, Persekitaran, Penjelajah Perkakasan, Pengurus Memori, Pemacu Maya (`C:`, `D:`, `E:`), Konsol Runtime, dan Tetapan.
- **Prinsip Keselamatan:** Tiada root, tiada cermin tidak rasmi/URL palsu, kunci Windows-pertama sebelum permulaan runtime, dan pemisahan ketat kategori memori.

### Cara Pemasangan
1. Muat turun `NTBridge-arm64-release.apk` di bahagian **Assets** di bawah.
2. Benarkan **Pasang aplikasi tidak diketahui** (Install unknown apps) pada peranti Android ARM64 anda.
3. Pasang APK tersebut.

*Nota:* Binaan ini menggunakan sijil CI sementara. Untuk kemas kini jangka panjang, simpan keystore tetap dalam GitHub Actions Secrets.
