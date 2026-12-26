#pragma once

#include "ntbridge/nt_status.hpp"
#include "ntbridge/object_manager.hpp"

#include <cstdint>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

namespace ntbridge {

enum class CompatLevel : uint8_t {
    Implemented,
    Partial,
    Experimental,
    Unsupported,
    NotDeveloped,
};

struct ApiCompatEntry {
    std::string subsystem;
    std::string api_name;
    CompatLevel level;
    std::string notes;
};

enum class ProcessState : uint8_t {
    Created,
    Running,
    Suspended,
    Terminated,
};

struct ProcessInfo {
    uint64_t pid = 0;
    std::string image_name;
    std::string command_line;
    std::string working_dir;
    ProcessState state = ProcessState::Created;
    int32_t exit_code = 0;
    uint64_t thread_count = 0;
    std::unordered_map<std::string, std::string> env;
};

struct ThreadInfo {
    uint64_t tid = 0;
    uint64_t pid = 0;
    bool terminated = false;
    int32_t exit_code = 0;
    std::unordered_map<uint32_t, uint64_t> tls_slots;
};

enum class SyscallId : uint32_t {
    NtCreateEvent       = 0x0048,
    NtSetEvent          = 0x000E,
    NtResetEvent        = 0x0065,
    NtCreateMutant      = 0x00A1,
    NtReleaseMutant     = 0x001D,
    NtCreateSemaphore   = 0x00C2,
    NtReleaseSemaphore  = 0x0022,
    NtWaitForSingleObj  = 0x0004,
    NtClose             = 0x000F,
    NtQuerySystemInfo   = 0x0036,
    NtAllocateVirtual   = 0x0018,
    NtTerminateProcess  = 0x002C,
};

struct KernelStats {
    size_t active_processes = 0;
    size_t active_threads = 0;
    size_t registry_keys = 0;
    size_t vfs_mappings = 0;
    uint64_t syscalls_dispatched = 0;
    ObjectManagerStats objects;
};

class KernelEngine {
public:
    KernelEngine();

    // Windows-first gate: refuses environment startup unless image verified
    void set_image_verified(bool verified, const std::string& image_label = "");
    [[nodiscard]] bool is_image_verified() const noexcept;

    // Lifecycle
    NtStatus initialize_runtime();
    void shutdown_runtime();
    [[nodiscard]] bool is_running() const noexcept;

    // Process & thread management
    NtStatus create_process(const std::string& image_name,
                            const std::string& command_line,
                            const std::string& working_dir,
                            uint64_t& out_pid);
    NtStatus terminate_process(uint64_t pid, int32_t exit_code);
    NtStatus create_thread(uint64_t pid, uint64_t& out_tid);
    NtStatus set_tls_value(uint64_t tid, uint32_t slot, uint64_t value);
    NtStatus get_tls_value(uint64_t tid, uint32_t slot, uint64_t& out_value);
    [[nodiscard]] std::vector<ProcessInfo> list_processes() const;

    // Syscall dispatch
    NtStatus dispatch_syscall(SyscallId id, uint64_t arg0 = 0, uint64_t arg1 = 0, uint64_t arg2 = 0);

    // Lightweight virtual registry subset (HKLM / HKCU)
    NtStatus reg_set_value(const std::string& key_path, const std::string& value_name, const std::string& data);
    NtStatus reg_get_value(const std::string& key_path, const std::string& value_name, std::string& out_data) const;

    // Userspace Virtual Filesystem drive mapping (C:, D:, E: -> app-private paths)
    NtStatus map_drive(char letter, const std::string& host_dir);
    NtStatus resolve_windows_path(const std::string& win_path, std::string& out_host_path) const;

    // Direct access to NT object manager
    ObjectManager& objects() { return object_manager_; }
    const ObjectManager& objects() const { return object_manager_; }

    // Honest compatibility matrix
    [[nodiscard]] static std::vector<ApiCompatEntry> compatibility_matrix();
    [[nodiscard]] KernelStats stats() const;

private:
    mutable std::mutex mutex_;
    bool image_verified_ = false;
    bool running_ = false;
    std::string verified_image_label_;

    uint64_t next_pid_ = 1000;
    uint64_t next_tid_ = 2000;
    uint64_t syscalls_dispatched_ = 0;

    std::unordered_map<uint64_t, ProcessInfo> processes_;
    std::unordered_map<uint64_t, ThreadInfo> threads_;
    std::unordered_map<std::string, std::string> registry_;
    std::unordered_map<char, std::string> drive_map_;
    ObjectManager object_manager_;
};

} // namespace ntbridge
