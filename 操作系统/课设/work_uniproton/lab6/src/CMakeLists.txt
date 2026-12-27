cmake_minimum_required(VERSION 3.12)

set(CMAKE_SYSTEM_NAME "Generic") # 目标系统(baremental)：  cmake/tool_chain/uniproton_tool_chain_gcc_arm64.cmake 写的是Linux
set(CMAKE_SYSTEM_PROCESSOR "aarch64") # 目标系统CPU

set(TOOLCHAIN_PATH "/opt/buildtools/gcc-arm-10.3-2021.07-x86_64-aarch64-none-elf") # 修改为交叉工具链实际所在目录 build.py config.xml中定义
set(CMAKE_C_COMPILER ${TOOLCHAIN_PATH}/bin/aarch64-none-elf-gcc)
set(CMAKE_CXX_COMPILER ${TOOLCHAIN_PATH}/bin/aarch64-none-elf-g++)
set(CMAKE_ASM_COMPILER ${TOOLCHAIN_PATH}/bin/aarch64-none-elf-gcc)
set(CMAKE_LINKER ${TOOLCHAIN_PATH}/bin/aarch64-none-elf-ld)
set(CMAKE_OBJCOPY ${TOOLCHAIN_PATH}/bin/aarch64-none-elf-objcopy)

# 定义编译和链接等选项
set(CC_OPTION "-Os   -Wformat-signedness    -Wl,--build-id=none   -fno-PIE -fno-PIE --specs=nosys.specs -fno-builtin -fno-dwarf2-cfi-asm -fomit-frame-pointer -fzero-initialized-in-bss -fdollars-in-identifiers -ffunction-sections -fdata-sections -fno-aggressive-loop-optimizations -fno-optimize-strlen -fno-schedule-insns -fno-inline-small-functions -fno-inline-functions-called-once -fno-strict-aliasing -finline-limit=20  -mlittle-endian -nostartfiles -funwind-tables")
set(AS_OPTION "-Os   -Wformat-signedness    -Wl,--build-id=none   -fno-PIE -fno-PIE --specs=nosys.specs -fno-builtin -fno-dwarf2-cfi-asm -fomit-frame-pointer -fzero-initialized-in-bss -fdollars-in-identifiers -ffunction-sections -fdata-sections -fno-aggressive-loop-optimizations -fno-optimize-strlen -fno-schedule-insns -fno-inline-small-functions -fno-inline-functions-called-once -fno-strict-aliasing -finline-limit=20  -mlittle-endian -nostartfiles -funwind-tables")
set(LD_OPTION " ")
set(CMAKE_C_FLAGS "${CC_OPTION} ")
set(CMAKE_ASM_FLAGS "${AS_OPTION} ")
option(TARGET_QEMU "Build for QEMU virt (AArch64 GICv3)" ON)
option(LAB6_SWAP_PRIO "Swap task1/task2 priorities (35/30 instead of 30/35)" OFF)
option(LAB6_EQUAL_PRIO "Equal task1/task2 priorities (30/30)" OFF)
if(TARGET_QEMU)
    set(LINKER_SCRIPT "${CMAKE_CURRENT_SOURCE_DIR}/aarch64-qemu.ld")
    add_compile_definitions(PLATFORM_QEMU=1)
else()
    set(LINKER_SCRIPT "${CMAKE_CURRENT_SOURCE_DIR}/aarch64-kp.ld")
endif()
if(LAB6_SWAP_PRIO)
    add_compile_definitions(LAB6_SWAP_PRIO=1)
elseif(LAB6_EQUAL_PRIO)
    add_compile_definitions(LAB6_EQUAL_PRIO=1)
endif()

set(CMAKE_LINK_FLAGS "${LD_OPTION} -T ${LINKER_SCRIPT} -Wl,-Map=${CMAKE_CURRENT_BINARY_DIR}/miniEuler.map") # 指定链接脚本
set(CMAKE_EXE_LINKER_FLAGS "${LD_OPTION} -T ${LINKER_SCRIPT} -Wl,-Map=${CMAKE_CURRENT_BINARY_DIR}/miniEuler.map") # 指定链接脚本
set (CMAKE_C_LINK_FLAGS " ")
set (CMAKE_CXX_LINK_FLAGS " ")

set(HOME_PATH ${CMAKE_CURRENT_SOURCE_DIR})

set(APP "miniEuler.elf") # APP变量，后面会用到 ${APP}
set(ELF_FILE ${CMAKE_CURRENT_BINARY_DIR}/miniEuler.elf)
set(MAP_FILE ${CMAKE_CURRENT_BINARY_DIR}/miniEuler.map)
set(BIN_FILE ${CMAKE_CURRENT_BINARY_DIR}/miniEuler.bin)
project(${APP} LANGUAGES C ASM) # 工程名及所用语言
set(CMAKE_BUILD_TYPE Debug) # 生成 Debug 版本

include_directories( # include 目录
    ${CMAKE_CURRENT_SOURCE_DIR}/include
    ${CMAKE_CURRENT_SOURCE_DIR}/bsp
)

add_subdirectory(bsp) # 包含子文件夹的内容
add_subdirectory(kernel)

list(APPEND OBJS $<TARGET_OBJECTS:hwi> $<TARGET_OBJECTS:bsp> $<TARGET_OBJECTS:tick> $<TARGET_OBJECTS:task> $<TARGET_OBJECTS:sched> $<TARGET_OBJECTS:sys>)
add_executable(${APP} main.c ${OBJS}) # 可执行文件

add_custom_command(
    TARGET ${APP}
    POST_BUILD
    COMMAND ${CMAKE_OBJCOPY} -O binary ${ELF_FILE} ${BIN_FILE}
)