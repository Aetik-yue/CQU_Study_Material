#!/usr/bin/env bash
set -euo pipefail

TOOLCHAIN_BIN=/opt/buildtools/gcc-arm-10.3-2021.07-x86_64-aarch64-none-elf/bin
cd /home/uniproton/lab4
mkdir -p logs

cmake -S src -B build_qemu -DTARGET_QEMU=ON 2>&1 | tee logs/qemu_configure.txt
cmake --build build_qemu --verbose 2>&1 | tee logs/qemu_build.txt
sha256sum build_qemu/miniEuler.elf build_qemu/miniEuler.bin | tee logs/qemu_sha256.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -s build_qemu/miniEuler.elf | grep -E "OsVectorTable|OsExcDispatch|EL0Entry|main" > logs/qemu_key_symbols.txt || true

timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu/miniEuler.elf > logs/qemu_lab4.log 2> logs/qemu_lab4.err || true
cat logs/qemu_lab4.log
