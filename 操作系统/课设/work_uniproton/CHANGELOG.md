# CHANGELOG

本文件记录基于 `os2024_exp_redo_kp-master` 压缩包基线在独立工作副本 `work_uniproton/` 中的全部源码修改、平台适配及内核优化创新（原始仓库目录未作任何修改）。

---

## 1. 跨实验通用 QEMU `virt` 平台适配

- **新增链接脚本**：`lab{1,2,4,5,6,7,8,10}/src/aarch64-qemu.ld`
  - **原因**：原仓库 `aarch64-kp.ld` 将镜像链接至鲲鹏 Pro 板级 SRAM `0x29000000`、页表池位于 `0x29800000`。根据 `qemu-system-aarch64 8.2.2 -machine virt,gic-version=3` 导出设备树（`logs/qemu_virt_dtb_summary.txt`），QEMU RAM 位于 `0x40000000`（长度 `0x20000000`）。
  - **改动**：设定 `IMU_SRAM` 起始于 `0x40100000`（避开 RAM 开头 1 MiB DTB 区域，长度 `0x800000`），`MMU_MEM` 起始于 `0x40900000`（页表池 `0x10000` 字节，4 KiB 对齐），确保全部段落在 `0x40000000..0x40FFFFFF` 16 MiB 恒等映射范围内。
- **构建配置增强**：`lab{1,2,4,5,6,7,8,10}/src/CMakeLists.txt`
  - **原因**：原配置硬编码 `aarch64-kp.ld`，且未显式传递 `-Wl,-Map`，并将 `POST_BUILD` 路径写死为 `../build/`，无法同时保留多组对照构建目录。
  - **改动**：增加 `option(TARGET_QEMU ... ON)` 与条件宏 `PLATFORM_QEMU=1`（随时可切回鲲鹏 Pro），改用 `${CMAKE_CURRENT_BINARY_DIR}` 输出 `.elf`/`.bin`/`.map`，新增各实验受控对照构建开关。
- **启动汇编与 BSS 清零**：`lab1/src/bsp/start.S`、`lab8/src/bsp/start.S`、`lab10/src/bsp/start.S`
  - **原因**：原启动代码未清零 `.bss` 段，存在热复位残留脏数据风险；`lab8` 未检查 `BL mmu_init` 返回值。
  - **改动**：在设置栈指针后显式循环清零 `[__bss_start__, __bss_end__)`；对 `BL mmu_init` 增加 `CBNZ x0, OsMmuFail` 失败保护停机。
- **GICv3 驱动修正**：`lab{5,6,7,8,10}/src/include/cpu_config.h`、`lab{5,6,7,8,10}/src/bsp/hwi_init.c`
  - **原因**：
    1. 鲲鹏 Pro 的 GICD=`0xd0000000`、GICR 偏移 `0x100000`、步长 `0x40000`；QEMU `virt,gic-version=3` 的 GICD=`0x08000000`、GICR 偏移 `0x000A0000`、单核步长 `0x20000`。
    2. 基线 `OsSicdSetIntGroup()` 错误计算 `sicdM = (intId - 32) / 32`，导致 SPI 32..63 被错写进 `GICD_IGROUPR0` 而非 `GICD_IGROUPR1`。
    3. GICv3 开启亲和路由（ARE=1）后，SPI 中断需显式配置 `GICD_IROUTER[n]` 路由至 Core 0。
  - **改动**：按 `PLATFORM_QEMU` 宏配置精确地址；修正 `sicdM = intId / 32`、`bitOffset = intId % 32`；在 `lab10` 增加 `OsGicdSetRouter()` 并在 `OsSicInitGlobal()` 中按 `GICD_TYPER` 动态限定中断线数。

---

## 2. 分实验修改与测试扩展

### lab1（裸机启动与最小串口输出）
- **文件**：`lab1/src/main.c`、`lab1/src/CMakeLists.txt`
- **改动**：适配 QEMU PL011 UART0 (`0x09000000`) 并增加 TXFF (`UARTFR` bit5) 轮询；新增 `LAB1_CUSTOM_TAG` 开关对比基线字符串（含末尾 `0x00`）与本组版本标记（去除末尾 NUL 字节，仅发送可见字符与 `\r\n`）。

### lab2（格式化输出与串口封装）
- **文件**：`lab2/src/bsp/print.c`、`lab2/src/main.c`
- **改动**：将 `uart_poll_send` 的 64 位硬编码写 + `time=1000` 忙等改为标准 32 位 PL011 `UARTFR.TXFF` 状态轮询 + `UARTDR` 写入；在 `main.c` 增加 `%d/%u/%x/%X/%lx/%p/%s/(NULL)`、返回值 `OS_OK(0)` 验证及 600 字节超长输入截断边界测试（实测精确截断于 511 字节）。

### lab4（异常向量与 SVC 系统调用演示）
- **文件**：`lab4/src/bsp/prt_exc.c`、`lab4/src/main.c`
- **改动**：将异常现场与 `param0` 打印由 `%x` 改为 64 位 `0x%lx`，输出完整 `vec/EC/ISS/ESR/ELR/SPSR`；扩展已知调用号（`x8=1, SVC #0`）与未知调用号（`x8=99, SVC #0x12`, 64 位魔数参数）连续触发测试，并通过 `excRegs->xregs[(XREGS_NUM-1)-0]` 回传返回值给 EL0。

### lab5（GIC、定时器与 Tick）
- **文件**：`lab5/src/main.c`、`lab5/src/include/prt_config.h`、`lab5/src/CMakeLists.txt`
- **改动**：修正 `main.c` 使用 `U64` 接收 `PRT_TickGetCount()` 并以 `%lu` 打印；读取 `CNTFRQ_EL0` 与独立硬件计数器 `CNTPCT_EL0` 完成 10 次采样及 500 ms 独立窗口测频；增加 `LAB5_TICK_HZ` 构建参数执行 1000 Hz 与 200 Hz 受控对照实验。

