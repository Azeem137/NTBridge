#pragma once

#include <cstdint>
#include <string_view>

namespace ntbridge {

using NtStatus = uint32_t;

namespace status {
inline constexpr NtStatus SUCCESS                  = 0x00000000u;
inline constexpr NtStatus WAIT_0                   = 0x00000000u;
inline constexpr NtStatus TIMEOUT                  = 0x00000102u;
inline constexpr NtStatus PENDING                  = 0x00000103u;
inline constexpr NtStatus UNSUCCESSFUL             = 0xC0000001u;
inline constexpr NtStatus NOT_IMPLEMENTED          = 0xC0000002u;
inline constexpr NtStatus INVALID_INFO_CLASS       = 0xC0000003u;
inline constexpr NtStatus INVALID_HANDLE           = 0xC0000008u;
inline constexpr NtStatus INVALID_PARAMETER        = 0xC000000Du;
inline constexpr NtStatus NO_SUCH_FILE             = 0xC000000Fu;
inline constexpr NtStatus NO_MEMORY                = 0xC0000017u;
inline constexpr NtStatus ACCESS_DENIED            = 0xC0000022u;
inline constexpr NtStatus BUFFER_TOO_SMALL         = 0xC0000023u;
inline constexpr NtStatus OBJECT_NAME_NOT_FOUND    = 0xC0000034u;
inline constexpr NtStatus OBJECT_NAME_COLLISION    = 0xC0000035u;
inline constexpr NtStatus OBJECT_PATH_INVALID      = 0xC0000039u;
inline constexpr NtStatus OBJECT_TYPE_MISMATCH     = 0xC0000024u;
inline constexpr NtStatus SHARING_VIOLATION        = 0xC0000043u;
inline constexpr NtStatus INVALID_IMAGE_FORMAT     = 0xC000007Bu;
inline constexpr NtStatus DISK_FULL                = 0xC000007Fu;
inline constexpr NtStatus NOT_SUPPORTED            = 0xC00000BBu;
inline constexpr NtStatus INVALID_IMAGE_HASH       = 0xC0000428u;
inline constexpr NtStatus ARCHITECTURE_MISMATCH    = 0xC0000108u;
} // namespace status

[[nodiscard]] constexpr bool nt_success(NtStatus s) noexcept {
    return (s & 0x80000000u) == 0u;
}

[[nodiscard]] constexpr std::string_view nt_status_name(NtStatus s) noexcept {
    switch (s) {
        case status::SUCCESS:               return "STATUS_SUCCESS";
        case status::TIMEOUT:               return "STATUS_TIMEOUT";
        case status::PENDING:               return "STATUS_PENDING";
        case status::UNSUCCESSFUL:          return "STATUS_UNSUCCESSFUL";
        case status::NOT_IMPLEMENTED:       return "STATUS_NOT_IMPLEMENTED";
        case status::INVALID_INFO_CLASS:    return "STATUS_INVALID_INFO_CLASS";
        case status::INVALID_HANDLE:        return "STATUS_INVALID_HANDLE";
        case status::INVALID_PARAMETER:     return "STATUS_INVALID_PARAMETER";
        case status::NO_SUCH_FILE:          return "STATUS_NO_SUCH_FILE";
        case status::NO_MEMORY:             return "STATUS_NO_MEMORY";
        case status::ACCESS_DENIED:         return "STATUS_ACCESS_DENIED";
        case status::BUFFER_TOO_SMALL:      return "STATUS_BUFFER_TOO_SMALL";
        case status::OBJECT_NAME_NOT_FOUND: return "STATUS_OBJECT_NAME_NOT_FOUND";
        case status::OBJECT_NAME_COLLISION: return "STATUS_OBJECT_NAME_COLLISION";
        case status::OBJECT_PATH_INVALID:   return "STATUS_OBJECT_PATH_INVALID";
        case status::OBJECT_TYPE_MISMATCH:  return "STATUS_OBJECT_TYPE_MISMATCH";
        case status::SHARING_VIOLATION:     return "STATUS_SHARING_VIOLATION";
        case status::INVALID_IMAGE_FORMAT:  return "STATUS_INVALID_IMAGE_FORMAT";
        case status::DISK_FULL:             return "STATUS_DISK_FULL";
        case status::NOT_SUPPORTED:         return "STATUS_NOT_SUPPORTED";
        case status::INVALID_IMAGE_HASH:    return "STATUS_INVALID_IMAGE_HASH";
        case status::ARCHITECTURE_MISMATCH: return "STATUS_ARCHITECTURE_MISMATCH";
        default:                            return "STATUS_UNKNOWN";
    }
}

} // namespace ntbridge
