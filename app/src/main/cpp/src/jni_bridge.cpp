#include <jni.h>
#include <algorithm>
#include <memory>
#include <mutex>
#include <string>
#include <sstream>

#include "ntbridge/graphics_bridge.hpp"
#include "ntbridge/hardware_probe.hpp"
#include "ntbridge/image_inspector.hpp"
#include "ntbridge/kernel_engine.hpp"
#include "ntbridge/logger.hpp"
#include "ntbridge/pe_loader.hpp"
#include "ntbridge/vmem_engine.hpp"

namespace {
ntbridge::KernelEngine g_kernel;
std::unique_ptr<ntbridge::VirtualMemoryEngine> g_vmem;
std::mutex g_vmem_mutex;

std::string json_escape(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 8);
    for (char c : s) {
        switch (c) {
            case '"':  out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n";  break;
            case '\r': out += "\\r";  break;
            case '\t': out += "\\t";  break;
            default:   out.push_back(c); break;
        }
    }
    return out;
}

jstring to_jstring(JNIEnv* env, const std::string& s) {
    return env->NewStringUTF(s.c_str());
}

std::string from_jstring(JNIEnv* env, jstring js) {
    if (!js) return {};
    const char* chars = env->GetStringUTFChars(js, nullptr);
    std::string out = chars ? chars : "";
    if (chars) env->ReleaseStringUTFChars(js, chars);
    return out;
}
} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeProbeHardwareJson(JNIEnv* env, jobject) {
    const auto cpu = ntbridge::HardwareProbe::probe_cpu();
    const auto mem = ntbridge::HardwareProbe::probe_memory();
    const auto vk = ntbridge::HardwareProbe::probe_vulkan();
    const auto vm = ntbridge::HardwareProbe::probe_virtualization();
    const auto gfx = ntbridge::GraphicsBridge::evaluate(vk);

    std::ostringstream os;
    os << "{"
       << "\"cpuArch\":\"" << json_escape(cpu.architecture) << "\","
       << "\"cpuHardware\":\"" << json_escape(cpu.hardware_name) << "\","
       << "\"cpuCores\":" << cpu.logical_cores << ","
       << "\"isArm64\":" << (cpu.is_arm64 ? "true" : "false") << ","
       << "\"hasNeon\":" << (cpu.has_neon_asimd ? "true" : "false") << ","
       << "\"hasFp16\":" << (cpu.has_fp16 ? "true" : "false") << ","
       << "\"hasAes\":" << (cpu.has_crypto_aes ? "true" : "false") << ","
       << "\"hasLse\":" << (cpu.has_atomics_lse ? "true" : "false") << ","
       << "\"totalRamBytes\":" << mem.total_ram_bytes << ","
       << "\"availableRamBytes\":" << mem.available_ram_bytes << ","
       << "\"freeRamBytes\":" << mem.free_ram_bytes << ","
       << "\"cachedRamBytes\":" << mem.cached_bytes << ","
       << "\"vkLoader\":" << (vk.loader_available ? "true" : "false") << ","
       << "\"vkInstance\":" << (vk.instance_created ? "true" : "false") << ","
       << "\"vkGpuName\":\"" << json_escape(vk.gpu_name) << "\","
       << "\"vkVersion\":\"" << json_escape(gfx.vulkan_version) << "\","
       << "\"vkExtensions\":" << vk.extension_count << ","
       << "\"vkVendorId\":" << vk.vendor_id << ","
       << "\"vkDeviceId\":" << vk.device_id << ","
       << "\"vkStatus\":\"" << json_escape(vk.status_message) << "\","
       << "\"gfxNotes\":\"" << json_escape(gfx.translation_layer_notes) << "\","
       << "\"kvmPresent\":" << (vm.kvm_device_present ? "true" : "false") << ","
       << "\"kvmAccessible\":" << (vm.kvm_accessible_without_root ? "true" : "false") << ","
       << "\"kvmStatus\":\"" << json_escape(vm.status_message) << "\""
       << "}";
    return to_jstring(env, os.str());
}

JNIEXPORT jint JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeInitVMem(JNIEnv* env, jobject, jstring backingPath, jlong quotaBytes, jlong writeBudgetBytes) {
    std::lock_guard<std::mutex> guard(g_vmem_mutex);
    ntbridge::VMemConfig cfg;
    cfg.backing_file_path = from_jstring(env, backingPath);
    cfg.storage_quota_bytes = static_cast<uint64_t>(quotaBytes);
    cfg.write_budget_bytes = static_cast<uint64_t>(writeBudgetBytes);
    g_vmem = std::make_unique<ntbridge::VirtualMemoryEngine>(cfg);
    return static_cast<jint>(g_vmem->initialize());
}

