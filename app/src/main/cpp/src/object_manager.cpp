#include "ntbridge/object_manager.hpp"

#include <chrono>

namespace ntbridge {

NtStatus ObjectManager::register_object(std::shared_ptr<NtObject> obj, NtHandle& out_handle) {
    std::lock_guard<std::mutex> guard(table_mutex_);
    if (!obj->name.empty()) {
        if (namespace_.find(obj->name) != namespace_.end()) {
            return status::OBJECT_NAME_COLLISION;
        }
        namespace_[obj->name] = obj;
    }
    const NtHandle h = next_handle_++;
    handles_[h] = std::move(obj);
    ++total_created_;
    out_handle = h;
    return status::SUCCESS;
}

std::shared_ptr<NtObject> ObjectManager::lookup(NtHandle handle) const {
    std::lock_guard<std::mutex> guard(table_mutex_);
    const auto it = handles_.find(handle);
    return it == handles_.end() ? nullptr : it->second;
}

NtStatus ObjectManager::create_event(const std::string& name,
                                     bool manual_reset,
                                     bool initial_state,
                                     NtHandle& out_handle) {
    auto obj = std::make_shared<NtObject>(ObjectType::Event, name);
    obj->manual_reset = manual_reset;
    obj->signaled = initial_state;
    return register_object(std::move(obj), out_handle);
}

NtStatus ObjectManager::set_event(NtHandle handle) {
    auto obj = lookup(handle);
    if (!obj) return status::INVALID_HANDLE;
    if (obj->type != ObjectType::Event) return status::OBJECT_TYPE_MISMATCH;
    {
        std::lock_guard<std::mutex> guard(obj->lock);
        obj->signaled = true;
    }
    if (obj->manual_reset) {
        obj->cv.notify_all();
    } else {
        obj->cv.notify_one();
    }
    return status::SUCCESS;
}

NtStatus ObjectManager::reset_event(NtHandle handle) {
    auto obj = lookup(handle);
    if (!obj) return status::INVALID_HANDLE;
    if (obj->type != ObjectType::Event) return status::OBJECT_TYPE_MISMATCH;
    std::lock_guard<std::mutex> guard(obj->lock);
    obj->signaled = false;
    return status::SUCCESS;
}

NtStatus ObjectManager::create_mutex(const std::string& name,
                                     bool initial_owner,
                                     uint64_t thread_id,
                                     NtHandle& out_handle) {
    auto obj = std::make_shared<NtObject>(ObjectType::Mutex, name);
    if (initial_owner) {
        obj->owner_thread_id = thread_id;
        obj->recursion_count = 1;
        obj->signaled = false;
    } else {
        obj->signaled = true;
    }
    return register_object(std::move(obj), out_handle);
}

NtStatus ObjectManager::release_mutex(NtHandle handle, uint64_t thread_id) {
    auto obj = lookup(handle);
    if (!obj) return status::INVALID_HANDLE;
    if (obj->type != ObjectType::Mutex) return status::OBJECT_TYPE_MISMATCH;
    {
        std::lock_guard<std::mutex> guard(obj->lock);
        if (obj->owner_thread_id != thread_id || obj->recursion_count == 0) {
            return status::ACCESS_DENIED;
        }
        --obj->recursion_count;
        if (obj->recursion_count == 0) {
            obj->owner_thread_id = 0;
            obj->signaled = true;
        }
    }
    obj->cv.notify_one();
    return status::SUCCESS;
}

NtStatus ObjectManager::create_semaphore(const std::string& name,
                                         int32_t initial_count,
                                         int32_t max_count,
                                         NtHandle& out_handle) {
    if (max_count <= 0 || initial_count < 0 || initial_count > max_count) {
        return status::INVALID_PARAMETER;
    }
    auto obj = std::make_shared<NtObject>(ObjectType::Semaphore, name);
    obj->semaphore_count = initial_count;
    obj->semaphore_max = max_count;
    obj->signaled = initial_count > 0;
    return register_object(std::move(obj), out_handle);
}

NtStatus ObjectManager::release_semaphore(NtHandle handle,
                                          int32_t release_count,
                                          int32_t* prev_count) {
    if (release_count <= 0) return status::INVALID_PARAMETER;
    auto obj = lookup(handle);
    if (!obj) return status::INVALID_HANDLE;
    if (obj->type != ObjectType::Semaphore) return status::OBJECT_TYPE_MISMATCH;
    {
        std::lock_guard<std::mutex> guard(obj->lock);
        if (prev_count) *prev_count = obj->semaphore_count;
        if (obj->semaphore_count + release_count > obj->semaphore_max) {
            return status::INVALID_PARAMETER;
        }
        obj->semaphore_count += release_count;
        obj->signaled = true;
    }
    obj->cv.notify_all();
    return status::SUCCESS;
}

NtStatus ObjectManager::create_timer(const std::string& name,
                                     uint64_t due_ms,
                                     NtHandle& out_handle) {
    auto obj = std::make_shared<NtObject>(ObjectType::Timer, name);
    const auto now = std::chrono::steady_clock::now().time_since_epoch();
    obj->timer_due_ms = static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(now).count()) + due_ms;
    obj->signaled = (due_ms == 0);
    return register_object(std::move(obj), out_handle);
}

