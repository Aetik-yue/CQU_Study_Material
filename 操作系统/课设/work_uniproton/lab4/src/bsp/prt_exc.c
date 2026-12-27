#include "prt_typedef.h"
#include "os_exc_armv8.h"

extern U32 PRT_Printf(const char *format, ...);

// ExcRegInfo 格式与 OsExcDispatch 中寄存器存储顺序对应
void OsExcHandleEntry(U32 excType, struct ExcRegInfo *excRegs)
{
    U32 ec = (U32)((excRegs->esr >> 26) & 0x3fU);
    PRT_Printf("Catch a exception (vec=%u, EC=0x%x, ESR=0x%lx, ELR=0x%lx, SPSR=0x%lx, FAR=0x%lx).\n",
               excType, ec, (unsigned long)excRegs->esr, (unsigned long)excRegs->elr,
               (unsigned long)excRegs->spsr, (unsigned long)excRegs->far);
}

extern void TryPutc(unsigned char ch);
void MyFirstSyscall(char *str)
{
    PRT_Printf("%s\n", str);
}

// ExcRegInfo 格式与 OsExcDispatchFromLowEl 中寄存器存储顺序对应
void OsExcHandleFromLowElEntry(U32 excType, struct ExcRegInfo *excRegs)
{
    U32 ExcClass = (U32)((excRegs->esr >> 26) & 0x3fU);
    U32 iss = (U32)(excRegs->esr & 0x1ffffffU);
    if (ExcClass == 0x15U) { // SVC instruction execution in AArch64 state.
        PRT_Printf("Catch a SVC call.\n");
        PRT_Printf("[EXC-CTX] vec=%u, EC=0x%x, ISS=0x%x, ESR=0x%lx, ELR=0x%lx, SPSR=0x%lx\n",
                   excType, ExcClass, iss, (unsigned long)excRegs->esr,
                   (unsigned long)excRegs->elr, (unsigned long)excRegs->spsr);
        // syscall number 存在 x8 寄存器中, x0 为参数 1; xregs 逆序保存: index = (XREGS_NUM - 1) - reg
        long syscall_num = (long)excRegs->xregs[(XREGS_NUM - 1) - 8];
        uintptr_t param0 = excRegs->xregs[(XREGS_NUM - 1) - 0];
        PRT_Printf("syscall number: %ld, param 0: 0x%lx\n", syscall_num, (unsigned long)param0);

        switch (syscall_num) {
            case 1:
                MyFirstSyscall((char *)param0);
                excRegs->xregs[(XREGS_NUM - 1) - 0] = 0; /* 返回值 0 (OS_OK) */
                break;
            default:
                PRT_Printf("Unimplemented syscall (num=%ld), returning -1 in x0.\n", syscall_num);
                excRegs->xregs[(XREGS_NUM - 1) - 0] = (uintptr_t)(-1L);
                break;
        }
    } else {
        PRT_Printf("Catch a non-SVC exception from EL0 (vec=%u, EC=0x%x, ESR=0x%lx, ELR=0x%lx, FAR=0x%lx).\n",
                   excType, ExcClass, (unsigned long)excRegs->esr,
                   (unsigned long)excRegs->elr, (unsigned long)excRegs->far);
    }
}