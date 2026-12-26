#include "ntbridge/vmem_engine.hpp"
#include "ntbridge/hardware_probe.hpp"
#include "ntbridge/logger.hpp"

#include <algorithm>
#include <cstring>
#include <fcntl.h>
#include <unistd.h>

namespace ntbridge {

VirtualMemoryEngine::VirtualMemoryEngine(VMemConfig config)
    : config_(std::move(config)) {
    if (config_.page_size_bytes < 512) config_.page_size_bytes = 4096;
    if (config_.max_resident_pages == 0) config_.max_resident_pages = 16;
}

VirtualMemoryEngine::~VirtualMemoryEngine() {
    shutdown_and_cleanup();
}

NtStatus VirtualMemoryEngine::initialize() {
    std::lock_guard<std::mutex> guard(mutex_);
    if (initialized_) return status::SUCCESS;

    if (!config_.backing_file_path.empty()) {
        backing_fd_path_ = config_.backing_file_path;
        backing_fd_ = ::open(backing_fd_path_.c_str(), O_RDWR | O_CREAT | O_TRUNC, 0600);
        if (backing_fd_ < 0) {
            Logger::global().warn("VMem", "Could not open backing store file; paging disabled.");
        }
    }
    initialized_ = true;
    Logger::global().info("VMem", "VirtualMemoryEngine initialized (userspace, zero root).");
    return status::SUCCESS;
}

void VirtualMemoryEngine::shutdown_and_cleanup() {
    std::lock_guard<std::mutex> guard(mutex_);
    regions_.clear();
    pages_.clear();
    if (backing_fd_ >= 0) {
        ::close(backing_fd_);
        backing_fd_ = -1;
    }
    if (!backing_fd_path_.empty()) {
        ::unlink(backing_fd_path_.c_str());
    }
    next_backing_offset_ = 0;
    initialized_ = false;
}

// Compact deterministic RLE block codec:
// Header byte: 0x00 = raw literal follows, 0x01 = encoded [count(1..255), byte] runs
std::vector<uint8_t> VirtualMemoryEngine::compress_block(const std::vector<uint8_t>& input) {
    if (input.empty()) return {};
    std::vector<uint8_t> encoded;
    encoded.reserve(input.size() + 1);
    encoded.push_back(0x01);

    size_t i = 0;
    while (i < input.size()) {
        uint8_t run = 1;
        while (run < 255 && i + run < input.size() && input[i + run] == input[i]) {
            ++run;
        }
        encoded.push_back(run);
        encoded.push_back(input[i]);
        i += run;
        if (encoded.size() >= input.size() + 1) {
            // Fall back to raw storage if compression expands data
            std::vector<uint8_t> raw;
            raw.reserve(input.size() + 1);
            raw.push_back(0x00);
            raw.insert(raw.end(), input.begin(), input.end());
            return raw;
        }
    }
    return encoded;
}

bool VirtualMemoryEngine::decompress_block(const std::vector<uint8_t>& input,
                                           size_t expected_size,
                                           std::vector<uint8_t>& output) {
    output.clear();
    if (input.empty()) return expected_size == 0;
    const uint8_t tag = input[0];
    if (tag == 0x00) {
        if (input.size() - 1 != expected_size) return false;
        output.assign(input.begin() + 1, input.end());
        return true;
    }
    if (tag == 0x01) {
        output.reserve(expected_size);
        for (size_t i = 1; i + 1 < input.size(); i += 2) {
            const uint8_t run = input[i];
            const uint8_t val = input[i + 1];
            if (output.size() + run > expected_size) return false;
            output.insert(output.end(), run, val);
        }
        return output.size() == expected_size;
    }
    return false;
}

NtStatus VirtualMemoryEngine::allocate_region(uint64_t size_bytes, uint64_t& out_vaddr) {
    std::lock_guard<std::mutex> guard(mutex_);
    if (!initialized_) return status::UNSUCCESSFUL;
    if (size_bytes == 0) return status::INVALID_PARAMETER;

    const uint64_t ps = config_.page_size_bytes;
    const uint64_t num_pages = (size_bytes + ps - 1) / ps;
    const uint64_t aligned_size = num_pages * ps;
    const uint64_t base = next_vaddr_;
    next_vaddr_ += aligned_size;

    Region reg;
    reg.base_vaddr = base;
    reg.size_bytes = aligned_size;
    reg.page_indices.reserve(static_cast<size_t>(num_pages));

    for (uint64_t i = 0; i < num_pages; ++i) {
        const uint64_t idx = next_page_index_++;
        Page page;
        page.page_index = idx;
        page.location = PageLocation::Resident;
        page.last_access_tick = tick_++;
        page.resident_data.assign(static_cast<size_t>(ps), 0);
        pages_[idx] = std::move(page);
        reg.page_indices.push_back(idx);
    }

    regions_[base] = std::move(reg);
    out_vaddr = base;

    // Gentle adaptive pressure management when resident pages exceed budget
    size_t resident = 0;
    for (const auto& [_, p] : pages_) {
        if (p.location == PageLocation::Resident) ++resident;
    }
    while (resident > config_.max_resident_pages) {
        const uint64_t lru = find_lru_page(PageLocation::Resident);
        if (lru == 0) break;
        auto& victim = pages_[lru];
        if (config_.enable_compression) {
            victim.compressed_data = compress_block(victim.resident_data);
            victim.resident_data.clear();
            victim.resident_data.shrink_to_fit();
            victim.location = PageLocation::Compressed;
        } else {
            if (!nt_success(evict_specific_page(victim))) break;
        }
        --resident;
    }
    return status::SUCCESS;
}

NtStatus VirtualMemoryEngine::free_region(uint64_t vaddr) {
    std::lock_guard<std::mutex> guard(mutex_);
    auto it = regions_.find(vaddr);
    if (it == regions_.end()) return status::INVALID_PARAMETER;
    for (uint64_t idx : it->second.page_indices) {
        auto pit = pages_.find(idx);
        if (pit != pages_.end()) {
            release_backing_slot(pit->second);
            pages_.erase(pit);
        }
    }
    regions_.erase(it);
    return status::SUCCESS;
}

NtStatus VirtualMemoryEngine::write_bytes(uint64_t vaddr, const std::vector<uint8_t>& data) {
    std::lock_guard<std::mutex> guard(mutex_);
    if (!initialized_) return status::UNSUCCESSFUL;

    for (auto& [base, reg] : regions_) {
        if (vaddr >= base && vaddr < base + reg.size_bytes) {
            const uint64_t rel = vaddr - base;
            if (rel + data.size() > reg.size_bytes) return status::BUFFER_TOO_SMALL;
            const uint64_t ps = config_.page_size_bytes;
            size_t written = 0;
            while (written < data.size()) {
                const uint64_t page_slot = (rel + written) / ps;
                const size_t page_off = static_cast<size_t>((rel + written) % ps);
                const size_t chunk = std::min<size_t>(data.size() - written,
                                                      static_cast<size_t>(ps) - page_off);
                auto& page = pages_[reg.page_indices[static_cast<size_t>(page_slot)]];
                const NtStatus st = ensure_resident(page);
                if (!nt_success(st)) return st;
                std::memcpy(page.resident_data.data() + page_off, data.data() + written, chunk);
                page.last_access_tick = tick_++;
                written += chunk;
            }
            return status::SUCCESS;
        }
    }
    return status::INVALID_PARAMETER;
}

NtStatus VirtualMemoryEngine::read_bytes(uint64_t vaddr, size_t len, std::vector<uint8_t>& out_data) {
    std::lock_guard<std::mutex> guard(mutex_);
    if (!initialized_) return status::UNSUCCESSFUL;
    out_data.clear();

    for (auto& [base, reg] : regions_) {
        if (vaddr >= base && vaddr < base + reg.size_bytes) {
            const uint64_t rel = vaddr - base;
            if (rel + len > reg.size_bytes) return status::BUFFER_TOO_SMALL;
            out_data.resize(len);
            const uint64_t ps = config_.page_size_bytes;
            size_t copied = 0;
            while (copied < len) {
                const uint64_t page_slot = (rel + copied) / ps;
                const size_t page_off = static_cast<size_t>((rel + copied) % ps);
                const size_t chunk = std::min<size_t>(len - copied,
                                                      static_cast<size_t>(ps) - page_off);
                auto& page = pages_[reg.page_indices[static_cast<size_t>(page_slot)]];
                const NtStatus st = ensure_resident(page);
                if (!nt_success(st)) return st;
                std::memcpy(out_data.data() + copied, page.resident_data.data() + page_off, chunk);
                page.last_access_tick = tick_++;
                copied += chunk;
            }
            return status::SUCCESS;
        }
    }
    return status::INVALID_PARAMETER;
}

NtStatus VirtualMemoryEngine::compress_lru_page() {
    std::lock_guard<std::mutex> guard(mutex_);
    const uint64_t idx = find_lru_page(PageLocation::Resident);
    if (idx == 0) return status::NO_MEMORY;
    auto& page = pages_[idx];
    page.compressed_data = compress_block(page.resident_data);
    page.resident_data.clear();
    page.resident_data.shrink_to_fit();
    page.location = PageLocation::Compressed;
    return status::SUCCESS;
}

NtStatus VirtualMemoryEngine::evict_lru_page_to_storage() {
    std::lock_guard<std::mutex> guard(mutex_);
    uint64_t idx = find_lru_page(PageLocation::Compressed);
    if (idx == 0) idx = find_lru_page(PageLocation::Resident);
    if (idx == 0) return status::NO_MEMORY;
    return evict_specific_page(pages_[idx]);
}

NtStatus VirtualMemoryEngine::evict_specific_page(Page& page) {
    if (backing_fd_ < 0) return status::NOT_SUPPORTED;
    std::vector<uint8_t> payload;
    bool is_comp = false;
    if (page.location == PageLocation::Compressed) {
        payload = page.compressed_data;
        is_comp = true;
    } else if (config_.enable_compression) {
        payload = compress_block(page.resident_data);
        is_comp = true;
    } else {
        payload = page.resident_data;
        is_comp = false;
    }

    if (allocated_backing_bytes_locked() + payload.size() > config_.storage_quota_bytes) {
        return status::DISK_FULL;
    }
    if (total_bytes_written_ + payload.size() > config_.write_budget_bytes) {
        return status::DISK_FULL;
    }

    const uint64_t offset = next_backing_offset_;
    const ssize_t w = ::pwrite(backing_fd_, payload.data(), payload.size(), static_cast<off_t>(offset));
    if (w != static_cast<ssize_t>(payload.size())) {
        return status::UNSUCCESSFUL;
    }

    next_backing_offset_ += payload.size();
    total_bytes_written_ += payload.size();
    page.backing_offset = offset;
    page.backing_size = static_cast<uint32_t>(payload.size());
    page.backing_is_compressed = is_comp;
    page.resident_data.clear();
    page.resident_data.shrink_to_fit();
    page.compressed_data.clear();
    page.compressed_data.shrink_to_fit();
    page.location = PageLocation::BackingStore;
    ++page_evictions_;
    return status::SUCCESS;
}

NtStatus VirtualMemoryEngine::ensure_resident(Page& page) {
    if (page.location == PageLocation::Resident) return status::SUCCESS;

    if (page.location == PageLocation::Compressed) {
        std::vector<uint8_t> restored;
        if (!decompress_block(page.compressed_data, config_.page_size_bytes, restored)) {
            return status::UNSUCCESSFUL;
        }
        page.resident_data = std::move(restored);
        page.compressed_data.clear();
        page.compressed_data.shrink_to_fit();
        page.location = PageLocation::Resident;
        ++page_fault_recoveries_;
        return status::SUCCESS;
    }

    // BackingStore recovery
    if (backing_fd_ < 0 || page.backing_size == 0) return status::UNSUCCESSFUL;
    std::vector<uint8_t> payload(page.backing_size);
    const ssize_t r = ::pread(backing_fd_, payload.data(), payload.size(),
                              static_cast<off_t>(page.backing_offset));
    if (r != static_cast<ssize_t>(payload.size())) {
        return status::UNSUCCESSFUL;
    }
    if (page.backing_is_compressed) {
        std::vector<uint8_t> restored;
        if (!decompress_block(payload, config_.page_size_bytes, restored)) {
            return status::UNSUCCESSFUL;
        }
        page.resident_data = std::move(restored);
    } else {
        page.resident_data = std::move(payload);
    }
    release_backing_slot(page);
    page.location = PageLocation::Resident;
    ++page_fault_recoveries_;
    return status::SUCCESS;
}

void VirtualMemoryEngine::release_backing_slot(Page& page) {
    page.backing_offset = 0;
    page.backing_size = 0;
    page.backing_is_compressed = false;
}

uint64_t VirtualMemoryEngine::find_lru_page(PageLocation loc) const {
    uint64_t best_idx = 0;
    uint64_t best_tick = UINT64_MAX;
    for (const auto& [idx, p] : pages_) {
        if (p.location == loc && p.last_access_tick < best_tick) {
            best_tick = p.last_access_tick;
            best_idx = idx;
        }
    }
    return best_idx;
}

uint64_t VirtualMemoryEngine::allocated_backing_bytes_locked() const {
    uint64_t total = 0;
    for (const auto& [_, p] : pages_) {
        if (p.location == PageLocation::BackingStore) {
            total += p.backing_size;
        }
    }
    return total;
}

NtStatus VirtualMemoryEngine::update_quota(uint64_t new_quota_bytes) {
    std::lock_guard<std::mutex> guard(mutex_);
    if (new_quota_bytes < 4ull * 1024 * 1024) return status::INVALID_PARAMETER;
    config_.storage_quota_bytes = new_quota_bytes;
    return status::SUCCESS;
}

NtStatus VirtualMemoryEngine::update_write_budget(uint64_t new_budget_bytes) {
    std::lock_guard<std::mutex> guard(mutex_);
    if (new_budget_bytes < 16ull * 1024 * 1024) return status::INVALID_PARAMETER;
    config_.write_budget_bytes = new_budget_bytes;
    return status::SUCCESS;
}

MemoryStatsSnapshot VirtualMemoryEngine::stats() const {
    std::lock_guard<std::mutex> guard(mutex_);
    const MemoryHardwareInfo host = HardwareProbe::probe_memory();

    MemoryStatsSnapshot snap;
    snap.host_physical_ram_bytes = host.total_ram_bytes;
    snap.host_available_ram_bytes = host.available_ram_bytes;
    snap.storage_quota_bytes = config_.storage_quota_bytes;
    snap.total_bytes_written = total_bytes_written_;
    snap.write_budget_bytes = config_.write_budget_bytes;
    snap.page_size_bytes = config_.page_size_bytes;
    snap.page_fault_recoveries = page_fault_recoveries_;
    snap.page_evictions = page_evictions_;

    for (const auto& [_, r] : regions_) {
        snap.virtual_address_space_bytes += r.size_bytes;
    }
    for (const auto& [_, p] : pages_) {
        switch (p.location) {
            case PageLocation::Resident:
                ++snap.resident_pages;
                snap.runtime_allocated_bytes += p.resident_data.size();
                break;
            case PageLocation::Compressed:
                ++snap.compressed_pages;
                snap.compressed_bytes += p.compressed_data.size();
                break;
            case PageLocation::BackingStore:
                ++snap.backing_pages;
                snap.storage_backed_bytes += p.backing_size;
                break;
        }
    }
    snap.low_space_warning = (snap.storage_backed_bytes * 10 >= config_.storage_quota_bytes * 8);
    snap.write_budget_reached = (total_bytes_written_ >= config_.write_budget_bytes);
    return snap;
}

} // namespace ntbridge
