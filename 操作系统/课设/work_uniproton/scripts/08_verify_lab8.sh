#!/usr/bin/env bash
set -euo pipefail

cd /home/uniproton/lab8
mkdir -p logs

echo "=== Build Lab8 (QEMU virt + MMU/Cache enabled) ==="
cmake -S src -B build_qemu -DTARGET_QEMU=ON 2>&1 | tee logs/qemu_configure.txt
cmake --build build_qemu --verbose 2>&1 | tee logs/qemu_build.txt
sha256sum build_qemu/miniEuler.elf build_qemu/miniEuler.bin | tee logs/qemu_sha256.txt

echo "=== Run Lab8 on QEMU virt (serial output + AT S1E1R verification) ==="
timeout 2s qemu-system-aarch64 -machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic -kernel build_qemu/miniEuler.elf > logs/qemu_lab8.log 2> logs/qemu_lab8.err || true
cat logs/qemu_lab8.log

echo "=== Cross-check via QEMU HMP Monitor (gva2gpa & info registers) ==="
python3 - <<'PYEOF'
import subprocess, time, os

proc = subprocess.Popen(
    [
        "qemu-system-aarch64",
        "-machine", "virt,gic-version=3",
        "-cpu", "cortex-a53",
        "-m", "512M",
        "-display", "none",
        "-serial", "file:/home/uniproton/lab8/logs/qemu_lab8_mon_serial.log",
        "-monitor", "stdio",
        "-kernel", "/home/uniproton/lab8/build_qemu/miniEuler.elf",
    ],
    stdin=subprocess.PIPE,
    stdout=subprocess.PIPE,
    stderr=subprocess.PIPE,
    text=True,
)
time.sleep(0.8)
cmds = "\n".join([
    "stop",
    "gva2gpa 0x40100000",
    "gva2gpa 0x08000000",
    "gva2gpa 0x09000000",
    "gva2gpa 0x50000000",
    "xp /4gx 0x40900000",
    "info registers",
    "quit",
]) + "\n"
out, err = proc.communicate(cmds, timeout=8)
with open("/home/uniproton/lab8/logs/qemu_lab8_monitor.txt", "w") as f:
    f.write(out)
print(out[:2200])
PYEOF
echo "LAB8 VERIFY DONE"
