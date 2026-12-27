# TESTS — 全实验测试与验证记录

- **测试平台**：Windows 11 x86\_64 + WSL2 Ubuntu 24.04.4 LTS (`Linux 6.18.33.2-microsoft-standard-WSL2`)
- **工具链**：`aarch64-none-elf-gcc 10.3.1 (GNU Toolchain for the A-profile Architecture 10.3-2021.07)`、`GNU ld 2.36.1`、`CMake 3.28.3`
- **仿真器**：`QEMU emulator version 8.2.2` (`-machine virt,gic-version=3 -cpu cortex-a53 -m 512M -nographic`)
- **设备树依据**：`logs/qemu_virt_dtb_summary.txt`（RAM `0x40000000/512MiB`, PL011 `0x09000000/IRQ 33`, GICD `0x08000000`, GICR `0x080A0000`, Timer NS-Phys PPI `30`）

| 编号 | 模块 | 输入 / 构建配置 | 预期结果 | 实际结果 | 结论 | 证据日志 |
|---|---|---|---|---|---|---|
| ENV-01 | 环境与基线 | 原版 `lab1` (`aarch64-kp.ld`) 交叉编译 | 生成 AArch64 ELF (`Entry 0x29000000`) 与 `.bin` | `miniEuler.elf` 199K (`sha256: d2dde5f8...`), `miniEuler.bin` 129K, Machine=`AArch64` | 通过 | `logs/env_info.txt`, `lab1/logs/baseline_readelf_h.txt` |
| L1-01 | lab1 | QEMU 适配基线 (`LAB1_CUSTOM_TAG=OFF`) | 输出 `AArch64 Bare Metal` 及原循环包含的末尾 `0x00` | 19 字节输出，十六进制末尾确为 `0x00` (`41 41 ... 61 6c 00`) | 通过 | `lab1/logs/qemu_l1_01_hex.txt` |
| L1-02 | lab1 | 自定义版本标记 (`LAB1_CUSTOM_TAG=ON`, 跳过 NUL) | 输出 `[UniProton-Lab1-QEMU-v1.0] AArch64 Bare Metal\r\n` 无末尾 `0x00` | 47 字节输出，末尾为 `0d 0a`，无 `0x00` | 通过 | `lab1/logs/qemu_l1_02_hex.txt` |
| L1-03 | lab1 | QEMU `virtualization=on` (EL2 上电) | 经 `OsEl2Entry`→`ERET` 降级至 EL1h 并正常输出 | 完整输出 `[UniProton-Lab1-QEMU-v1.0] AArch64 Bare Metal` | 通过 | `lab1/logs/qemu_l1_02_el2_raw.bin` |
| L2-01 | lab2 | `%d/%u/%x/%X/%lx/%p/%s` 与边界值 (`INT_MIN`, `UINT_MAX`, `NULL`) | 格式正确解析，NULL 打印 `(NULL)` | `d_min=-2147483648`, `u_max=4294967295`, `lx64=0x123456789abcdef0`, `null='(NULL)'` | 通过 | `lab2/logs/qemu_lab2_raw.log` |
| L2-02 | lab2 | 返回值语义与 `\n` 换行补发 | `PRT_Printf` 返回 `OS_OK (0)` 而非字节数；每次 `\n` 补发 `\r` | 返回 `0`；共捕获 `19` 处 `0x0A 0x0D` (`\n\r`) | 通过 | `lab2/logs/qemu_lab2_verify.txt` |
| L2-03 | lab2 | 600 字节超长输入 (`> OS_MAX_SHOW_LEN=512`) | 在缓冲区安全截断于 `511` 字节且不崩溃，返回 `0` | 实测输出段长度精确为 `511` 字节，尾段 `BCDEF[500]LMNOPQ`，`ret=0` | 通过 | `lab2/logs/qemu_lab2_verify.txt` |
| L4-01 | lab4 | EL0 执行 `x8=1, x0=&Test_SVC_str, SVC #0` | 命中 `vec=8, EC=0x15, ISS=0`，输出目标字符串并由 `x0` 返回 `0` | `ESR=0x56000000`, `ELR=0x401020a4`, `param 0=0x40104a44`, 输出 `Hello, my first system call!` | 通过 | `lab4/logs/qemu_lab4.log` |
| L4-02 | lab4 | 返回 EL0 后继续执行 `x8=99, x0=0x123456789abcde00, SVC #0x12` | `eret` 恢复执行，`ESR` 体现 `ISS=0x12`，64 位 `x0` 不截断，报未知调用号返回 `-1` | `ESR=0x56000012`, `ELR=0x401020b4` (+16B), `param 0=0x123456789abcde00`, `Unimplemented syscall (num=99)` | 通过 | `lab4/logs/qemu_lab4.log` |
| L5-01 | lab5 | `OS_TICK_PER_SECOND=1000`, 10 次采样 + 500 ms `CNTPCT_EL0` 窗口 | `CNTFRQ=62.5MHz`, `reload=62500`, Tick 不回退，记录相对独立基准偏差 | 10 次采样单调递增 (`55→130`)；`500026 us` 窗口 `delta_tick=433` (期望 500, 偏差 -13.4%) | 通过 | `lab5/logs/qemu_lab5_1000hz.log` |
| L5-02 | lab5 | 受控对照：仅改 `OS_TICK_PER_SECOND=200` | `reload=312500`, 500 ms 独立窗口增量约 100 且漂移显著小于 1000 Hz | 10 次采样单调递增 (`27→60`)；`500032 us` 窗口 `delta_tick=94` (期望 100, 偏差 -6.0%) | 通过 | `lab5/logs/qemu_lab5_200hz.log` |
| L6-01 | lab6 | 基线优先级：`task1=30, task2=35` | `task1` 完整执行 10 轮退出后 `task2` 执行 10 轮，再入 `IDLE` | 严格顺序 `task1 (10..1) -> exit -> task2 (10..1) -> exit -> IDLE` | 通过 | `lab6/logs/qemu_lab6_base.log` |
| L6-02 | lab6 | 交换优先级：`task1=35, task2=30` | `task2` 完整执行 10 轮退出后 `task1` 执行 10 轮，再入 `IDLE` | 严格顺序 `task2 (10..1) -> exit -> task1 (10..1) -> exit -> IDLE` | 通过 | `lab6/logs/qemu_lab6_swap.log` |
| L6-03 | lab6 | 同优先级：`task1=30, task2=30` | 无时间片轮转，先入队者 `task1` 运行至退出才切换 `task2` | 虽历经 ~39 次 Tick (`58→97`)，`task1` 仍连续跑完 10 轮后才切换 `task2` | 通过 | `lab6/logs/qemu_lab6_eq.log` |
| L7-01 | lab7 | `init_count=0`, `task2(30)` Pend, `task1(35)` Post | `task2` 阻塞→`task1` Post 触发立即抢占→`task2` 跑完退出→`task1` 继续 | 精确按 `E1(task2 pre-P) -> E3(task1 pre-V) -> E4(task2 post-P, 5轮) -> E5(task1 post-V, 5轮)` 执行 | 通过 | `lab7/logs/qemu_lab7_cnt0.log` |
| L7-02 | lab7 | `init_count=1` 对照 | `task2` 首次 P 直接获资源不阻塞，跑完退出后 `task1` 执行 V | `E1(cnt=1) -> E4(cnt=0, 5轮) -> exit -> E3(cnt=0) -> E5(cnt=1, 5轮)` | 通过 | `lab7/logs/qemu_lab7_cnt1.log` |
| L7-03 | lab7 | 边界/错误路径与 `PRT_SemDelete` (`B1`–`B8`) | `timeout=0`→`0x2000705`; 有限超时拒绝→`0x2000712`且队列不损; `0xFFFF`→`0x2000702`; 忙删→`0x200070a`; 删后访问→`0x2000702` | B1–B8 全部精确命中预期错误码，任务运行态与队列完全一致 | 通过 | `lab7/logs/qemu_lab7_cnt0.log` |
| L8-01 | lab8 | QEMU MMU + Cache 使能，内核 `AT S1E1R` 探测 6 区域 | `SCTLR.M/C/I=1`，已映射 5 区 `F=0`（RAM Normal WBWA, GIC/UART Device-nGnRnE + PXN/UXN, UART 为 L3 4KiB），`0x50000000` `F=1` | `SCTLR=0xc5183d`, `TTBR0=0x40900000`, 4 张 4KiB 页表；5 区 `F=0` 且 `UART0` PTE=`0x0060000009000403` (L3)；`0x50000000` 报 `F=1, FST=0x06` | 通过 | `lab8/logs/qemu_lab8.log` |
| L8-02 | lab8 | QEMU HMP Monitor 外部双源互验 (`gva2gpa`, `xp /4gx 0x40900000`) | 外部映射结果与内核 `AT` 完全一致，L1 表项指向 L2 表 | `0x40100000→0x40100000`, `0x08000000→0x8000000`, `0x09000000→0x9000000`, `0x50000000→Unmapped`; L1=`0x40902003, 0x40901003` | 通过 | `lab8/logs/qemu_lab8_monitor.txt` |
| L10-B1 | lab10 基线 | `LAB10_ENHANCED=OFF` 交互测试（8 步） | 复现基线缺陷：`MMU=0`, `topxxx` 误匹配, 未知命令无反馈, CRLF 污染下条命令, 退格失效 | 全部 5 类基线缺陷均稳定复现（`topxxx` 触发 `top`; `top\r\n` 后 `tick\r` 失效; `toz\x7fp` 失效） | 通过（复现基线） | `lab10/logs/qemu_lab10_baseline.log` |
| L10-E1 | lab10 增强 | `LAB10_ENHANCED=ON` Shell 基础/修复测试（Steps 1–13） | `MMU=1`, `top`/`tick` 正常, `topxxx`/`foobar` 报错, 空行/LF/CRLF 无污染, 退格有效, 310 字节突发安全截断于 271 | 全部 13 步均精确符合预期，截断后立即恢复执行 `tick` 正常 | 通过 | `lab10/logs/qemu_lab10_enhanced.log` |
| L10-E2 | lab10 增强 | `ps` 与 `mem` 命令（Steps 14–15） | 显示所有活跃 TCB 状态、4 KiB 池统计、UART RX 丢弃统计及 MMU `AT S1E1R` 实时自检 | 活跃任务 2/24，4 KiB 池 `used=4/20`, `ring_drop_bytes=0`, `SCTLR.M/C/I=1`, 6 区 `AT` 全通过 | 通过 | `lab10/logs/qemu_lab10_enhanced.log` |
| L10-E3 | lab10 增强 | `delaytest` 并发 `PRT_TaskDelay`（Step 16） | Worker-1 (40 ticks) 与 Worker-2 (65 ticks) 交替唤醒并安全回收 | Worker-1 在 `21776/21816/21856/21896` (+40) 运行，Worker-2 在 `21776/21841/21906/21971` (+65) 运行，`recycled_total=2` | 通过 | `lab10/logs/qemu_lab10_enhanced.log` |
| L10-E4 | lab10 增强 | `semtest` 有限超时信号量与删除复用（Step 17） | `Pend(0)`→`0x2000705`; `Pend(50)`→`0x2000708` 且耗时 ~50 ticks; 删除后 `Post`→`0x2000702` | `Pend(50)` 精确耗时 `50 ticks` 返回 `0x2000708`，删除/拒绝/重建清理全部通过 | 通过 | `lab10/logs/qemu_lab10_enhanced.log` |
| L10-E5 | lab10 增强 | `stress` 连续创建/退出/延迟回收 25 任务（Steps 18–19） | 突破 20 块静态栈池上限，25/25 成功且回收后无内存泄漏 | `executed=25/25`, `pool_alloc_delta=25, pool_free_delta=25`; 后续 `mem` 显示 `used=4/20` (`alloc=31, free=27`), 零泄漏 | 通过 | `lab10/logs/qemu_lab10_enhanced.log` |
