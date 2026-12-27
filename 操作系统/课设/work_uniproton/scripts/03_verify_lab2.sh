#!/usr/bin/env bash
set -euo pipefail

TOOLCHAIN_BIN=/opt/buildtools/gcc-arm-10.3-2021.07-x86_64-aarch64-none-elf/bin
cd /home/uniproton/lab2
mkdir -p logs

cmake -S src -B build_qemu -DTARGET_QEMU=ON 2>&1 | tee logs/qemu_configure.txt
cmake --build build_qemu --verbose 2>&1 | tee logs/qemu_build.txt
sha256sum build_qemu/miniEuler.elf build_qemu/miniEuler.bin | tee logs/qemu_sha256.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -h build_qemu/miniEuler.elf > logs/qemu_readelf_h.txt

timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu/miniEuler.elf > logs/qemu_lab2_raw.log 2> logs/qemu_lab2.err || true
cat logs/qemu_lab2_raw.log
python3 -c '
data = open("logs/qemu_lab2_raw.log", "rb").read()
idx1 = data.index(b"[T5-OVERFLOW-BEGIN]\n\r") + len(b"[T5-OVERFLOW-BEGIN]\n\r")
idx2 = data.index(b"\n\r[T5-OVERFLOW-END]")
seg = data[idx1:idx2]
print(f"VERIFY: overflow segment length = {len(seg)} bytes, tail = {seg[-20:]!r}")
print(f"VERIFY: newline CRLF check (\\n\\r count) = {data.count(b\"\\n\\r\")}")
' | tee logs/qemu_lab2_verify.txt
