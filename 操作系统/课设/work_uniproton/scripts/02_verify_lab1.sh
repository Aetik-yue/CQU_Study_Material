#!/usr/bin/env bash
set -euo pipefail

TOOLCHAIN_BIN=/opt/buildtools/gcc-arm-10.3-2021.07-x86_64-aarch64-none-elf/bin
cd /home/uniproton/lab1
mkdir -p logs

echo "=== Build L1-01 (QEMU baseline string) ==="
cmake -S src -B build_qemu_base -DTARGET_QEMU=ON -DLAB1_CUSTOM_TAG=OFF 2>&1 | tee logs/qemu_base_configure.txt
cmake --build build_qemu_base --verbose 2>&1 | tee logs/qemu_base_build.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -h build_qemu_base/miniEuler.elf > logs/qemu_base_readelf_h.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -S build_qemu_base/miniEuler.elf > logs/qemu_base_sections.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-objdump" -d build_qemu_base/miniEuler.elf > logs/qemu_base_disassembly.txt
sha256sum build_qemu_base/miniEuler.elf build_qemu_base/miniEuler.bin | tee logs/qemu_base_sha256.txt

echo "=== Run L1-01 on QEMU virt (EL1) ==="
timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_base/miniEuler.elf > logs/qemu_l1_01_raw.bin 2> logs/qemu_l1_01.err || true
od -Ax -tx1z -v logs/qemu_l1_01_raw.bin | tee logs/qemu_l1_01_hex.txt

echo "=== Build L1-02 (QEMU custom tag without trailing NUL) ==="
cmake -S src -B build_qemu_tag -DTARGET_QEMU=ON -DLAB1_CUSTOM_TAG=ON 2>&1 | tee logs/qemu_tag_configure.txt
cmake --build build_qemu_tag --verbose 2>&1 | tee logs/qemu_tag_build.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-objdump" -d build_qemu_tag/miniEuler.elf > logs/qemu_tag_disassembly.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-objdump" -s -j .data build_qemu_tag/miniEuler.elf > logs/qemu_tag_data.txt
sha256sum build_qemu_tag/miniEuler.elf build_qemu_tag/miniEuler.bin | tee logs/qemu_tag_sha256.txt

echo "=== Run L1-02 on QEMU virt (EL1) ==="
timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_tag/miniEuler.elf > logs/qemu_l1_02_raw.bin 2> logs/qemu_l1_02.err || true
od -Ax -tx1z -v logs/qemu_l1_02_raw.bin | tee logs/qemu_l1_02_hex.txt
cat logs/qemu_l1_02_raw.bin

echo "=== Run L1-02 on QEMU virt (EL2 virtualization=on -> EL1 drop test) ==="
timeout 2s qemu-system-aarch64 -machine virt,gic-version=3,virtualization=on -cpu cortex-a53 -m 512M -nographic -kernel build_qemu_tag/miniEuler.elf > logs/qemu_l1_02_el2_raw.bin 2> logs/qemu_l1_02_el2.err || true
cat logs/qemu_l1_02_el2_raw.bin
echo "LAB1 VERIFY DONE"
