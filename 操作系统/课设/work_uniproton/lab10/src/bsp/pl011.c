#include <stdarg.h>
#include "pl011.h"
#include "cpu_config.h"
#include "prt_gic_external.h"
#include "prt_task.h"
#include "prt_sem.h"
#include "prt_shell.h"

#define OS_MAX_SHOW_LEN 0x200

SemHandle sem_uart_rx;

#define WRITE_UINT32(val, addr) (*((volatile U32 *)(addr)) = (val))

static inline void UartSetBaudrate()
{
    U32 baudRate;
    U32 divider;
    U32 remainder;
    U32 fraction;

    baudRate  = PL011_CLK_DIV * CONSOLE_UART_BAUDRATE;
    divider   = UART_CLK_INPUT / baudRate;
    remainder = UART_CLK_INPUT % baudRate;
    baudRate  = (PL011_NUM_8 * remainder) / CONSOLE_UART_BAUDRATE;
    fraction  = (baudRate >> 1) + (baudRate & 1);

    UART_REG(UART_IBRD) = divider;
    UART_REG(UART_FBRD) = fraction;
}

extern void OsGicdSetRouter(U32 intId, U64 mpidr);

void PRT_UartInit(void)
{
#ifndef PLATFORM_QEMU
    WRITE_UINT32(0, GPIO_UTXD2_ADDR);
    WRITE_UINT32(0, GPIO_URXD2_ADDR);
#endif
    /* First, disable everything */
    UART_REG(UART_CR) = 0;

    /* set Scale factor of baud rate */
    UartSetBaudrate();

#ifdef LAB10_ENHANCED
    /* 修复基线矛盾：关闭 PEN (bit1=0)，真正配置为 8N1 (8数据位、无校验、1停止位、启用FIFO) */
    UART_REG(UART_LCR_H) = UART_LCR_H_8_BIT | UART_LCR_H_FIFO_EN | (0U << 1) | (0U << 3);
#else
    /* 基线配置（注：原代码误置 bit1=PEN 与无校验注释矛盾） */
    UART_REG(UART_LCR_H) = UART_LCR_H_8_BIT | UART_LCR_H_FIFO_EN | (1U << 1) | (0U << 3);
#endif

    /* Clear pending interrupts before enabling */
    UART_REG(UART_ICR) = 0x7FFU;

    /* enable the UART */
    UART_REG(UART_CR) = UART_CR_EN | UART_CR_TX_EN | UART_CR_RX_EN;
}

U32 PRT_UartInterruptInit(void)
{
    U32 ret;
#ifdef LAB10_ENHANCED
    /* 修复初始化顺序竞态：先创建依赖信号量，再清挂起中断并使能 UART 与 GIC 中断 */
    ret = PRT_SemCreate(0, &sem_uart_rx);
    if (ret != OS_OK) {
        UartPrintf("failed to create uart_rx sem (ret=0x%x)\n", ret);
        return ret;
    }

    UART_REG(UART_ICR) = 0x7FFU;
    UART_REG(UART_ILPR) = 16;
    UART_REG(UART_IFLS) = 0; /* RX FIFO 1/8 触发，配合 RXIM|RTIM 低延迟响应单字节输入 */
    UART_REG(UART_IMSC) = UART_RXRIS | UART_RTRIS;

    OsGicdSetRouter(UART_INT_NUM, 0ULL);
    OsGicSetPriority(UART_INT_NUM, 0);
    OsGicEnableInt(UART_INT_NUM);
    return OS_OK;
#else
    UART_REG(UART_ICR) = 0x7FFU;
    UART_REG(UART_ILPR) = 16;
    UART_REG(UART_IFLS) = 0;
    UART_REG(UART_IMSC) |= UART_RXRIS | UART_RTRIS;

    OsGicdSetRouter(UART_INT_NUM, 0ULL);
    OsGicSetPriority(UART_INT_NUM, 0);
    OsGicEnableInt(UART_INT_NUM);

    ret = PRT_SemCreate(0, &sem_uart_rx);
    if (ret != OS_OK) {
        UartPrintf("failed to create uart_rx sem\n");
        return 1;
    }
    return OS_OK;
#endif
}

void UartPutChar(unsigned char ch)
{
    while (UART_REG(UART_FR) & UART_TXFF) {
        asm volatile("yield" ::: "memory");
    }
    UART_REG(UART_DR) = ch;
}

void TestPutc(unsigned char ch)
{
    UartPutChar(ch);
    if (ch == '\n') {
        UartPutChar('\r');
    }
}

extern int vsnprintf_s(char *buff, int buff_size, int count, char const *fmt, va_list arg);
int TestPrintf(const char *format, va_list vaList)
{
    int len;
    char buff[OS_MAX_SHOW_LEN];
    for(int i = 0; i < OS_MAX_SHOW_LEN; i++) {
        buff[i] = 0;
    }
    char *str = buff;

    len = vsnprintf_s(buff, OS_MAX_SHOW_LEN, OS_MAX_SHOW_LEN, format, vaList);
    if (len == -1) {
        return len;
    }
    
    while (*str != '\0') {
        TestPutc(*str);
        str++;
    }

    return OS_OK;
}

U32 UartPrintf(const char *format, ...)
{
    va_list vaList;
    S32 count;
    
    va_start(vaList, format);
    count = TestPrintf(format, vaList);
    va_end(vaList);

    return count;
}

extern ShellCB g_shellCB;
void OsUartRxHandle(void)
{
    U32 flag = 0;
    U32 result = 0;

    flag = UART_REG(UART_FR);
    while ((flag & UART_RXFE) == 0)
    {
        result = UART_REG(UART_DR);

#ifdef LAB10_ENHANCED
        /* 创新 C4: 严格环形队列满检测 (留 1 槽区分空/满，最大未读 271 字节)
           满时丢弃新字节且不 Post，严格保持: 环形队列有效字节数 == sem_uart_rx 信号量计数 */
        U32 nextOff = g_shellCB.shellBufOffset + 1U;
        if (nextOff >= SHELL_SHOW_MAX_LEN) {
            nextOff = 0;
        }
        if (nextOff == g_shellCB.shellBufReadOffset) {
            g_shellCB.rxDropCnt++;
        } else {
            g_shellCB.shellBuf[g_shellCB.shellBufOffset] = (char)(result & 0xFFU);
            g_shellCB.shellBufOffset = nextOff;
            g_shellCB.rxTotalCnt++;
            PRT_SemPost(sem_uart_rx);
        }
#else
        // 基线逻辑：直接写入，无满检测
        g_shellCB.shellBuf[g_shellCB.shellBufOffset] = (char)(result & 0xFFU);
        g_shellCB.shellBufOffset++;
        if (g_shellCB.shellBufOffset == SHELL_SHOW_MAX_LEN)
            g_shellCB.shellBufOffset = 0;

        PRT_SemPost(sem_uart_rx);
#endif
        flag = UART_REG(UART_FR);
    }
    /* 清除 PL011 RX / RT 中断标志 */
    UART_REG(UART_ICR) = UART_RXRIS | UART_RTRIS;
    return;
}