NtStatus ObjectManager::wait_single(NtHandle handle, uint64_t thread_id, uint32_t timeout_ms) {
    auto obj = lookup(handle);
    if (!obj) return status::INVALID_HANDLE;

    auto predicate = [&]() -> bool {
        switch (obj->type) {
            case ObjectType::Event:
                if (!obj->signaled) return false;
                if (!obj->manual_reset) obj->signaled = false;
                return true;
            case ObjectType::Mutex:
                if (obj->owner_thread_id == thread_id) {
                    ++obj->recursion_count;
                    return true;
                }
                if (obj->signaled && obj->owner_thread_id == 0) {
                    obj->owner_thread_id = thread_id;
                    obj->recursion_count = 1;
                    obj->signaled = false;
                    return true;
                }
                return false;
            case ObjectType::Semaphore:
                if (obj->semaphore_count > 0) {
                    --obj->semaphore_count;
                    obj->signaled = obj->semaphore_count > 0;
                    return true;
                }
                return false;
            case ObjectType::Timer: {
                const auto now = std::chrono::steady_clock::now().time_since_epoch();
                const uint64_t now_ms = static_cast<uint64_t>(
                    std::chrono::duration_cast<std::chrono::milliseconds>(now).count());
                if (now_ms >= obj->timer_due_ms) {
                    obj->signaled = true;
                    return true;
                }
                return false;
            }
            default:
                return obj->signaled;
        }
    };

    std::unique_lock<std::mutex> lock(obj->lock);
    if (predicate()) return status::WAIT_0;
    if (timeout_ms == 0) return status::TIMEOUT;
    if (obj->cv.wait_for(lock, std::chrono::milliseconds(timeout_ms), predicate)) {
        return status::WAIT_0;
    }
    return status::TIMEOUT;
}

NtStatus ObjectManager::open_named_object(const std::string& name,
                                          ObjectType expected_type,
                                          NtHandle& out_handle) {
    if (name.empty()) return status::OBJECT_PATH_INVALID;
    std::lock_guard<std::mutex> guard(table_mutex_);
    const auto it = namespace_.find(name);
    if (it == namespace_.end()) return status::OBJECT_NAME_NOT_FOUND;
    if (it->second->type != expected_type) return status::OBJECT_TYPE_MISMATCH;
    it->second->ref_count.fetch_add(1, std::memory_order_relaxed);
    const NtHandle h = next_handle_++;
    handles_[h] = it->second;
    ++total_created_;
    out_handle = h;
    return status::SUCCESS;
}

NtStatus ObjectManager::close_handle(NtHandle handle) {
    std::lock_guard<std::mutex> guard(table_mutex_);
    const auto it = handles_.find(handle);
    if (it == handles_.end()) return status::INVALID_HANDLE;
    auto obj = it->second;
    handles_.erase(it);
    ++total_closed_;
    const uint32_t remaining = obj->ref_count.fetch_sub(1, std::memory_order_relaxed) - 1;
    if (remaining == 0 && !obj->name.empty()) {
        namespace_.erase(obj->name);
    }
    return status::SUCCESS;
}

ObjectManagerStats ObjectManager::stats() const {
    std::lock_guard<std::mutex> guard(table_mutex_);
    return ObjectManagerStats{
        handles_.size(),
        namespace_.size(),
        total_created_,
        total_closed_,
    };
}

void ObjectManager::reset() {
    std::lock_guard<std::mutex> guard(table_mutex_);
    handles_.clear();
    namespace_.clear();
    next_handle_ = 0x100;
}

} // namespace ntbridge