### lab6（任务创建、就绪与优先级调度）
- **文件**：`lab6/src/main.c`、`lab6/src/CMakeLists.txt`
- **改动**：增加创建/解挂/运行/退出事件与 Tick 标记；增加 `LAB6_SWAP_PRIO`（35/30）与 `LAB6_EQUAL_PRIO`（30/30）受控构建开关，验证优先级抢占顺序与同优先级无时间片轮转特征。

### lab7（信号量同步与边界修复）
- **文件**：`lab7/src/kernel/sem/prt_sem.c`、`lab7/src/main.c`、`lab7/src/CMakeLists.txt`
- **改动**：
  1. 修复基线有限超时路径先调用 `OsSemPendListPut()` 修改任务队列后才返回 `OS_ERRNO_SEM_FUNC_NOT_SUPPORT` 的严重状态不一致缺陷；
  2. 扩展实现 `PRT_SemGetCount()` 与 `PRT_SemDelete()`（存在等待者时返回 `OS_ERRNO_SEM_PENDED`，删除后尾插回空闲链表复用）；
  3. 增加 `LAB7_INIT_COUNT` (0/1) 对照构建，增设独立测试任务覆盖 `timeout=0`、有限超时拒绝、越界句柄 `0xFFFF`、有等待者拒绝删除、删后访问报错及句柄复用。

### lab8（分页、地址属性与 MMU/Cache）
- **文件**：`lab8/src/bsp/mmu.c`、`lab8/src/bsp/start.S`、`lab8/src/main.c`、`lab8/src/include/cpu_config.h`
- **改动**：适配 QEMU 三区域映射（RAM 16 MiB L2 2 MiB Block Normal WBWA；GIC 16 MiB L2 2 MiB Block Device-nGnRnE 不可执行 `PXN/UXN`；UART0 8 KiB L3 4 KiB Page Device-nGnRnE 不可执行 `PXN/UXN`）；新增 `OsDumpMmuInfo()` 读出控制寄存器并执行 `AT S1E1R` 硬件地址翻译（含未映射地址 `0x50000000` 触发 `F=1, FST=0x06` 故障探测）。

---

## 3. lab10 核心精简内核优化与创新（`LAB10_ENHANCED=ON`）

- **C1 — 中断上下文标志与中断返回点抢占调度**：`lab10/src/bsp/prt_exc.c`、`lab10/src/bsp/prt_vector.S`
  - 修复基线 `OsHwiDispatch` 未维护 `OS_FLG_HWI_ACTIVE` 导致 ISR 内 `PRT_SemPost` 在 `OsHwiClear` (EOI) 前提前切走任务、阻塞后续中断的架构缺陷；增加伪中断 (`INTID >= 1020`) 过滤，在 `OsHwiDispatcher` 完成 EOI 后检测 `OS_FLG_BGD_ACTIVE | OS_FLG_TSK_REQ` 统一跳转 `OsMainSchedule`。
- **C2 — 有序延时队列、`PRT_TaskDelay` 与有限超时信号量**：`lab10/src/kernel/task/prt_task.c`、`lab10/src/kernel/tick/prt_tick.c`、`lab10/src/kernel/sem/prt_sem.c`
  - 实现按 `expirationTick` 升序维护的 `g_tskDelayList`、`OsTskTimerAdd()`、`OsTaskScan()` 与完整 `PRT_TaskDelay(tick)`；升级 `PRT_SemPend(sem, timeout)` 完整支持有限超时，到期由 `OsTaskScan()` 原子摘除并置 `lastErr = OS_ERRNO_SEM_TIMEOUT`。
- **C3 — 任务退出延迟回收（TCB + 4 KiB 栈池）与信号量删除复用**：`lab10/src/kernel/task/prt_task.c`、`lab10/src/kernel/task/prt_task_init.c`、`lab10/src/kernel/sem/prt_sem.c`
  - 实现 `OsMemFreeAlign()`、`g_tskRecyleList` 与 `OsTskRecycle()`，避免在任务自身运行栈上直接释放栈内存，于 `OsTskIdleBgd()` 及 `OsTaskCreateOnly()` 中安全回收已退出任务的 4 KiB 栈块和 TCB，突破基线 20 块静态池耗尽限制。
- **C4 — 中断驱动 UART Shell 环形缓冲区与命令行解析加固**：`lab10/src/bsp/pl011.c`、`lab10/src/include/prt_shell.h`、`lab10/src/kernel/shell/shmsg.c`、`lab10/src/main.c`
  - 修复 `pl011.c` 中 `UART_LCR_H` 误置 `PEN` (bit 1) 校验位及移除鲲鹏 GPIO 写；修复 `PRT_UartInterruptInit` 先开中断后创建信号量的初始化竞态；实现环形队列满检测与 `rxDropCnt` 丢弃计数，严格维持“队列有效字节数 == 信号量计数”不变量；实现精确词法匹配、未知命令反馈、`CR/LF/CRLF` 去重兼容、退格键行编辑、271 字符长度边界保护与 `ShellTaskInit` 显式返回 `OS_OK`。
- **C5 — 重新启用完整 MMU 与扩展运维/自测 Shell 命令集**：`lab10/src/bsp/start.S`、`lab10/src/bsp/mmu.c`、`lab10/src/kernel/shell/shmsg.c`
  - 核对 RAM/页表/GIC/PL011 映射后在 `lab10` 中重新启用 MMU + I/D Cache；保留基线 `top`/`tick` 并新增 `help`、`ps`、`mem`、`delaytest`、`semtest`、`stress`、`clear` 命令。
