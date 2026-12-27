#!/usr/bin/env bash
set -euo pipefail

cd /home/uniproton/lab5
mkdir -p logs

echo "=== Build Lab5 (OS_TICK_PER_SECOND=1000) ==="
cmake -S src -B build_qemu_1000hz -DTARGET_QEMU=ON -DLAB5_TICK_HZ=1000 2>&1 | tee logs/qemu_1000hz_configure.txt
cmake --build build_qemu_1000hz --verbose 2>&1 | tee logs/qemu_1000hz_build.txt
sha256sum build_qemu_1000hz/miniEuler.elf build_qemu_1000hz/miniEuler.bin | tee logs/qemu_1000hz_sha256.txt

echo "=== Run Lab5 (1000 Hz) on QEMU virt ==="
timeout 3s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_1000hz/miniEuler.elf > logs/qemu_lab5_1000hz.log 2> logs/qemu_lab5_1000hz.err || true
cat logs/qemu_lab5_1000hz.log

echo "=== Build Lab5 (OS_TICK_PER_SECOND=200 controlled test) ==="
cmake -S src -B build_qemu_200hz -DTARGET_QEMU=ON -DLAB5_TICK_HZ=200 2>&1 | tee logs/qemu_200hz_configure.txt
cmake --build build_qemu_200hz --verbose 2>&1 | tee logs/qemu_200hz_build.txt
sha256sum build_qemu_200hz/miniEuler.elf build_qemu_200hz/miniEuler.bin | tee logs/qemu_200hz_sha256.txt

echo "=== Run Lab5 (200 Hz) on QEMU virt ==="
timeout 3s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_200hz/miniEuler.elf > logs/qemu_lab5_200hz.log 2> logs/qemu_lab5_200hz.err || true
cat logs/qemu_lab5_200hz.log
echo "LAB5 VERIFY DONE"
