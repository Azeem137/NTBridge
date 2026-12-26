#pragma once

#include "ntbridge/nt_status.hpp"

#include <cstdint>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

namespace ntbridge {

enum class PageLocation : uint8_t {
    Resident,
    Compressed,
    BackingStore,
};

struct MemoryStatsSnapshot {
    // Strictly separated categories — NEVER added together and labeled Physical RAM
    uint64_t host_physical_ram_bytes = 0;
    uint64_t host_available_ram_bytes = 0;
    uint64_t runtime_allocated_bytes = 0;
    uint64_t compressed_bytes = 0;
    uint64_t storage_backed_bytes = 0;
    uint64_t virtual_address_space_bytes = 0;

    uint64_t storage_quota_bytes = 0;
    uint64_t total_bytes_written = 0;
    uint64_t write_budget_bytes = 0;
    uint32_t page_size_bytes = 4096;
    uint64_t page_fault_recoveries = 0;
    uint64_t page_evictions = 0;
    uint64_t resident_pages = 0;
    uint64_t compressed_pages = 0;
    uint64_t backing_pages = 0;
    bool low_space_warning = false;
    bool write_budget_reached = false;
};

struct VMemConfig {
    std::string backing_file_path;
    uint64_t storage_quota_bytes = 512ull * 1024 * 1024;  // 512 MB default
    uint64_t write_budget_bytes = 2ull * 1024 * 1024 * 1024; // 2 GB write cap
    uint32_t page_size_bytes = 4096;
    size_t max_resident_pages = 64;
    bool enable_compression = true;
};

// Runtime-managed user-space virtual memory engine.
// Operates strictly inside NTBridge's own runtime and app-private storage.
// Never touches /proc/swaps or Android global swap configuration.
class VirtualMemoryEngine {
public:
    explicit VirtualMemoryEngine(VMemConfig config);
    ~VirtualMemoryEngine();

    VirtualMemoryEngine(const VirtualMemoryEngine&) = delete;
    VirtualMemoryEngine& operator=(const VirtualMemoryEngine&) = delete;

    NtStatus initialize();
    void shutdown_and_cleanup();

    NtStatus allocate_region(uint64_t size_bytes, uint64_t& out_vaddr);
    NtStatus free_region(uint64_t vaddr);
    NtStatus write_bytes(uint64_t vaddr, const std::vector<uint8_t>& data);
    NtStatus read_bytes(uint64_t vaddr, size_t len, std::vector<uint8_t>& out_data);

    // Explicitly compress or evict inactive pages to app-private backing file
    NtStatus compress_lru_page();
    NtStatus evict_lru_page_to_storage();
    NtStatus update_quota(uint64_t new_quota_bytes);
    NtStatus update_write_budget(uint64_t new_budget_bytes);

    [[nodiscard]] MemoryStatsSnapshot stats() const;

    // Compact deterministic LZ-style / RLE-aware block codec (zero external dependency)
    [[nodiscard]] static std::vector<uint8_t> compress_block(const std::vector<uint8_t>& input);
    [[nodiscard]] static bool decompress_block(const std::vector<uint8_t>& input,
                                               size_t expected_size,
                                               std::vector<uint8_t>& output);

private:
    struct Page {
        uint64_t page_index = 0;
        PageLocation location = PageLocation::Resident;
        uint64_t last_access_tick = 0;
        std::vector<uint8_t> resident_data;
        std::vector<uint8_t> compressed_data;
        uint64_t backing_offset = 0;
        uint32_t backing_size = 0;
        bool backing_is_compressed = false;
    };

    struct Region {
        uint64_t base_vaddr = 0;
        uint64_t size_bytes = 0;
        std::vector<uint64_t> page_indices;
    };

    NtStatus ensure_resident(Page& page);
    NtStatus evict_specific_page(Page& page);
    void release_backing_slot(Page& page);
    [[nodiscard]] uint64_t find_lru_page(PageLocation loc) const;
    [[nodiscard]] uint64_t allocated_backing_bytes_locked() const;

    mutable std::mutex mutex_;
    VMemConfig config_;
    bool initialized_ = false;
    uint64_t next_vaddr_ = 0x0000000100000000ull;
    uint64_t next_page_index_ = 1;
    uint64_t tick_ = 1;
    uint64_t next_backing_offset_ = 0;
    uint64_t total_bytes_written_ = 0;
    uint64_t page_fault_recoveries_ = 0;
    uint64_t page_evictions_ = 0;
    std::string backing_fd_path_;
    int backing_fd_ = -1;

    std::unordered_map<uint64_t, Region> regions_;
    std::unordered_map<uint64_t, Page> pages_;
};

} // namespace ntbridge
