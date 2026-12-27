#include "prt_typedef.h"

#ifdef PLATFORM_QEMU
#define UART_DR_ADDR 0x09000000ULL
#define UART_FR_ADDR 0x09000018ULL
#define UART_FR_TXFF (1U << 5)
#else
#define UART_DR_ADDR 0xC4010000ULL
#endif

#define UART_REG_READ(addr)          (*(volatile U32 *)((uintptr_t)(addr)))
#define UART_REG_WRITE(value, addr)  (*(volatile U32 *)((uintptr_t)(addr)) = (U32)(value))

#ifdef LAB1_CUSTOM_TAG
char out_str[] = "[UniProton-Lab1-QEMU-v1.0] AArch64 Bare Metal\r\n";
#else
char out_str[] = "AArch64 Bare Metal";
#endif

static void uart_putc_min(char c)
{
#ifdef PLATFORM_QEMU
    while (UART_REG_READ(UART_FR_ADDR) & UART_FR_TXFF) {
        /* wait until PL011 TX FIFO is not full */
    }
#endif
    UART_REG_WRITE((U32)(unsigned char)c, UART_DR_ADDR);
}

S32 main(void)
{
#ifdef LAB1_CUSTOM_TAG
    /* 仅发送可见字符，跳过字符串末尾的 NUL ('\0') 字节 */
    for (int i = 0; out_str[i] != '\0'; i++) {
        uart_putc_min(out_str[i]);
    }
#else
    int length = sizeof(out_str) / sizeof(out_str[0]);
    /* 基线逻辑：逐个输出字符（包含末尾 NUL 字节） */
    for (int i = 0; i < length; i++) {
        uart_putc_min(out_str[i]);
    }
#endif
    return 0;
}