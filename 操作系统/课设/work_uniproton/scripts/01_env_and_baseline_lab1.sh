#!/usr/bin/env bash
set -euo pipefail

TOOLCHAIN_BIN=/opt/buildtools/gcc-arm-10.3-2021.07-x86_64-aarch64-none-elf/bin
mkdir -p /home/uniproton/logs

{
  echo "=== ENV INFO ==="
  uname -a
  lsb_release -d 2>/dev/null || head -n 2 /etc/os-release
  cmake --version | head -n 1
  python3 --version
  "$TOOLCHAIN_BIN/aarch64-none-elf-gcc" --version | head -n 1
  "$TOOLCHAIN_BIN/aarch64-none-elf-ld" --version | head -n 1
  gdb --version | head -n 1
  qemu-system-aarch64 --version | head -n 1
  echo "=== WORKSPACE ==="
  pwd
  ls -la /home/uniproton
  ls -la /home/uniproton/lab1/src/CMakeLists.txt
} | tee /home/uniproton/logs/env_info.txt

cd /home/uniproton/lab1
mkdir -p logs build
cmake -S src -B build 2>&1 | tee logs/baseline_configure.txt
cmake --build build --verbose 2>&1 | tee logs/baseline_build.txt
test -s build/miniEuler.elf && test -s build/miniEuler.bin
{
  ls -lh build/miniEuler.elf build/miniEuler.bin
  sha256sum build/miniEuler.elf build/miniEuler.bin
} | tee logs/baseline_artifacts.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -h build/miniEuler.elf | tee logs/baseline_readelf_h.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -S build/miniEuler.elf > logs/baseline_sections.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -s build/miniEuler.elf > logs/baseline_symbols.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-objdump" -d build/miniEuler.elf > logs/baseline_disassembly.txt
echo "BASELINE LAB1 BUILD OK"
