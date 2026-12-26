#pragma once

#include "ntbridge/nt_status.hpp"

#include <atomic>
#include <condition_variable>
#include <cstdint>
#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>

namespace ntbridge {

using NtHandle = uint64_t;
inline constexpr NtHandle INVALID_NT_HANDLE = 0;

enum class ObjectType : uint8_t {
    Event,
    Mutex,
    Semaphore,
    Timer,
    Process,
    Thread,
    Section,
};

struct NtObject {
    ObjectType type;
    std::string name;
    std::atomic<uint32_t> ref_count{1};

    // Synchronization state
    std::mutex lock;
    std::condition_variable cv;
    bool signaled = false;
    bool manual_reset = true;
    int32_t semaphore_count = 0;
    int32_t semaphore_max = 1;
    uint64_t owner_thread_id = 0;
    uint32_t recursion_count = 0;
    uint64_t timer_due_ms = 0;

    explicit NtObject(ObjectType t, std::string n = {})
        : type(t), name(std::move(n)) {}
};

struct ObjectManagerStats {
    size_t active_handles = 0;
    size_t named_objects = 0;
    uint64_t total_created = 0;
    uint64_t total_closed = 0;
};

class ObjectManager {
public:
    NtStatus create_event(const std::string& name, bool manual_reset, bool initial_state, NtHandle& out_handle);
    NtStatus set_event(NtHandle handle);
    NtStatus reset_event(NtHandle handle);

    NtStatus create_mutex(const std::string& name, bool initial_owner, uint64_t thread_id, NtHandle& out_handle);
    NtStatus release_mutex(NtHandle handle, uint64_t thread_id);

    NtStatus create_semaphore(const std::string& name, int32_t initial_count, int32_t max_count, NtHandle& out_handle);
    NtStatus release_semaphore(NtHandle handle, int32_t release_count, int32_t* prev_count = nullptr);

    NtStatus create_timer(const std::string& name, uint64_t due_ms, NtHandle& out_handle);

    NtStatus wait_single(NtHandle handle, uint64_t thread_id, uint32_t timeout_ms);
    NtStatus open_named_object(const std::string& name, ObjectType expected_type, NtHandle& out_handle);
    NtStatus close_handle(NtHandle handle);

    [[nodiscard]] ObjectManagerStats stats() const;
    void reset();

private:
    NtStatus register_object(std::shared_ptr<NtObject> obj, NtHandle& out_handle);
    std::shared_ptr<NtObject> lookup(NtHandle handle) const;

    mutable std::mutex table_mutex_;
    uint64_t next_handle_ = 0x100;
    std::unordered_map<NtHandle, std::shared_ptr<NtObject>> handles_;
    std::unordered_map<std::string, std::shared_ptr<NtObject>> namespace_;
    uint64_t total_created_ = 0;
    uint64_t total_closed_ = 0;
};

} // namespace ntbridge
