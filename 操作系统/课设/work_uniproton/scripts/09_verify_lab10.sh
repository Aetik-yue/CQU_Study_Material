#!/usr/bin/env bash
set -euo pipefail

TOOLCHAIN_BIN=/opt/buildtools/gcc-arm-10.3-2021.07-x86_64-aarch64-none-elf/bin
cd /home/uniproton/lab10
mkdir -p logs

echo "=== 1. Build Lab10 BASELINE (QEMU adapted, LAB10_ENHANCED=OFF) ==="
cmake -S src -B build_qemu_baseline -DTARGET_QEMU=ON -DLAB10_ENHANCED=OFF 2>&1 | tee logs/qemu_base_configure.txt
cmake --build build_qemu_baseline --verbose 2>&1 | tee logs/qemu_base_build.txt
sha256sum build_qemu_baseline/miniEuler.elf build_qemu_baseline/miniEuler.bin | tee logs/qemu_base_sha256.txt

echo "=== 2. Build Lab10 ENHANCED (QEMU adapted + MMU + C1-C5, LAB10_ENHANCED=ON) ==="
cmake -S src -B build_qemu_enhanced -DTARGET_QEMU=ON -DLAB10_ENHANCED=ON 2>&1 | tee logs/qemu_enh_configure.txt
cmake --build build_qemu_enhanced --verbose 2>&1 | tee logs/qemu_enh_build.txt
sha256sum build_qemu_enhanced/miniEuler.elf build_qemu_enhanced/miniEuler.bin | tee logs/qemu_enh_sha256.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -h build_qemu_enhanced/miniEuler.elf > logs/qemu_enh_readelf_h.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -S build_qemu_enhanced/miniEuler.elf > logs/qemu_enh_sections.txt
"$TOOLCHAIN_BIN/aarch64-none-elf-readelf" -s build_qemu_enhanced/miniEuler.elf > logs/qemu_enh_symbols.txt

echo "=== 3. Run Interactive Automated Tests via Python ==="
python3 - <<'PYEOF'
import subprocess, time, os, select

def run_qemu_session(elf_path, script_steps, log_path):
    proc = subprocess.Popen(
        [
            "qemu-system-aarch64",
            "-machine", "virt,gic-version=3",
            "-cpu", "cortex-a53",
            "-m", "512M",
            "-nographic",
            "-monitor", "none",
            "-kernel", elf_path,
        ],
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        bufsize=0,
    )
    os.set_blocking(proc.stdout.fileno(), False)
    chunks = []

    def drain(wait_s):
        end = time.time() + wait_s
        while time.time() < end:
            r, _, _ = select.select([proc.stdout], [], [], 0.05)
            if r:
                try:
                    d = proc.stdout.read(4096)
                    if d:
                        chunks.append(d)
                except BlockingIOError:
                    pass

    def send_slow(payload, char_delay=0.004):
        for b in payload:
            proc.stdin.write(bytes([b]))
            proc.stdin.flush()
            if char_delay > 0:
                time.sleep(char_delay)
                drain(0.002)

    drain(0.8)
    for label, payload, delay_after, char_delay in script_steps:
        chunks.append(f"\n--- [TEST-STEP: {label}] ---\n".encode())
        send_slow(payload, char_delay=char_delay)
        drain(delay_after)

    proc.terminate()
    try:
        proc.wait(timeout=2)
    except subprocess.TimeoutExpired:
        proc.kill()

    raw = b"".join(chunks)
    with open(log_path, "wb") as f:
        f.write(raw)
    return raw.decode("utf-8", errors="replace")

print(">>> Running BASELINE Shell comparison tests...")
base_steps = [
    ("1_top_CR", b"top\r", 0.3, 0.005),
    ("2_tick_1", b"tick\r", 0.35, 0.005),
    ("3_tick_2", b"tick\r", 0.3, 0.005),
    ("4_prefix_bug_topxxx", b"topxxx\r", 0.3, 0.005),
    ("5_unknown_cmd", b"foobar\r", 0.3, 0.005),
    ("6_CRLF_pollution_1", b"top\r\n", 0.3, 0.005),
    ("7_CRLF_pollution_2_tick_fails", b"tick\r", 0.3, 0.005),
    ("8_backspace_bug", b"toz\x7fp\r", 0.3, 0.005),
]
base_out = run_qemu_session(
    "/home/uniproton/lab10/build_qemu_baseline/miniEuler.elf",
    base_steps,
    "/home/uniproton/lab10/logs/qemu_lab10_baseline.log",
)
print(base_out)

print("\n>>> Running ENHANCED Shell + Kernel C1-C5 tests...")
long_310 = (b"A" * 300 + b"TAIL123456\r")
enh_steps = [
    ("1_help", b"help\r", 0.3, 0.003),
    ("2_top_baseline", b"top\r", 0.25, 0.003),
    ("3_tick_1", b"tick\r", 0.35, 0.003),
    ("4_tick_2", b"tick\r", 0.25, 0.003),
    ("5_exact_match_topxxx", b"topxxx\r", 0.25, 0.003),
    ("6_unknown_cmd", b"foobar\r", 0.25, 0.003),
    ("7_empty_and_multi_CR", b"\r\r", 0.25, 0.005),
    ("8_LF_only", b"tick\n", 0.25, 0.003),
    ("9_CRLF_1", b"top\r\n", 0.25, 0.003),
    ("10_CRLF_2_no_pollution", b"tick\r\n", 0.25, 0.003),
    ("11_backspace_edit", b"toz\x7fp\r", 0.25, 0.005),
    ("12_long_310_burst_paste", long_310, 0.5, 0.0005),
    ("13_recover_after_overflow", b"tick\r", 0.25, 0.003),
    ("14_ps", b"ps\r", 0.25, 0.003),
    ("15_mem_and_mmu", b"mem\r", 0.35, 0.003),
    ("16_delaytest", b"delaytest\r", 0.9, 0.003),
    ("17_semtest", b"semtest\r", 0.5, 0.003),
    ("18_stress_25_tasks", b"stress\r", 0.8, 0.003),
    ("19_mem_after_stress", b"mem\r", 0.35, 0.003),
]
enh_out = run_qemu_session(
    "/home/uniproton/lab10/build_qemu_enhanced/miniEuler.elf",
    enh_steps,
    "/home/uniproton/lab10/logs/qemu_lab10_enhanced.log",
)
print(enh_out)
PYEOF
echo "LAB10 VERIFY DONE"
