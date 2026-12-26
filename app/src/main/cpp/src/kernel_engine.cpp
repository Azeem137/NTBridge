#include "ntbridge/kernel_engine.hpp"
#include "ntbridge/logger.hpp"

#include <algorithm>
#include <cctype>

namespace ntbridge {

KernelEngine::KernelEngine() = default;

void KernelEngine::set_image_verified(bool verified, const std::string& image_label) {
    std::lock_guard<std::mutex> guard(mutex_);
    image_verified_ = verified;
    verified_image_label_ = verified ? image_label : "";
    if (!verified && running_) {
        running_ = false;
    }
    Logger::global().info("KernelEngine",
        verified ? ("Windows image verified: " + image_label)
                 : "Windows image verification cleared; runtime locked.");
}

bool KernelEngine::is_image_verified() const noexcept {
    std::lock_guard<std::mutex> guard(mutex_);
    return image_verified_;
}

NtStatus KernelEngine::initialize_runtime() {
    std::lock_guard<std::mutex> guard(mutex_);
    if (!image_verified_) {
        Logger::global().warn("KernelEngine",
            "Blocked runtime init: Windows-first verification gate not satisfied.");
        return status::ACCESS_DENIED;
    }
    running_ = true;
    registry_["HKLM\\SOFTWARE\\NTBridge\\Architecture"] = "ARM64";
    registry_["HKLM\\SOFTWARE\\NTBridge\\ExecutionMode"] = "NativeARM64UserspaceCompat";
    registry_["HKLM\\SOFTWARE\\NTBridge\\ActiveImage"] = verified_image_label_;
    Logger::global().info("KernelEngine",
        "NTBridge Kernel Compatibility Engine initialized (userspace subset, zero root).");
    return status::SUCCESS;
}

void KernelEngine::shutdown_runtime() {
    std::lock_guard<std::mutex> guard(mutex_);
    running_ = false;
    for (auto& [pid, proc] : processes_) {
        if (proc.state != ProcessState::Terminated) {
            proc.state = ProcessState::Terminated;
        }
    }
    for (auto& [tid, th] : threads_) {
        th.terminated = true;
    }
    object_manager_.reset();
    Logger::global().info("KernelEngine", "NTBridge Kernel Compatibility Engine shut down.");
}

bool KernelEngine::is_running() const noexcept {
    std::lock_guard<std::mutex> guard(mutex_);
    return running_;
}

NtStatus KernelEngine::create_process(const std::string& image_name,
                                      const std::string& command_line,
                                      const std::string& working_dir,
                                      uint64_t& out_pid) {
    std::lock_guard<std::mutex> guard(mutex_);
    if (!running_) return status::ACCESS_DENIED;
    if (image_name.empty()) return status::INVALID_PARAMETER;

    const uint64_t pid = next_pid_++;
    ProcessInfo info;
    info.pid = pid;
    info.image_name = image_name;
    info.command_line = command_line;
    info.working_dir = working_dir.empty() ? "C:\\" : working_dir;
    info.state = ProcessState::Running;
    info.env["OS"] = "Windows_NT";
    info.env["PROCESSOR_ARCHITECTURE"] = "ARM64";
    info.env["SystemRoot"] = "C:\\Windows";
    info.env["USERPROFILE"] = "C:\\Users\\NTBridge";
    info.thread_count = 1;

    const uint64_t main_tid = next_tid_++;
    threads_[main_tid] = ThreadInfo{main_tid, pid, false, 0, {}};
    processes_[pid] = std::move(info);
    out_pid = pid;
    Logger::global().info("Process", "Created PID " + std::to_string(pid) + " (" + image_name + ")");
    return status::SUCCESS;
}

NtStatus KernelEngine::terminate_process(uint64_t pid, int32_t exit_code) {
    std::lock_guard<std::mutex> guard(mutex_);
    auto it = processes_.find(pid);
    if (it == processes_.end()) return status::INVALID_HANDLE;
    it->second.state = ProcessState::Terminated;
    it->second.exit_code = exit_code;
    for (auto& [tid, th] : threads_) {
        if (th.pid == pid) {
            th.terminated = true;
            th.exit_code = exit_code;
        }
    }
    Logger::global().info("Process", "Terminated PID " + std::to_string(pid));
    return status::SUCCESS;
}

NtStatus KernelEngine::create_thread(uint64_t pid, uint64_t& out_tid) {
    std::lock_guard<std::mutex> guard(mutex_);
    auto it = processes_.find(pid);
    if (it == processes_.end() || it->second.state == ProcessState::Terminated) {
        return status::INVALID_HANDLE;
    }
    const uint64_t tid = next_tid_++;
    threads_[tid] = ThreadInfo{tid, pid, false, 0, {}};
    ++it->second.thread_count;
    out_tid = tid;
    return status::SUCCESS;
}

NtStatus KernelEngine::set_tls_value(uint64_t tid, uint32_t slot, uint64_t value) {
    std::lock_guard<std::mutex> guard(mutex_);
    auto it = threads_.find(tid);
    if (it == threads_.end() || it->second.terminated) return status::INVALID_HANDLE;
    it->second.tls_slots[slot] = value;
    return status::SUCCESS;
}

NtStatus KernelEngine::get_tls_value(uint64_t tid, uint32_t slot, uint64_t& out_value) {
    std::lock_guard<std::mutex> guard(mutex_);
    auto it = threads_.find(tid);
    if (it == threads_.end()) return status::INVALID_HANDLE;
    const auto sit = it->second.tls_slots.find(slot);
    out_value = (sit == it->second.tls_slots.end()) ? 0 : sit->second;
    return status::SUCCESS;
}

std::vector<ProcessInfo> KernelEngine::list_processes() const {
    std::lock_guard<std::mutex> guard(mutex_);
    std::vector<ProcessInfo> result;
    result.reserve(processes_.size());
    for (const auto& [_, info] : processes_) {
        result.push_back(info);
    }
    return result;
}

NtStatus KernelEngine::dispatch_syscall(SyscallId id, uint64_t arg0, uint64_t arg1, uint64_t arg2) {
    {
        std::lock_guard<std::mutex> guard(mutex_);
        if (!running_) return status::ACCESS_DENIED;
        ++syscalls_dispatched_;
    }

    switch (id) {
        case SyscallId::NtSetEvent:
            return object_manager_.set_event(arg0);
        case SyscallId::NtResetEvent:
            return object_manager_.reset_event(arg0);
        case SyscallId::NtReleaseMutant:
            return object_manager_.release_mutex(arg0, arg1);
        case SyscallId::NtReleaseSemaphore:
            return object_manager_.release_semaphore(arg0, static_cast<int32_t>(arg1), nullptr);
        case SyscallId::NtWaitForSingleObj:
            return object_manager_.wait_single(arg0, arg1, static_cast<uint32_t>(arg2));
        case SyscallId::NtClose:
            return object_manager_.close_handle(arg0);
        case SyscallId::NtTerminateProcess:
            return terminate_process(arg0, static_cast<int32_t>(arg1));
        case SyscallId::NtQuerySystemInfo:
            return status::SUCCESS;
        case SyscallId::NtCreateEvent:
        case SyscallId::NtCreateMutant:
        case SyscallId::NtCreateSemaphore:
        case SyscallId::NtAllocateVirtual:
            // Creation calls use strongly-typed methods directly for safety
            return status::NOT_SUPPORTED;
        default:
            return status::NOT_IMPLEMENTED;
    }
}

NtStatus KernelEngine::reg_set_value(const std::string& key_path,
                                     const std::string& value_name,
                                     const std::string& data) {
    if (key_path.empty() || value_name.empty()) return status::INVALID_PARAMETER;
    std::lock_guard<std::mutex> guard(mutex_);
    registry_[key_path + "\\" + value_name] = data;
    return status::SUCCESS;
}

NtStatus KernelEngine::reg_get_value(const std::string& key_path,
                                     const std::string& value_name,
                                     std::string& out_data) const {
    if (key_path.empty() || value_name.empty()) return status::INVALID_PARAMETER;
    std::lock_guard<std::mutex> guard(mutex_);
    const auto it = registry_.find(key_path + "\\" + value_name);
    if (it == registry_.end()) return status::OBJECT_NAME_NOT_FOUND;
    out_data = it->second;
    return status::SUCCESS;
}

NtStatus KernelEngine::map_drive(char letter, const std::string& host_dir) {
    const char upper = static_cast<char>(std::toupper(static_cast<unsigned char>(letter)));
    if (upper < 'A' || upper > 'Z' || host_dir.empty()) {
        return status::INVALID_PARAMETER;
    }
    std::lock_guard<std::mutex> guard(mutex_);
    drive_map_[upper] = host_dir;
    return status::SUCCESS;
}

NtStatus KernelEngine::resolve_windows_path(const std::string& win_path,
                                            std::string& out_host_path) const {
    if (win_path.size() < 2 || win_path[1] != ':') {
        return status::OBJECT_PATH_INVALID;
    }
    const char upper = static_cast<char>(std::toupper(static_cast<unsigned char>(win_path[0])));
    std::lock_guard<std::mutex> guard(mutex_);
    const auto it = drive_map_.find(upper);
    if (it == drive_map_.end()) return status::NO_SUCH_FILE;

    std::string rel = win_path.substr(2);
    std::replace(rel.begin(), rel.end(), '\\', '/');
    // Reject path traversal escaping virtual drive root
    if (rel.find("..") != std::string::npos) {
        return status::ACCESS_DENIED;
    }
    while (!rel.empty() && rel.front() == '/') rel.erase(rel.begin());

    out_host_path = it->second;
    if (!out_host_path.empty() && out_host_path.back() != '/') {
        out_host_path.push_back('/');
    }
    out_host_path += rel;
    return status::SUCCESS;
}

std::vector<ApiCompatEntry> KernelEngine::compatibility_matrix() {
    return {
        {"NTDLL",    "NTSTATUS / Handle / Named Namespace", CompatLevel::Implemented,  "Refcounted userspace object table"},
        {"NTDLL",    "NtCreateEvent / NtSetEvent / Wait",   CompatLevel::Implemented,  "Manual & auto-reset events"},
        {"NTDLL",    "NtCreateMutant / NtReleaseMutant",    CompatLevel::Implemented,  "Recursive mutex with ownership checks"},
        {"NTDLL",    "NtCreateSemaphore / Release",         CompatLevel::Implemented,  "Bounded counting semaphores"},
        {"NTDLL",    "NtAllocateVirtualMemory (Runtime)",   CompatLevel::Partial,      "Backed by NTBridge VirtualMemoryEngine"},
        {"Kernel32", "Process & Thread Lifecycle / TLS",    CompatLevel::Partial,      "Logical tracking; host POSIX execution planned"},
        {"Kernel32", "Virtual Filesystem (C:, D:, E:)",     CompatLevel::Implemented,  "App-private sandbox with traversal protection"},
        {"Advapi32", "Virtual Registry (HKLM / HKCU)",      CompatLevel::Partial,      "In-memory key/value subset"},
        {"PE Loader","ARM64 PE32+ Header/Import/Reloc",     CompatLevel::Implemented,  "Validator & layout parser; W^X exec pending"},
        {"PE Loader","x86 / x64 Binary Translation",        CompatLevel::Unsupported,  "Zero CPU emulation policy for native ARM64"},
        {"Graphics", "Vulkan Hardware Capability Probe",    CompatLevel::Implemented,  "Reads real libvulkan.so loader & extensions"},
        {"Graphics", "Direct3D (DXVK / vkd3d-proton)",      CompatLevel::NotDeveloped, "Modular optional download planned"},
        {"GUI",      "User32 / GDI Windowing",              CompatLevel::NotDeveloped, "Requires surface compositor bridge"},
        {"Audio",    "WASAPI → AAudio / AudioTrack",        CompatLevel::Experimental, "Android AudioManager capability probe active"},
        {"VM",       "Hardware Hypervisor (KVM / AVF)",     CompatLevel::Unsupported,  "Unavailable on unrooted retail SD870 firmware"},
    };
}

KernelStats KernelEngine::stats() const {
    std::lock_guard<std::mutex> guard(mutex_);
    size_t active_procs = 0;
    for (const auto& [_, p] : processes_) {
        if (p.state != ProcessState::Terminated) ++active_procs;
    }
    size_t active_threads = 0;
    for (const auto& [_, t] : threads_) {
        if (!t.terminated) ++active_threads;
    }
    return KernelStats{
        active_procs,
        active_threads,
        registry_.size(),
        drive_map_.size(),
        syscalls_dispatched_,
        object_manager_.stats(),
    };
}

} // namespace ntbridge
