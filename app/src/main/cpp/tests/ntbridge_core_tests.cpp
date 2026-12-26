#include "ntbridge/graphics_bridge.hpp"
#include "ntbridge/hardware_probe.hpp"
#include "ntbridge/image_inspector.hpp"
#include "ntbridge/kernel_engine.hpp"
#include "ntbridge/logger.hpp"
#include "ntbridge/nt_status.hpp"
#include "ntbridge/object_manager.hpp"
#include "ntbridge/pe_loader.hpp"
#include "ntbridge/vmem_engine.hpp"

#include <cassert>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <vector>

using namespace ntbridge;

namespace {

void write_u16(std::vector<uint8_t>& b, size_t off, uint16_t v) {
    b[off] = static_cast<uint8_t>(v & 0xFF);
    b[off + 1] = static_cast<uint8_t>((v >> 8) & 0xFF);
}

void write_u32(std::vector<uint8_t>& b, size_t off, uint32_t v) {
    b[off] = static_cast<uint8_t>(v & 0xFF);
    b[off + 1] = static_cast<uint8_t>((v >> 8) & 0xFF);
    b[off + 2] = static_cast<uint8_t>((v >> 16) & 0xFF);
    b[off + 3] = static_cast<uint8_t>((v >> 24) & 0xFF);
}

std::vector<uint8_t> build_minimal_pe(uint16_t machine, uint16_t opt_magic) {
    std::vector<uint8_t> b(0x400, 0);
    b[0] = 'M';
    b[1] = 'Z';
    const uint32_t pe_off = 0x80;
    write_u32(b, 0x3C, pe_off);
    b[pe_off] = 'P';
    b[pe_off + 1] = 'E';
    write_u16(b, pe_off + 4, machine);
    write_u16(b, pe_off + 6, 1); // 1 section
    const uint16_t opt_size = (opt_magic == 0x20B) ? 112 + 128 : 96 + 128;
    write_u16(b, pe_off + 20, opt_size);
    const size_t opt_off = pe_off + 24;
    write_u16(b, opt_off, opt_magic);
    write_u32(b, opt_off + 16, 0x1000); // entry point RVA
    write_u32(b, opt_off + 56, 0x2000); // size of image
    write_u32(b, opt_off + 60, 0x200);  // size of headers
    write_u16(b, opt_off + 68, 3);      // CONSOLE subsystem
    if (opt_magic == 0x20B) {
        write_u32(b, opt_off + 108, 16); // NumberOfRvaAndSizes
        // Base relocation directory (index 5)
        write_u32(b, opt_off + 112 + 40, 0x1000);
        write_u32(b, opt_off + 112 + 44, 12);
    } else {
        write_u32(b, opt_off + 92, 16);
    }
    const size_t sec_off = opt_off + opt_size;
    std::memcpy(b.data() + sec_off, ".text", 5);
    write_u32(b, sec_off + 8, 0x200);   // VirtualSize
    write_u32(b, sec_off + 12, 0x1000); // VirtualAddress
    write_u32(b, sec_off + 16, 0x200);  // RawDataSize
    write_u32(b, sec_off + 20, 0x200);  // RawDataOffset
    write_u32(b, sec_off + 36, 0x60000020u); // EXEC | READ | CODE

    if (opt_magic == 0x20B) {
        // Relocation block at raw offset 0x200
        write_u32(b, 0x200, 0x1000); // page RVA
        write_u32(b, 0x204, 12);     // size
        write_u16(b, 0x208, (10u << 12) | 0x010); // DIR64 reloc
        write_u16(b, 0x20A, 0x0000); // padding
    }
    return b;
}

void test_object_manager() {
    ObjectManager mgr;
    NtHandle ev = INVALID_NT_HANDLE;
    assert(nt_success(mgr.create_event("\\BaseNamedObjects\\TestEvent", false, false, ev)));
    assert(mgr.wait_single(ev, 1, 0) == status::TIMEOUT);
    assert(nt_success(mgr.set_event(ev)));
    assert(mgr.wait_single(ev, 1, 0) == status::WAIT_0);
    // Auto-reset consumed signal
    assert(mgr.wait_single(ev, 1, 0) == status::TIMEOUT);

    NtHandle dup = INVALID_NT_HANDLE;
    assert(nt_success(mgr.open_named_object("\\BaseNamedObjects\\TestEvent", ObjectType::Event, dup)));
    assert(mgr.create_event("\\BaseNamedObjects\\TestEvent", true, false, dup) == status::OBJECT_NAME_COLLISION);
    assert(nt_success(mgr.close_handle(ev)));
    assert(nt_success(mgr.close_handle(dup)));

    // Mutex ownership & recursion
    NtHandle mtx = INVALID_NT_HANDLE;
    assert(nt_success(mgr.create_mutex("", true, 42, mtx)));
    assert(mgr.release_mutex(mtx, 99) == status::ACCESS_DENIED);
    assert(mgr.wait_single(mtx, 42, 0) == status::WAIT_0); // recursive acquire
    assert(nt_success(mgr.release_mutex(mtx, 42)));
    assert(nt_success(mgr.release_mutex(mtx, 42)));
    assert(nt_success(mgr.close_handle(mtx)));

    // Semaphore bounds
    NtHandle sem = INVALID_NT_HANDLE;
    assert(mgr.create_semaphore("", 3, 2, sem) == status::INVALID_PARAMETER);
    assert(nt_success(mgr.create_semaphore("", 1, 2, sem)));
    assert(mgr.wait_single(sem, 1, 0) == status::WAIT_0);
    assert(mgr.wait_single(sem, 1, 0) == status::TIMEOUT);
    int32_t prev = -1;
    assert(nt_success(mgr.release_semaphore(sem, 2, &prev)));
    assert(prev == 0);
    assert(nt_success(mgr.close_handle(sem)));
}

void test_kernel_engine_gate_and_lifecycle() {
    KernelEngine engine;
    // Strict Windows-first lock gate
    assert(engine.initialize_runtime() == status::ACCESS_DENIED);
    assert(!engine.is_running());

    engine.set_image_verified(true, "Windows 11 ARM64 (Test Verified)");
    assert(nt_success(engine.initialize_runtime()));
    assert(engine.is_running());

    uint64_t pid = 0, tid = 0;
    assert(nt_success(engine.create_process("C:\\test.exe", "", "C:\\", pid)));
    assert(nt_success(engine.create_thread(pid, tid)));
    assert(nt_success(engine.set_tls_value(tid, 3, 0xDEADBEEFULL)));
    uint64_t tls = 0;
    assert(nt_success(engine.get_tls_value(tid, 3, tls)));
    assert(tls == 0xDEADBEEFULL);

    // Virtual registry
    assert(nt_success(engine.reg_set_value("HKCU\\Software\\NTBridge", "Lang", "ms")));
    std::string val;
    assert(nt_success(engine.reg_get_value("HKCU\\Software\\NTBridge", "Lang", val)));
    assert(val == "ms");

    // VFS mapping & path traversal rejection
    assert(nt_success(engine.map_drive('C', "/app/private/drives/C")));
    std::string host;
    assert(nt_success(engine.resolve_windows_path("C:\\Windows\\System32", host)));
    assert(host == "/app/private/drives/C/Windows/System32");
    assert(engine.resolve_windows_path("C:\\..\\..\\etc\\passwd", host) == status::ACCESS_DENIED);

    assert(nt_success(engine.dispatch_syscall(SyscallId::NtQuerySystemInfo)));
    assert(nt_success(engine.terminate_process(pid, 0)));
    assert(!KernelEngine::compatibility_matrix().empty());
}

void test_pe_loader() {
    PeImageInfo arm64_info;
    auto arm64_pe = build_minimal_pe(0xAA64, 0x20B);
    assert(PeLoader::parse_and_validate(arm64_pe, arm64_info) == status::SUCCESS);
    assert(arm64_info.valid && arm64_info.is_native_arm64 && !arm64_info.requires_translation);
    assert(PeLoader::can_execute_natively_on_arm64(arm64_info));
    assert(arm64_info.sections.size() == 1);
    assert(arm64_info.relocations.size() == 1);

    PeImageInfo x64_info;
    auto x64_pe = build_minimal_pe(0x8664, 0x20B);
    assert(PeLoader::parse_and_validate(x64_pe, x64_info) == status::ARCHITECTURE_MISMATCH);
    assert(x64_info.valid && !x64_info.is_native_arm64 && x64_info.requires_translation);
    assert(!PeLoader::can_execute_natively_on_arm64(x64_info));

    PeImageInfo bad_info;
    assert(PeLoader::parse_and_validate({'N', 'O', 'T', 'P', 'E'}, bad_info) == status::INVALID_IMAGE_FORMAT);
}

void test_image_inspector() {
    const auto tmp = std::filesystem::temp_directory_path();
    const auto wim_path = tmp / "ntbridge_test.wim";
    {
        std::ofstream f(wim_path, std::ios::binary);
        f.write("MSWIM\0\0\0", 8);
        f.write("0123456789ABCDEF", 16);
    }
    ImageInspectionResult res;
    assert(ImageInspector::inspect_file(wim_path.string(), res) == status::SUCCESS);
    assert(res.valid_structure && res.format == ImageFormat::Wim && !res.bootable_backend_ready);
    std::filesystem::remove(wim_path);

    const auto vhdx_path = tmp / "ntbridge_test.vhdx";
    {
        std::ofstream f(vhdx_path, std::ios::binary);
        f.write("vhdxfile", 8);
    }
    assert(ImageInspector::inspect_file(vhdx_path.string(), res) == status::SUCCESS);
    assert(res.valid_structure && res.format == ImageFormat::Vhdx && !res.bootable_backend_ready);
    std::filesystem::remove(vhdx_path);

    const auto iso_path = tmp / "ntbridge_test.iso";
    {
        std::vector<uint8_t> buf(0x8100, 0);
        buf[0x8000] = 1;
        std::memcpy(buf.data() + 0x8001, "CD001", 5);
        std::memcpy(buf.data() + 0x8028, "WIN11_ARM64_TEST", 16);
        std::ofstream f(iso_path, std::ios::binary);
        f.write(reinterpret_cast<const char*>(buf.data()), static_cast<std::streamsize>(buf.size()));
    }
    assert(ImageInspector::inspect_file(iso_path.string(), res) == status::SUCCESS);
    assert(res.valid_structure && res.format == ImageFormat::Iso9660 && res.volume_label == "WIN11_ARM64_TEST");
    assert(!res.bootable_backend_ready);
    std::filesystem::remove(iso_path);
}

void test_vmem_engine() {
    // Compression round-trip (repetitive + pseudo-random)
    std::vector<uint8_t> rep(4096, 0xAA);
    auto comp = VirtualMemoryEngine::compress_block(rep);
    assert(comp.size() < 128); // Dramatic compression ratio
    std::vector<uint8_t> decomp;
    assert(VirtualMemoryEngine::decompress_block(comp, rep.size(), decomp));
    assert(decomp == rep);

    const auto backing = (std::filesystem::temp_directory_path() / "ntbridge_vmem_test.bin").string();
    VMemConfig cfg;
    cfg.backing_file_path = backing;
    cfg.storage_quota_bytes = 8ull * 1024 * 1024;
    cfg.write_budget_bytes = 32ull * 1024 * 1024;
    cfg.page_size_bytes = 4096;
    cfg.max_resident_pages = 8;
    cfg.enable_compression = true;

    VirtualMemoryEngine vmem(cfg);
    assert(nt_success(vmem.initialize()));

    uint64_t addr = 0;
    assert(nt_success(vmem.allocate_region(8192, addr)));
    std::vector<uint8_t> payload(6000);
    for (size_t i = 0; i < payload.size(); ++i) payload[i] = static_cast<uint8_t>(i % 251);
    assert(nt_success(vmem.write_bytes(addr, payload)));

    // Compress and evict inactive pages to backing store
    assert(nt_success(vmem.compress_lru_page()));
    assert(nt_success(vmem.evict_lru_page_to_storage()));
    const auto s1 = vmem.stats();
    assert(s1.backing_pages == 1);
    assert(s1.page_evictions == 1);
    assert(s1.total_bytes_written > 0);

    // Recover transparently on read
    std::vector<uint8_t> recovered;
    assert(nt_success(vmem.read_bytes(addr, payload.size(), recovered)));
    assert(recovered == payload);
    const auto s2 = vmem.stats();
    assert(s2.page_fault_recoveries >= 1);

    assert(nt_success(vmem.free_region(addr)));
    vmem.shutdown_and_cleanup();
    assert(!std::filesystem::exists(backing));
}

void test_hardware_probe_and_graphics() {
    const auto cpu = HardwareProbe::probe_cpu();
    assert(cpu.logical_cores > 0);
    assert(!cpu.architecture.empty());
    const auto mem = HardwareProbe::probe_memory();
    assert(mem.total_ram_bytes > 0);
    const auto vk = HardwareProbe::probe_vulkan();
    const auto gfx = GraphicsBridge::evaluate(vk);
    assert(!gfx.translation_layer_notes.empty());
    const auto vm = HardwareProbe::probe_virtualization();
    assert(!vm.status_message.empty());
}

void test_logger() {
    Logger log(4);
    for (int i = 0; i < 6; ++i) {
        log.info("Test", "msg " + std::to_string(i));
    }
    const auto snap = log.snapshot();
    assert(snap.size() == 4);
    assert(snap.front().message == "msg 2");
    assert(snap.back().message == "msg 5");
}

} // namespace

int main() {
    test_object_manager();
    test_kernel_engine_gate_and_lifecycle();
    test_pe_loader();
    test_image_inspector();
    test_vmem_engine();
    test_hardware_probe_and_graphics();
    test_logger();
    std::cout << "All NTBridge C++20 native core tests passed!\n";
    return 0;
}
