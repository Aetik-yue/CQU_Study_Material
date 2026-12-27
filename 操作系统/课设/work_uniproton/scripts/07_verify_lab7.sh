#!/usr/bin/env bash
set -euo pipefail

cd /home/uniproton/lab7
mkdir -p logs

echo "=== Build & Run Lab7 init_count=0 ==="
cmake -S src -B build_qemu_cnt0 -DTARGET_QEMU=ON -DLAB7_INIT_COUNT=0 2>&1 | tee logs/qemu_cnt0_configure.txt
cmake --build build_qemu_cnt0 --verbose 2>&1 | tee logs/qemu_cnt0_build.txt
sha256sum build_qemu_cnt0/miniEuler.elf build_qemu_cnt0/miniEuler.bin | tee logs/qemu_cnt0_sha256.txt
timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_cnt0/miniEuler.elf > logs/qemu_lab7_cnt0.log 2> logs/qemu_lab7_cnt0.err || true
cat logs/qemu_lab7_cnt0.log

echo "=== Build & Run Lab7 init_count=1 ==="
cmake -S src -B build_qemu_cnt1 -DTARGET_QEMU=ON -DLAB7_INIT_COUNT=1 2>&1 | tee logs/qemu_cnt1_configure.txt
cmake --build build_qemu_cnt1 --verbose 2>&1 | tee logs/qemu_cnt1_build.txt
sha256sum build_qemu_cnt1/miniEuler.elf build_qemu_cnt1/miniEuler.bin | tee logs/qemu_cnt1_sha256.txt
timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_cnt1/miniEuler.elf > logs/qemu_lab7_cnt1.log 2> logs/qemu_lab7_cnt1.err || true
cat logs/qemu_lab7_cnt1.log
echo "LAB7 VERIFY DONE"
