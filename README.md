# NTBridge — Native Windows ARM64 Compatibility & Hardware Integration Platform

NTBridge ialah aplikasi Android natif (**Kotlin + Jetpack Compose + C++20/NDK/CMake + Vulkan**) yang direka sebagai asas persekitaran keserasian Windows ARM64 **tanpa root** dan **tanpa emulasi CPU untuk binari ARM64 yang disokong**.

Peranti rujukan utama: **Xiaomi Pad 6 (Snapdragon 870 / Adreno 650 / ARM64)**.  
Bahasa lalai UI: **Bahasa Melayu** (dengan pilihan **English** dalam Tetapan).

## Seni Bina Modular

```
NTBridge/
├── app/src/main/cpp/               # Enjin Natif C++20 (libntbridge_core.so)
│   ├── include/ntbridge/
│   │   ├── nt_status.hpp           # Kod NTSTATUS & helper
│   │   ├── object_manager.hpp      # Pengurus objek & handle NT (Event/Mutex/Semaphore/Timer)
│   │   ├── kernel_engine.hpp       # Penghantaran syscall, proses, benang, TLS, registri & VFS
│   │   ├── pe_loader.hpp           # Pengesah & penghurai PE32+ ARM64 natif
│   │   ├── image_inspector.hpp     # Pengesah struktur ISO 9660 / UDF / WIM / ESD / VHDX
│   │   ├── vmem_engine.hpp         # Enjin Memori Maya Disokong Storan + pemampatan + had tulis
│   │   ├── hardware_probe.hpp      # Pengesanan CPU/RAM/Vulkan (dlopen) & /dev/kvm tanpa root
│   │   ├── graphics_bridge.hpp     # Penilaian jambatan grafik Vulkan / DXVK / vkd3d-proton
│   │   └── logger.hpp              # Log berstruktur thread-safe (ring buffer)
│   ├── src/                        # Implementasi modular C++20 + jni_bridge.cpp
│   └── tests/                      # Ujian unit C++20 (CTest)
└── app/src/main/java/com/ntbridge/app/
    ├── core/                       # NativeBridge (JNI), AppContainer (DI ringan), Strings (BM/EN)
    ├── data/
    │   ├── catalogue/              # Katalog penuh Win 11/10/8.1/8/7/Vista/XP/Server (jujur, tiada URL palsu)
    │   ├── download/               # DownloadEngine HTTPS/TLS sahaja, Range pause/resume, SHA-256
    │   ├── hardware/               # HardwareBridgeEngine (API Android sebenar + JNI)
    │   ├── memory/                 # VirtualMemoryRepository (kategori memori dipisahkan)
    │   ├── drive/                  # VirtualDriveManager (C:, D:, E: peribadi aplikasi)
    │   ├── runtime/                # RuntimeController (kunci Windows-pertama + matriks keserasian)
    │   └── settings/               # SettingsRepository (SharedPreferences)
    └── ui/                         # Jetpack Compose Material 3 (tema gelap Liquid Glass + cerah)
```

## Prinsip Kejujuran Teknikal & Keselamatan

1. **Tiada root / Magisk / Shizuku / ubah suai kernel:** Berjalan sepenuhnya dalam kotak pasir Android.
2. **Tiada emulasi CPU untuk ARM64:** Pengesah PE32+ membezakan binari `ARM64 (0xAA64)` daripada `x86/x64` secara tegas.
3. **Kunci Windows-Pertama:** Runtime kekal dikunci sehingga imej rasmi dimuat turun dan disahkan SHA-256 di dalam aplikasi. Tiada pelayar luaran atau import ISO manual.
4. **Tiada URL palsu atau cetak rompak:** Item katalog yang belum mempunyai saluran HTTPS rasmi Microsoft ditandakan *Tidak tersedia*.
5. **Storan bukan RAM Fizikal:** Pengurus Memori memisahkan RAM Fizikal, Memori Runtime, Termampat, Disokong Storan (paging), dan Ruang Alamat Maya.
6. **Saiz APK Minimum:** Penapis ABI `arm64-v8a` sahaja, R8 `fullMode`, `isShrinkResources = true`, simbol natif ditanggalkan dalam binaan `release`, tiada kebergantungan rangkaian/DI berat (menggunakan `HttpsURLConnection` terbina dalam dan DI manual), dan DXVK/vkd3d-proton tidak digabungkan dalam APK asas.
7. **Had Android W^X & VM:** Pelaksanaan terus fail PE yang dimuat turun tertakluk kepada polisi SELinux/W^X Android 10+; KVM tidak tersedia tanpa root pada perisian tegar runcit Snapdragon 870.

## Ujian & Pembinaan

### 1. Ujian Unit Enjin Natif C++20 (Hos Linux)
```bash
cmake -S app/src/main/cpp -B build/native-host -G Ninja -DNTBRIDGE_BUILD_TESTS=ON
cmake --build build/native-host
ctest --test-dir build/native-host --output-on-failure
```

### 2. Binaan Android APK (ARM64)
Buka projek dalam Android Studio (dengan NDK 26/27 & CMake 3.22.1 dipasang melalui SDK Manager) atau jalankan:
```bash
gradle :app:assembleRelease
```
*(Binaan `release` menghasilkan pakej `arm64-v8a` yang padat melalui R8 & penyingkiran sumber.)*
