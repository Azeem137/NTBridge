#pragma once

#include "ntbridge/nt_status.hpp"

#include <cstdint>
#include <string>

namespace ntbridge {

enum class ImageFormat : uint8_t {
    Unknown,
    Iso9660,
    Udf,
    Wim,
    Esd,
    Vhdx,
};

struct ImageInspectionResult {
    bool valid_structure = false;
    bool bootable_backend_ready = false; // Always false until real boot backend is implemented & tested
    ImageFormat format = ImageFormat::Unknown;
    uint64_t file_size_bytes = 0;
    std::string volume_label;
    std::string detected_filesystem;
    std::string diagnostic;
};

class ImageInspector {
public:
    // Inspects file header magic & structural markers without assuming bootability.
    [[nodiscard]] static NtStatus inspect_file(const std::string& path, ImageInspectionResult& out_result);
    [[nodiscard]] static std::string format_name(ImageFormat fmt);
};

} // namespace ntbridge
