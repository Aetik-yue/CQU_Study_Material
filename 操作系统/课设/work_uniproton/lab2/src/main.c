#include "prt_typedef.h"

extern U32 PRT_Printf(const char *format, ...);
extern void PRT_UartInit(void);

S32 main(void)
{
    PRT_UartInit();
    PRT_Printf("[uniproton]!\n");

    PRT_Printf("            _       _ _____      _             _             _   _ _   _ _   _           \n");
    PRT_Printf("  _ __ ___ (_)_ __ (_) ____|   _| | ___ _ __  | |__  _   _  | | | | \\ | | | | | ___ _ __ \n");
    PRT_Printf(" | '_ ` _ \\| | '_ \\| |  _|| | | | |/ _ \\ '__| | '_ \\| | | | | |_| |  \\| | | | |/ _ \\ '__|\n");
    PRT_Printf(" | | | | | | | | | | | |__| |_| | |  __/ |    | |_) | |_| | |  _  | |\\  | |_| |  __/ |   \n");
    PRT_Printf(" |_| |_| |_|_|_| |_|_|_____\\__,_|_|\\___|_|    |_.__/ \\__, | |_| |_|_| \\_|\\___/ \\___|_|   \n");
    PRT_Printf("                                                     |___/                               \n");

    PRT_Printf("Test PRT_Printf int format %d \n\n", 10);

    /* 1. 基本格式与边界值测试 (%d, %u, %x, %X, %lx, %p, %s) */
    PRT_Printf("=== [Lab2 Format & Boundary Tests] ===\n");
    PRT_Printf("[T1-INT] d_pos=%d, d_zero=%d, d_neg=%d, d_min=%d\n",
               12345, 0, -42, -2147483647 - 1);
    PRT_Printf("[T2-UINT-HEX] u_max=%u, x_low=0x%x, X_up=0x%X, lx64=0x%lx\n",
               4294967295U, 0xdeadbeefU, 0xCAFEBABEU, 0x123456789abcdef0UL);
    PRT_Printf("[T3-PTR-STR] ptr=%p, str='%s', empty='%s', null='%s'\n",
               (void *)main, "miniEuler-QEMU", "", (const char *)0);

    /* 2. 返回值语义验证：PRT_Printf 成功返回 OS_OK (0)，而非实际输出字符数 */
    U32 ret = PRT_Printf("[T4-RET] check_return_value\n");
    PRT_Printf("[T4-RET] PRT_Printf returned %u (OS_OK=0, not byte count)\n", ret);

    /* 3. 超长输入边界测试：构造 600 字节字符串 (> OS_MAX_SHOW_LEN=0x200=512) */
    static char long_buf[601];
    for (int i = 0; i < 600; i++) {
        long_buf[i] = (char)('A' + (i % 26));
    }
    long_buf[500] = '[';
    long_buf[501] = '5';
    long_buf[502] = '0';
    long_buf[503] = '0';
    long_buf[504] = ']';
    long_buf[600] = '\0';

    PRT_Printf("[T5-OVERFLOW-BEGIN]\n");
    U32 ret_long = PRT_Printf("%s", long_buf);
    PRT_Printf("\n[T5-OVERFLOW-END] ret=%u (expected truncation at 511 chars = OS_MAX_SHOW_LEN-1)\n", ret_long);
    PRT_Printf("=== [Lab2 Done] ===\n");
    return 0;
}