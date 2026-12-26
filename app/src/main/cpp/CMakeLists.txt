cmake_minimum_required(VERSION 3.22.1)
project(ntbridge_core LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

option(NTBRIDGE_BUILD_TESTS "Build host C++20 unit tests" ON)

set(NTBRIDGE_CORE_SOURCES
    src/logger.cpp
    src/object_manager.cpp
    src/kernel_engine.cpp
    src/pe_loader.cpp
    src/image_inspector.cpp
    src/vmem_engine.cpp
    src/hardware_probe.cpp
    src/graphics_bridge.cpp
)

if(ANDROID)
    add_library(ntbridge_core SHARED
        ${NTBRIDGE_CORE_SOURCES}
        src/jni_bridge.cpp
    )
    target_include_directories(ntbridge_core PUBLIC
        ${CMAKE_CURRENT_SOURCE_DIR}/include
    )
    target_compile_options(ntbridge_core PRIVATE -Wall -Wextra -Wpedantic)
    find_library(log-lib log)
    target_link_options(ntbridge_core PRIVATE "-Wl,-z,max-page-size=16384")
    target_link_libraries(ntbridge_core PRIVATE ${log-lib} dl)
else()
    add_library(ntbridge_core STATIC ${NTBRIDGE_CORE_SOURCES})
    target_include_directories(ntbridge_core PUBLIC
        ${CMAKE_CURRENT_SOURCE_DIR}/include
    )
    target_compile_options(ntbridge_core PRIVATE -Wall -Wextra -Wpedantic)
    target_link_libraries(ntbridge_core PUBLIC pthread dl)

    if(NTBRIDGE_BUILD_TESTS)
        enable_testing()
        add_executable(ntbridge_core_tests tests/ntbridge_core_tests.cpp)
        target_link_libraries(ntbridge_core_tests PRIVATE ntbridge_core)
        target_compile_options(ntbridge_core_tests PRIVATE -Wall -Wextra -Wpedantic)
        add_test(NAME ntbridge_core_tests COMMAND ntbridge_core_tests)
    endif()
endif()