JNIEXPORT jstring JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeVMemStatsJson(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> guard(g_vmem_mutex);
    ntbridge::MemoryStatsSnapshot s;
    if (g_vmem) {
        s = g_vmem->stats();
    } else {
        const auto m = ntbridge::HardwareProbe::probe_memory();
        s.host_physical_ram_bytes = m.total_ram_bytes;
        s.host_available_ram_bytes = m.available_ram_bytes;
    }
    std::ostringstream os;
    os << "{"
       << "\"hostPhysicalRamBytes\":" << s.host_physical_ram_bytes << ","
       << "\"hostAvailableRamBytes\":" << s.host_available_ram_bytes << ","
       << "\"runtimeAllocatedBytes\":" << s.runtime_allocated_bytes << ","
       << "\"compressedBytes\":" << s.compressed_bytes << ","
       << "\"storageBackedBytes\":" << s.storage_backed_bytes << ","
       << "\"virtualAddressSpaceBytes\":" << s.virtual_address_space_bytes << ","
       << "\"storageQuotaBytes\":" << s.storage_quota_bytes << ","
       << "\"totalBytesWritten\":" << s.total_bytes_written << ","
       << "\"writeBudgetBytes\":" << s.write_budget_bytes << ","
       << "\"residentPages\":" << s.resident_pages << ","
       << "\"compressedPages\":" << s.compressed_pages << ","
       << "\"backingPages\":" << s.backing_pages << ","
       << "\"evictions\":" << s.page_evictions << ","
       << "\"recoveries\":" << s.page_fault_recoveries << ","
       << "\"lowSpaceWarning\":" << (s.low_space_warning ? "true" : "false") << ","
       << "\"writeBudgetReached\":" << (s.write_budget_reached ? "true" : "false")
       << "}";
    return to_jstring(env, os.str());
}

JNIEXPORT jint JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeVMemAllocateTestRegion(JNIEnv*, jobject, jlong sizeBytes) {
    std::lock_guard<std::mutex> guard(g_vmem_mutex);
    if (!g_vmem) return static_cast<jint>(ntbridge::status::UNSUCCESSFUL);
    uint64_t addr = 0;
    const auto st = g_vmem->allocate_region(static_cast<uint64_t>(sizeBytes), addr);
    if (ntbridge::nt_success(st)) {
        std::vector<uint8_t> pattern(static_cast<size_t>(std::min<jlong>(sizeBytes, 4096)), 0x4E);
        g_vmem->write_bytes(addr, pattern);
    }
    return static_cast<jint>(st);
}

JNIEXPORT jint JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeVMemCompressOne(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> guard(g_vmem_mutex);
    return g_vmem ? static_cast<jint>(g_vmem->compress_lru_page())
                  : static_cast<jint>(ntbridge::status::UNSUCCESSFUL);
}

JNIEXPORT jint JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeVMemEvictOne(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> guard(g_vmem_mutex);
    return g_vmem ? static_cast<jint>(g_vmem->evict_lru_page_to_storage())
                  : static_cast<jint>(ntbridge::status::UNSUCCESSFUL);
}

JNIEXPORT jint JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeVMemUpdateQuota(JNIEnv*, jobject, jlong quotaBytes) {
    std::lock_guard<std::mutex> guard(g_vmem_mutex);
    return g_vmem ? static_cast<jint>(g_vmem->update_quota(static_cast<uint64_t>(quotaBytes)))
                  : static_cast<jint>(ntbridge::status::UNSUCCESSFUL);
}

JNIEXPORT void JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeSetImageVerified(JNIEnv* env, jobject, jboolean verified, jstring label) {
    g_kernel.set_image_verified(verified == JNI_TRUE, from_jstring(env, label));
}

JNIEXPORT jint JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeInitKernel(JNIEnv*, jobject) {
    return static_cast<jint>(g_kernel.initialize_runtime());
}

JNIEXPORT void JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeShutdownKernel(JNIEnv*, jobject) {
    g_kernel.shutdown_runtime();
}

JNIEXPORT jstring JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeInspectImageJson(JNIEnv* env, jobject, jstring path) {
    ntbridge::ImageInspectionResult res;
    const auto st = ntbridge::ImageInspector::inspect_file(from_jstring(env, path), res);
    std::ostringstream os;
    os << "{"
       << "\"status\":" << st << ","
       << "\"valid\":" << (res.valid_structure ? "true" : "false") << ","
       << "\"bootable\":" << (res.bootable_backend_ready ? "true" : "false") << ","
       << "\"format\":\"" << json_escape(ntbridge::ImageInspector::format_name(res.format)) << "\","
       << "\"sizeBytes\":" << res.file_size_bytes << ","
       << "\"volumeLabel\":\"" << json_escape(res.volume_label) << "\","
       << "\"filesystem\":\"" << json_escape(res.detected_filesystem) << "\","
       << "\"diagnostic\":\"" << json_escape(res.diagnostic) << "\""
       << "}";
    return to_jstring(env, os.str());
}

JNIEXPORT jstring JNICALL
Java_com_ntbridge_app_core_NativeBridge_nativeInspectPeJson(JNIEnv* env, jobject, jbyteArray bytes) {
    const jsize len = env->GetArrayLength(bytes);
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    env->GetByteArrayRegion(bytes, 0, len, reinterpret_cast<jbyte*>(buf.data()));

    ntbridge::PeImageInfo info;
    const auto st = ntbridge::PeLoader::parse_and_validate(buf, info);
    std::ostringstream os;
    os << "{"
       << "\"status\":" << st << ","
       << "\"valid\":" << (info.valid ? "true" : "false") << ","
       << "\"nativeArm64\":" << (info.is_native_arm64 ? "true" : "false") << ","
       << "\"requiresTranslation\":" << (info.requires_translation ? "true" : "false") << ","
       << "\"arch\":\"" << json_escape(ntbridge::PeLoader::architecture_name(info.architecture)) << "\","
       << "\"sections\":" << info.sections.size() << ","
       << "\"imports\":" << info.imported_dlls.size() << ","
       << "\"relocations\":" << info.relocations.size() << ","
       << "\"diagnostic\":\"" << json_escape(info.diagnostic) << "\""
       << "}";
    return to_jstring(env, os.str());
}

} // extern "C"
