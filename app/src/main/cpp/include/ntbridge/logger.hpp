#pragma once

#include <cstdint>
#include <deque>
#include <mutex>
#include <string>
#include <vector>

namespace ntbridge {

enum class LogLevel : uint8_t {
    Debug = 0,
    Info  = 1,
    Warn  = 2,
    Error = 3,
};

struct LogEntry {
    uint64_t timestamp_ms = 0;
    LogLevel level = LogLevel::Info;
    std::string subsystem;
    std::string message;
};

class Logger {
public:
    explicit Logger(size_t max_entries = 512);

    void log(LogLevel level, const std::string& subsystem, const std::string& message);
    void debug(const std::string& subsystem, const std::string& message);
    void info(const std::string& subsystem, const std::string& message);
    void warn(const std::string& subsystem, const std::string& message);
    void error(const std::string& subsystem, const std::string& message);

    [[nodiscard]] std::vector<LogEntry> snapshot() const;
    void clear();

    static Logger& global();

private:
    size_t max_entries_;
    mutable std::mutex mutex_;
    std::deque<LogEntry> entries_;
};

} // namespace ntbridge
