#include "ntbridge/logger.hpp"

#include <chrono>

namespace ntbridge {

Logger::Logger(size_t max_entries) : max_entries_(max_entries > 0 ? max_entries : 128) {}

void Logger::log(LogLevel level, const std::string& subsystem, const std::string& message) {
    const auto now = std::chrono::system_clock::now().time_since_epoch();
    const uint64_t ms = static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(now).count());

    std::lock_guard<std::mutex> guard(mutex_);
    if (entries_.size() >= max_entries_) {
        entries_.pop_front();
    }
    entries_.push_back(LogEntry{ms, level, subsystem, message});
}

void Logger::debug(const std::string& subsystem, const std::string& message) {
    log(LogLevel::Debug, subsystem, message);
}

void Logger::info(const std::string& subsystem, const std::string& message) {
    log(LogLevel::Info, subsystem, message);
}

void Logger::warn(const std::string& subsystem, const std::string& message) {
    log(LogLevel::Warn, subsystem, message);
}

void Logger::error(const std::string& subsystem, const std::string& message) {
    log(LogLevel::Error, subsystem, message);
}

std::vector<LogEntry> Logger::snapshot() const {
    std::lock_guard<std::mutex> guard(mutex_);
    return {entries_.begin(), entries_.end()};
}

void Logger::clear() {
    std::lock_guard<std::mutex> guard(mutex_);
    entries_.clear();
}

Logger& Logger::global() {
    static Logger instance(512);
    return instance;
}

} // namespace ntbridge
