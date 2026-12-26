#include "ntbridge/image_inspector.hpp"

#include <array>
#include <cstring>
#include <fstream>

namespace ntbridge {

std::string ImageInspector::format_name(ImageFormat fmt) {
    switch (fmt) {
        case ImageFormat::Iso9660: return "ISO 9660";
        case ImageFormat::Udf:     return "UDF (ISO)";
        case ImageFormat::Wim:     return "WIM (Windows Imaging)";
        case ImageFormat::Esd:     return "ESD (Encrypted/Solid WIM)";
        case ImageFormat::Vhdx:    return "VHDX (Virtual Hard Disk)";
        default:                   return "Unknown";
    }
}

NtStatus ImageInspector::inspect_file(const std::string& path, ImageInspectionResult& out) {
    out = ImageInspectionResult{};
    std::ifstream file(path, std::ios::binary | std::ios::ate);
    if (!file.is_open()) {
        out.diagnostic = "Unable to open image file.";
        return status::NO_SUCH_FILE;
    }

    const std::streamoff end_pos = file.tellg();
    if (end_pos < 0) {
        out.diagnostic = "Unable to determine image size.";
        return status::UNSUCCESSFUL;
    }
    out.file_size_bytes = static_cast<uint64_t>(end_pos);
    file.seekg(0, std::ios::beg);

    std::array<uint8_t, 64> header{};
    file.read(reinterpret_cast<char*>(header.data()),
              static_cast<std::streamsize>(std::min<uint64_t>(header.size(), out.file_size_bytes)));

    // 1. WIM / ESD magic: "MSWIM\0\0\0"
    if (out.file_size_bytes >= 8 &&
        std::memcmp(header.data(), "MSWIM\0\0\0", 8) == 0) {
        out.valid_structure = true;
        out.format = (path.size() >= 4 &&
                      (path.substr(path.size() - 4) == ".esd" || path.substr(path.size() - 4) == ".ESD"))
                         ? ImageFormat::Esd
                         : ImageFormat::Wim;
        out.detected_filesystem = "WIM Archive";
        out.diagnostic = "Valid WIM/ESD container signature. Extraction required; boot backend not active.";
        return status::SUCCESS;
    }

    // 2. VHDX magic: "vhdxfile"
    if (out.file_size_bytes >= 8 &&
        std::memcmp(header.data(), "vhdxfile", 8) == 0) {
        out.valid_structure = true;
        out.format = ImageFormat::Vhdx;
        out.detected_filesystem = "Virtual Disk (VHDX)";
        out.diagnostic = "Valid VHDX header signature. Virtual disk mount backend not yet enabled.";
        return status::SUCCESS;
    }

    // 3. ISO 9660 / UDF Volume Descriptor at sector 16 (offset 0x8000 = 32768)
    if (out.file_size_bytes >= 0x8006) {
        file.seekg(0x8000, std::ios::beg);
        std::array<uint8_t, 128> vd{};
        file.read(reinterpret_cast<char*>(vd.data()),
                  static_cast<std::streamsize>(std::min<uint64_t>(vd.size(), out.file_size_bytes - 0x8000)));
        if (std::memcmp(vd.data() + 1, "CD001", 5) == 0) {
            out.valid_structure = true;
            out.format = ImageFormat::Iso9660;
            out.detected_filesystem = "ISO 9660";
            if (vd.size() >= 72) {
                std::string label(reinterpret_cast<const char*>(vd.data() + 40), 32);
                while (!label.empty() && (label.back() == ' ' || label.back() == '\0')) {
                    label.pop_back();
                }
                out.volume_label = label;
            }
            out.diagnostic = "Valid ISO 9660 volume descriptor. Not marked bootable until boot backend is verified.";
            return status::SUCCESS;
        }
        if (std::memcmp(vd.data() + 1, "BEA01", 5) == 0) {
            out.valid_structure = true;
            out.format = ImageFormat::Udf;
            out.detected_filesystem = "UDF";
            out.diagnostic = "Valid UDF anchor descriptor (Windows ISO). Not marked bootable until boot backend is verified.";
            return status::SUCCESS;
        }
    }

    out.diagnostic = "Unrecognized or incomplete image structure (expected ISO/UDF, WIM/ESD, or VHDX).";
    return status::INVALID_IMAGE_FORMAT;
}

} // namespace ntbridge
