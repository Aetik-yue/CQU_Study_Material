#!/usr/bin/env bash
set -euo pipefail

cd /home/uniproton/lab6
mkdir -p logs

echo "=== Build & Run Lab6 BASELINE (30/35) ==="
cmake -S src -B build_qemu_base -DTARGET_QEMU=ON -DLAB6_SWAP_PRIO=OFF 2>&1 | tee logs/qemu_base_configure.txt
cmake --build build_qemu_base --verbose 2>&1 | tee logs/qemu_base_build.txt
sha256sum build_qemu_base/miniEuler.elf build_qemu_base/miniEuler.bin | tee logs/qemu_base_sha256.txt
timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_base/miniEuler.elf > logs/qemu_lab6_base.log 2> logs/qemu_lab6_base.err || true
cat logs/qemu_lab6_base.log

echo "=== Build & Run Lab6 SWAPPED (35/30) ==="
cmake -S src -B build_qemu_swap -DTARGET_QEMU=ON -DLAB6_SWAP_PRIO=ON 2>&1 | tee logs/qemu_swap_configure.txt
cmake --build build_qemu_swap --verbose 2>&1 | tee logs/qemu_swap_build.txt
sha256sum build_qemu_swap/miniEuler.elf build_qemu_swap/miniEuler.bin | tee logs/qemu_swap_sha256.txt
timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_swap/miniEuler.elf > logs/qemu_lab6_swap.log 2> logs/qemu_lab6_swap.err || true
cat logs/qemu_lab6_swap.log

echo "=== Build & Run Lab6 EQUAL (30/30) ==="
cmake -S src -B build_qemu_eq -DTARGET_QEMU=ON -DLAB6_SWAP_PRIO=OFF -DLAB6_EQUAL_PRIO=ON 2>&1 | tee logs/qemu_eq_configure.txt
cmake --build build_qemu_eq --verbose 2>&1 | tee logs/qemu_eq_build.txt
timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_eq/miniEuler.elf > logs/qemu_lab6_eq.log 2> logs/qemu_lab6_eq.err || true
cat logs/qemu_lab6_eq.log
echo "LAB6 VERIFY DONE"
