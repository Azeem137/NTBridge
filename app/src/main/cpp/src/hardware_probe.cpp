#include "ntbridge/hardware_probe.hpp"

#include <algorithm>
#include <cstdint>
#include <cstring>
#include <dlfcn.h>
#include <fstream>
#include <sstream>
#include <sys/stat.h>
#include <thread>
#include <unistd.h>

namespace ntbridge {
namespace {

bool contains_token(const std::vector<std::string>& flags, const std::string& token) {
    return std::find(flags.begin(), flags.end(), token) != flags.end();
}

// Minimal Vulkan ABI subset so we have ZERO build-time Vulkan SDK bloat
using VkInstance = void*;
using VkPhysicalDevice = void*;
using PFN_vkGetInstanceProcAddr = void* (*)(VkInstance, const char*);
using PFN_vkCreateInstance = int32_t (*)(const void*, const void*, VkInstance*);
using PFN_vkDestroyInstance = void (*)(VkInstance, const void*);
using PFN_vkEnumeratePhysicalDevices = int32_t (*)(VkInstance, uint32_t*, VkPhysicalDevice*);
using PFN_vkGetPhysicalDeviceProperties = void (*)(VkPhysicalDevice, void*);
using PFN_vkEnumerateDeviceExtensionProperties = int32_t (*)(VkPhysicalDevice, const char*, uint32_t*, void*);

struct MiniVkAppInfo {
    int32_t sType;
    const void* pNext;
    const char* pApplicationName;
    uint32_t applicationVersion;
    const char* pEngineName;
    uint32_t engineVersion;
    uint32_t apiVersion;
};

struct MiniVkInstanceCreateInfo {
    int32_t sType;
    const void* pNext;
    uint32_t flags;
    const MiniVkAppInfo* pApplicationInfo;
    uint32_t enabledLayerCount;
    const char* const* ppEnabledLayerNames;
    uint32_t enabledExtensionCount;
    const char* const* ppEnabledExtensionNames;
};

struct MiniVkPhysProps {
    uint32_t apiVersion;
    uint32_t driverVersion;
    uint32_t vendorID;
    uint32_t deviceID;
    uint32_t deviceType;
    char deviceName[256];
    uint8_t padding[1024];
};

} // namespace

CpuHardwareInfo HardwareProbe::probe_cpu() {
    CpuHardwareInfo info;
    info.logical_cores = std::thread::hardware_concurrency();

#if defined(__aarch64__)
    info.architecture = "arm64-v8a";
    info.is_arm64 = true;
#elif defined(__arm__)
    info.architecture = "armeabi-v7a";
#elif defined(__x86_64__)
    info.architecture = "x86_64";
#elif defined(__i386__)
    info.architecture = "x86";
#else
    info.architecture = "unknown";
#endif

    std::ifstream cpuinfo("/proc/cpuinfo");
    if (cpuinfo.is_open()) {
        std::string line;
        while (std::getline(cpuinfo, line)) {
            if (info.hardware_name.empty() &&
                (line.rfind("Hardware", 0) == 0 || line.rfind("model name", 0) == 0)) {
                const auto colon = line.find(':');
                if (colon != std::string::npos) {
                    std::string val = line.substr(colon + 1);
                    while (!val.empty() && (val.front() == ' ' || val.front() == '\t')) val.erase(val.begin());
                    info.hardware_name = val;
                }
            }
            if (info.flags.empty() &&
                (line.rfind("Features", 0) == 0 || line.rfind("flags", 0) == 0)) {
                const auto colon = line.find(':');
                if (colon != std::string::npos) {
                    std::istringstream iss(line.substr(colon + 1));
                    std::string flag;
                    while (iss >> flag) info.flags.push_back(flag);
                }
            }
        }
    }

    info.has_neon_asimd = contains_token(info.flags, "asimd");
    info.has_fp16 = contains_token(info.flags, "fphp") || contains_token(info.flags, "asimdhp");
    info.has_crypto_aes = contains_token(info.flags, "aes");
    info.has_atomics_lse = contains_token(info.flags, "atomics");
    return info;
}

MemoryHardwareInfo HardwareProbe::probe_memory() {
    MemoryHardwareInfo info;
    std::ifstream meminfo("/proc/meminfo");
    if (!meminfo.is_open()) return info;

    std::string key;
    uint64_t val_kb = 0;
    std::string unit;
    while (meminfo >> key >> val_kb) {
        std::getline(meminfo, unit);
        const uint64_t bytes = val_kb * 1024ull;
        if (key == "MemTotal:") info.total_ram_bytes = bytes;
        else if (key == "MemAvailable:") info.available_ram_bytes = bytes;
        else if (key == "MemFree:") info.free_ram_bytes = bytes;
        else if (key == "Cached:") info.cached_bytes = bytes;
    }
    return info;
}

VulkanHardwareInfo HardwareProbe::probe_vulkan() {
    VulkanHardwareInfo info;
    void* lib = ::dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (!lib) {
        lib = ::dlopen("libvulkan.so.1", RTLD_NOW | RTLD_LOCAL);
    }
    if (!lib) {
        info.status_message = "Vulkan loader not found on this host.";
        return info;
    }
    info.loader_available = true;

    auto get_proc = reinterpret_cast<PFN_vkGetInstanceProcAddr>(
        ::dlsym(lib, "vkGetInstanceProcAddr"));
    if (!get_proc) {
        ::dlclose(lib);
        info.status_message = "vkGetInstanceProcAddr missing.";
        return info;
    }

    auto create_inst = reinterpret_cast<PFN_vkCreateInstance>(
        get_proc(nullptr, "vkCreateInstance"));
    if (!create_inst) {
        ::dlclose(lib);
        info.status_message = "vkCreateInstance unavailable.";
        return info;
    }

    MiniVkAppInfo app{0, nullptr, "NTBridge", 1, "NTBridgeCore", 1, (1u << 22) | (1u << 12)};
    MiniVkInstanceCreateInfo ci{1, nullptr, 0, &app, 0, nullptr, 0, nullptr};
    VkInstance instance = nullptr;
    if (create_inst(&ci, nullptr, &instance) != 0 || !instance) {
        ::dlclose(lib);
        info.status_message = "Vulkan instance creation failed (no ICD or headless host).";
        return info;
    }
    info.instance_created = true;

    auto enum_devs = reinterpret_cast<PFN_vkEnumeratePhysicalDevices>(
        get_proc(instance, "vkEnumeratePhysicalDevices"));
    auto get_props = reinterpret_cast<PFN_vkGetPhysicalDeviceProperties>(
        get_proc(instance, "vkGetPhysicalDeviceProperties"));
    auto enum_ext = reinterpret_cast<PFN_vkEnumerateDeviceExtensionProperties>(
        get_proc(instance, "vkEnumerateDeviceExtensionProperties"));
    auto destroy_inst = reinterpret_cast<PFN_vkDestroyInstance>(
        get_proc(instance, "vkDestroyInstance"));

    uint32_t dev_count = 0;
    if (enum_devs && enum_devs(instance, &dev_count, nullptr) == 0 && dev_count > 0) {
        std::vector<VkPhysicalDevice> devs(dev_count);
        if (enum_devs(instance, &dev_count, devs.data()) == 0 && get_props) {
            MiniVkPhysProps props{};
            get_props(devs[0], &props);
            info.api_version_major = (props.apiVersion >> 22) & 0x7Fu;
            info.api_version_minor = (props.apiVersion >> 12) & 0x3FFu;
            info.api_version_patch = props.apiVersion & 0xFFFu;
            info.vendor_id = props.vendorID;
            info.device_id = props.deviceID;
            info.gpu_name = props.deviceName;
            if (enum_ext) {
                uint32_t ext_count = 0;
                if (enum_ext(devs[0], nullptr, &ext_count, nullptr) == 0) {
                    info.extension_count = ext_count;
                }
            }
            info.status_message = "Vulkan physical device detected.";
        }
    } else {
        info.status_message = "Vulkan loader ready, no physical GPU reported.";
    }

    if (destroy_inst) destroy_inst(instance, nullptr);
    ::dlclose(lib);
    return info;
}

VirtualizationBackendInfo HardwareProbe::probe_virtualization() {
    VirtualizationBackendInfo info;
    struct stat st{};
    info.kvm_device_present = (::stat("/dev/kvm", &st) == 0);
    if (!info.kvm_device_present) {
        info.status_message = "No /dev/kvm exposed. Primary native ARM64 compatibility runtime only.";
        return info;
    }
    info.kvm_accessible_without_root = (::access("/dev/kvm", R_OK | W_OK) == 0);
    info.status_message = info.kvm_accessible_without_root
        ? "KVM device accessible (optional VM backend may be evaluated)."
        : "KVM device exists but requires privileged access (unavailable without root).";
    return info;
}

} // namespace ntbridge
