#pragma once

#include "ntbridge/nt_status.hpp"

#include <cstdint>
#include <string>
#include <vector>

namespace ntbridge {

enum class PeArchitecture : uint16_t {
    Unknown = 0x0000,
    X86     = 0x014C, // IMAGE_FILE_MACHINE_I386
    Arm32   = 0x01C4, // IMAGE_FILE_MACHINE_ARMNT
    X64     = 0x8664, // IMAGE_FILE_MACHINE_AMD64
    Arm64   = 0xAA64, // IMAGE_FILE_MACHINE_ARM64
};

struct PeSectionInfo {
    std::string name;
    uint32_t virtual_address = 0;
    uint32_t virtual_size = 0;
    uint32_t raw_data_offset = 0;
    uint32_t raw_data_size = 0;
    uint32_t characteristics = 0;

    [[nodiscard]] bool is_executable() const noexcept { return (characteristics & 0x20000000u) != 0; }
    [[nodiscard]] bool is_readable() const noexcept   { return (characteristics & 0x40000000u) != 0; }
    [[nodiscard]] bool is_writable() const noexcept   { return (characteristics & 0x80000000u) != 0; }
};

struct PeRelocationEntry {
    uint32_t page_rva = 0;
    uint16_t offset = 0;
    uint8_t type = 0;
};

struct PeImageInfo {
    bool valid = false;
    bool is_pe32_plus = false;
    bool is_native_arm64 = false;
    bool requires_translation = false;
    PeArchitecture architecture = PeArchitecture::Unknown;
    uint64_t image_base = 0;
    uint32_t entry_point_rva = 0;
    uint32_t size_of_image = 0;
    uint32_t size_of_headers = 0;
    uint16_t subsystem = 0;
    uint16_t dll_characteristics = 0;
    std::vector<PeSectionInfo> sections;
    std::vector<std::string> imported_dlls;
    std::vector<PeRelocationEntry> relocations;
    std::string diagnostic;
};

class PeLoader {
public:
    // Validates PE header, sections, base relocations, and import descriptors.
    // Enforces native ARM64 distinction: x86/x64 binaries are NEVER mislabeled native ARM64.
    [[nodiscard]] static NtStatus parse_and_validate(const std::vector<uint8_t>& image_bytes,
                                                     PeImageInfo& out_info);

    [[nodiscard]] static std::string architecture_name(PeArchitecture arch);
    [[nodiscard]] static bool can_execute_natively_on_arm64(const PeImageInfo& info) noexcept {
        return info.valid && info.is_native_arm64 && info.is_pe32_plus;
    }
};

} // namespace ntbridge
