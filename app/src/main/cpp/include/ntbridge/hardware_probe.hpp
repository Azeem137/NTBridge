#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace ntbridge {

struct CpuHardwareInfo {
    std::string architecture;
    std::string hardware_name;
    uint32_t logical_cores = 0;
    bool is_arm64 = false;
    bool has_neon_asimd = false;
    bool has_fp16 = false;
    bool has_crypto_aes = false;
    bool has_atomics_lse = false;
    std::vector<std::string> flags;
};

struct MemoryHardwareInfo {
    uint64_t total_ram_bytes = 0;
    uint64_t available_ram_bytes = 0;
    uint64_t free_ram_bytes = 0;
    uint64_t cached_bytes = 0;
};

struct VulkanHardwareInfo {
    bool loader_available = false;
    bool instance_created = false;
    uint32_t api_version_major = 0;
    uint32_t api_version_minor = 0;
    uint32_t api_version_patch = 0;
    std::string gpu_name;
    uint32_t vendor_id = 0;
    uint32_t device_id = 0;
    uint32_t extension_count = 0;
    std::string status_message;
};

struct VirtualizationBackendInfo {
    bool kvm_device_present = false;
    bool kvm_accessible_without_root = false;
    std::string status_message;
};

class HardwareProbe {
public:
    [[nodiscard]] static CpuHardwareInfo probe_cpu();
    [[nodiscard]] static MemoryHardwareInfo probe_memory();
    [[nodiscard]] static VulkanHardwareInfo probe_vulkan();
    [[nodiscard]] static VirtualizationBackendInfo probe_virtualization();
};

} // namespace ntbridge
