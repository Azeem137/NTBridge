#include "ntbridge/pe_loader.hpp"

#include <algorithm>
#include <cstring>

namespace ntbridge {
namespace {

uint16_t read_u16(const std::vector<uint8_t>& buf, size_t off) {
    return static_cast<uint16_t>(buf[off]) | (static_cast<uint16_t>(buf[off + 1]) << 8);
}

uint32_t read_u32(const std::vector<uint8_t>& buf, size_t off) {
    return static_cast<uint32_t>(buf[off]) |
           (static_cast<uint32_t>(buf[off + 1]) << 8) |
           (static_cast<uint32_t>(buf[off + 2]) << 16) |
           (static_cast<uint32_t>(buf[off + 3]) << 24);
}

uint64_t read_u64(const std::vector<uint8_t>& buf, size_t off) {
    return static_cast<uint64_t>(read_u32(buf, off)) |
           (static_cast<uint64_t>(read_u32(buf, off + 4)) << 32);
}

bool rva_to_file_offset(uint32_t rva,
                        const std::vector<PeSectionInfo>& sections,
                        size_t file_size,
                        size_t& out_offset) {
    for (const auto& sec : sections) {
        const uint32_t span = std::max(sec.virtual_size, sec.raw_data_size);
        if (rva >= sec.virtual_address && rva < sec.virtual_address + span) {
            const size_t delta = static_cast<size_t>(rva - sec.virtual_address);
            if (delta < sec.raw_data_size &&
                static_cast<size_t>(sec.raw_data_offset) + delta < file_size) {
                out_offset = static_cast<size_t>(sec.raw_data_offset) + delta;
                return true;
            }
            return false;
        }
    }
    return false;
}

std::string read_cstr(const std::vector<uint8_t>& buf, size_t off, size_t max_len = 256) {
    std::string out;
    for (size_t i = 0; i < max_len && off + i < buf.size(); ++i) {
        const char ch = static_cast<char>(buf[off + i]);
        if (ch == '\0') break;
        out.push_back(ch);
    }
    return out;
}

} // namespace

std::string PeLoader::architecture_name(PeArchitecture arch) {
    switch (arch) {
        case PeArchitecture::Arm64: return "ARM64 (AArch64)";
        case PeArchitecture::Arm32: return "ARM32 (Thumb-2)";
        case PeArchitecture::X64:   return "x86-64 (AMD64)";
        case PeArchitecture::X86:   return "x86 (i386)";
        default:                    return "Unknown";
    }
}

NtStatus PeLoader::parse_and_validate(const std::vector<uint8_t>& buf, PeImageInfo& out) {
    out = PeImageInfo{};
    if (buf.size() < 64) {
        out.diagnostic = "File smaller than DOS header (64 bytes).";
        return status::INVALID_IMAGE_FORMAT;
    }

    // DOS "MZ" signature
    if (buf[0] != 'M' || buf[1] != 'Z') {
        out.diagnostic = "Missing DOS MZ signature.";
        return status::INVALID_IMAGE_FORMAT;
    }

    const uint32_t pe_offset = read_u32(buf, 0x3C);
    if (pe_offset > buf.size() || buf.size() - pe_offset < 24) {
        out.diagnostic = "Invalid e_lfanew offset to PE header.";
        return status::INVALID_IMAGE_FORMAT;
    }

    // "PE\0\0" signature
    if (buf[pe_offset] != 'P' || buf[pe_offset + 1] != 'E' ||
        buf[pe_offset + 2] != 0 || buf[pe_offset + 3] != 0) {
        out.diagnostic = "Missing PE\\0\\0 signature.";
        return status::INVALID_IMAGE_FORMAT;
    }

    const size_t coff_off = pe_offset + 4;
    const uint16_t machine = read_u16(buf, coff_off);
    const uint16_t num_sections = read_u16(buf, coff_off + 2);
    const uint16_t opt_header_size = read_u16(buf, coff_off + 16);

    switch (machine) {
        case 0xAA64: out.architecture = PeArchitecture::Arm64; break;
        case 0x01C4: out.architecture = PeArchitecture::Arm32; break;
        case 0x8664: out.architecture = PeArchitecture::X64;   break;
        case 0x014C: out.architecture = PeArchitecture::X86;   break;
        default:     out.architecture = PeArchitecture::Unknown; break;
    }

    const size_t opt_off = coff_off + 20;
    if (opt_header_size < 2 || opt_off + opt_header_size > buf.size()) {
        out.diagnostic = "Truncated PE optional header.";
        return status::INVALID_IMAGE_FORMAT;
    }

    const uint16_t magic = read_u16(buf, opt_off);
    out.is_pe32_plus = (magic == 0x20B);
    if (magic != 0x10B && magic != 0x20B) {
        out.diagnostic = "Unrecognized optional header magic.";
        return status::INVALID_IMAGE_FORMAT;
    }

    if (out.is_pe32_plus && opt_header_size >= 112) {
        out.entry_point_rva = read_u32(buf, opt_off + 16);
        out.image_base = read_u64(buf, opt_off + 24);
        out.size_of_image = read_u32(buf, opt_off + 56);
        out.size_of_headers = read_u32(buf, opt_off + 60);
        out.subsystem = read_u16(buf, opt_off + 68);
        out.dll_characteristics = read_u16(buf, opt_off + 70);
    } else if (!out.is_pe32_plus && opt_header_size >= 96) {
        out.entry_point_rva = read_u32(buf, opt_off + 16);
        out.image_base = read_u32(buf, opt_off + 28);
        out.size_of_image = read_u32(buf, opt_off + 56);
        out.size_of_headers = read_u32(buf, opt_off + 60);
        out.subsystem = read_u16(buf, opt_off + 68);
        out.dll_characteristics = read_u16(buf, opt_off + 70);
    }

    const size_t sec_table_off = opt_off + opt_header_size;
    if (sec_table_off + static_cast<size_t>(num_sections) * 40 > buf.size()) {
        out.diagnostic = "Truncated PE section table.";
        return status::INVALID_IMAGE_FORMAT;
    }

    out.sections.reserve(num_sections);
    for (uint16_t i = 0; i < num_sections; ++i) {
        const size_t off = sec_table_off + static_cast<size_t>(i) * 40;
        PeSectionInfo sec;
        char name_buf[9] = {};
        std::memcpy(name_buf, buf.data() + off, 8);
        sec.name = name_buf;
        sec.virtual_size = read_u32(buf, off + 8);
        sec.virtual_address = read_u32(buf, off + 12);
        sec.raw_data_size = read_u32(buf, off + 16);
        sec.raw_data_offset = read_u32(buf, off + 20);
        sec.characteristics = read_u32(buf, off + 36);
        out.sections.push_back(std::move(sec));
    }

    // Parse data directories (imports = index 1, base relocations = index 5)
    const size_t dd_off = out.is_pe32_plus ? (opt_off + 112) : (opt_off + 96);
    const uint32_t num_rvas = out.is_pe32_plus && opt_header_size >= 112
        ? read_u32(buf, opt_off + 108)
        : (!out.is_pe32_plus && opt_header_size >= 96 ? read_u32(buf, opt_off + 92) : 0);

    // Import table parsing
    if (num_rvas > 1 && dd_off + 16 <= opt_off + opt_header_size) {
        const uint32_t imp_rva = read_u32(buf, dd_off + 8);
        const uint32_t imp_size = read_u32(buf, dd_off + 12);
        size_t imp_off = 0;
        if (imp_rva != 0 && imp_size >= 20 &&
            rva_to_file_offset(imp_rva, out.sections, buf.size(), imp_off)) {
            for (size_t pos = imp_off; pos + 20 <= buf.size() && out.imported_dlls.size() < 256; pos += 20) {
                const uint32_t name_rva = read_u32(buf, pos + 12);
                const uint32_t first_thunk = read_u32(buf, pos + 16);
                if (name_rva == 0 && first_thunk == 0) break;
                size_t name_off = 0;
                if (rva_to_file_offset(name_rva, out.sections, buf.size(), name_off)) {
                    out.imported_dlls.push_back(read_cstr(buf, name_off));
                }
            }
        }
    }

    // Base relocation parsing
    if (num_rvas > 5 && dd_off + 48 <= opt_off + opt_header_size) {
        const uint32_t reloc_rva = read_u32(buf, dd_off + 40);
        const uint32_t reloc_size = read_u32(buf, dd_off + 44);
        size_t reloc_off = 0;
        if (reloc_rva != 0 && reloc_size >= 8 &&
            rva_to_file_offset(reloc_rva, out.sections, buf.size(), reloc_off)) {
            size_t consumed = 0;
            while (consumed + 8 <= reloc_size && reloc_off + consumed + 8 <= buf.size()) {
                const uint32_t page_rva = read_u32(buf, reloc_off + consumed);
                const uint32_t block_size = read_u32(buf, reloc_off + consumed + 4);
                if (block_size < 8 || consumed + block_size > reloc_size) break;
                const size_t entries = (block_size - 8) / 2;
                for (size_t e = 0; e < entries && out.relocations.size() < 4096; ++e) {
                    const uint16_t raw = read_u16(buf, reloc_off + consumed + 8 + e * 2);
                    const uint8_t type = static_cast<uint8_t>(raw >> 12);
                    const uint16_t off = raw & 0x0FFFu;
                    if (type != 0) { // Skip IMAGE_REL_BASED_ABSOLUTE padding
                        out.relocations.push_back(PeRelocationEntry{page_rva, off, type});
                    }
                }
                consumed += block_size;
            }
        }
    }

    out.valid = true;
    out.is_native_arm64 = (out.architecture == PeArchitecture::Arm64 && out.is_pe32_plus);
    out.requires_translation = (out.architecture == PeArchitecture::X86 ||
                                out.architecture == PeArchitecture::X64);

    if (out.is_native_arm64) {
        out.diagnostic = "Valid native ARM64 PE32+ executable. Eligible for native execution (no CPU emulation).";
        return status::SUCCESS;
    }

    out.diagnostic = "PE is " + architecture_name(out.architecture) +
                     ". Cannot execute natively on ARM64 without a separate translation backend.";
    return status::ARCHITECTURE_MISMATCH;
}

} // namespace ntbridge
