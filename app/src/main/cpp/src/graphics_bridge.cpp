#include "ntbridge/graphics_bridge.hpp"

#include <sstream>

namespace ntbridge {

GraphicsBridgeReport GraphicsBridge::evaluate(const VulkanHardwareInfo& vk) {
    GraphicsBridgeReport report;
    report.dxvk_bundled = false;
    report.vkd3d_proton_bundled = false;
    report.shader_cache_enabled = true;

    if (vk.instance_created && !vk.gpu_name.empty()) {
        report.status = GraphicsBackendStatus::VulkanReady;
        report.hardware_accelerated = true;
        report.active_gpu = vk.gpu_name;
        std::ostringstream ver;
        ver << vk.api_version_major << "." << vk.api_version_minor << "." << vk.api_version_patch;
        report.vulkan_version = ver.str();
        report.translation_layer_notes =
            "Vulkan hardware acceleration detected. Direct3D requires optional DXVK/vkd3d-proton modules (not bundled to respect app size limits).";
    } else if (vk.loader_available) {
        report.status = GraphicsBackendStatus::SoftwareFallbackRequired;
        report.hardware_accelerated = false;
        report.active_gpu = "None detected";
        report.vulkan_version = "Unavailable";
        report.translation_layer_notes = vk.status_message;
    } else {
        report.status = GraphicsBackendStatus::VulkanUnavailable;
        report.hardware_accelerated = false;
        report.active_gpu = "None detected";
        report.vulkan_version = "Unavailable";
        report.translation_layer_notes = "Vulkan loader unavailable; GPU acceleration disabled.";
    }
    return report;
}

} // namespace ntbridge
