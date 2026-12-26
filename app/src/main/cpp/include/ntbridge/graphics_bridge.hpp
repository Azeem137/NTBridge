#pragma once

#include "ntbridge/hardware_probe.hpp"
#include <string>

namespace ntbridge {

enum class GraphicsBackendStatus : uint8_t {
    VulkanReady,
    VulkanUnavailable,
    SoftwareFallbackRequired,
};

struct GraphicsBridgeReport {
    GraphicsBackendStatus status = GraphicsBackendStatus::VulkanUnavailable;
    bool hardware_accelerated = false;
    bool dxvk_bundled = false;
    bool vkd3d_proton_bundled = false;
    bool shader_cache_enabled = true;
    std::string active_gpu;
    std::string vulkan_version;
    std::string translation_layer_notes;
};

class GraphicsBridge {
public:
    [[nodiscard]] static GraphicsBridgeReport evaluate(const VulkanHardwareInfo& vk);
};

} // namespace ntbridge
