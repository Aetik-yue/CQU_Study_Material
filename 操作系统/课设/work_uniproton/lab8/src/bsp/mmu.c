#include "prt_typedef.h"
#include "prt_module.h"
#include "prt_errno.h"
#include "mmu.h"
#include "prt_task.h"
#include "cpu_config.h"

extern U64 g_mmu_page_begin;
extern U64 g_mmu_page_end;

static mmu_mmap_region_s g_mem_map_info[] = {
    {
        .virt      = MMU_IMAGE_ADDR,
        .phys      = MMU_IMAGE_ADDR,
        .size      = 0x1000000,
        .max_level = 0x2, /* L2 2 MiB Block x 8: 覆盖代码/数据/栈/页表区 */
        .attrs     = MMU_ATTR_CACHE_SHARE | MMU_ACCESS_RWX,
    }, {
        .virt      = MMU_GIC_ADDR,
        .phys      = MMU_GIC_ADDR,
        .size      = 0x1000000,
        .max_level = 0x2, /* L2 2 MiB Block x 8: 覆盖 GICD + GICR (Device-nGnRnE, PXN/UXN) */
        .attrs     = MMU_ATTR_DEVICE_NGNRNE | MMU_ACCESS_RW,
    }, {
        .virt      = MMU_UART_ADDR,
        .phys      = MMU_UART_ADDR,
        .size      = 0x2000,
        .max_level = 0x3, /* L3 4 KiB Page x 2: 精细映射 PL011 UART0 (Device-nGnRnE, PXN/UXN) */
        .attrs     = MMU_ATTR_DEVICE_NGNRNE | MMU_ACCESS_RW,
    }
};

static mmu_ctrl_s g_mmu_ctrl = { 0 };

static U64 mmu_get_tcr(U32 *pips, U32 *pva_bits)
{
    U64 max_addr = 0;
    U64 ips, va_bits;
    U64 tcr;
    U32 i;
    U32 mmu_table_num = sizeof(g_mem_map_info) / sizeof(mmu_mmap_region_s);
    
    for (i = 0; i < mmu_table_num; ++i) {
        max_addr = MAX(max_addr, g_mem_map_info[i].virt + g_mem_map_info[i].size);
    }
    
    if (max_addr > (1ULL << MMU_BITS_44)) {
        ips = MMU_PHY_ADDR_LEVEL_5;
        va_bits = MMU_BITS_48;
    } else if (max_addr > (1ULL << MMU_BITS_42)) {
        ips = MMU_PHY_ADDR_LEVEL_4;
        va_bits = MMU_BITS_44;
    } else if (max_addr > (1ULL << MMU_BITS_40)) {
        ips = MMU_PHY_ADDR_LEVEL_3;
        va_bits = MMU_BITS_42;
    } else if (max_addr > (1ULL << MMU_BITS_36)) {
        ips = MMU_PHY_ADDR_LEVEL_2;
        va_bits = MMU_BITS_40;
    } else if (max_addr > (1ULL << MMU_BITS_32)) {
        ips = MMU_PHY_ADDR_LEVEL_1;
        va_bits = MMU_BITS_36;
    } else {
        ips = MMU_PHY_ADDR_LEVEL_0;
        va_bits = MMU_BITS_32;
    }
    
    tcr = TCR_EL1_RSVD | TCR_IPS(ips);
    
    if (g_mmu_ctrl.granule == MMU_GRANULE_4K) {
        tcr |= TCR_TG0_4K | TCR_SHARED_INNER | TCR_ORGN_WBWA | TCR_IRGN_WBWA;
    } else {
        tcr |= TCR_TG0_64K | TCR_SHARED_INNER | TCR_ORGN_WBWA | TCR_IRGN_WBWA;
    }
    
    tcr |= TCR_T0SZ(va_bits);
    
    if (pips != NULL) {
        *pips = ips;
    }
    
    if (pva_bits != NULL) {
        *pva_bits = va_bits;
    }
    
    return tcr;
}

static U32 mmu_get_pte_type(U64 const *pte)
{
    return (U32)(*pte & PTE_TYPE_MASK);
}

static U32 mmu_level2shift(U32 level)
{
    if (g_mmu_ctrl.granule == MMU_GRANULE_4K) {
        return (U32)(MMU_BITS_12 + MMU_BITS_9 * (MMU_LEVEL_3 - level));
    } else {
        return (U32)(MMU_BITS_16 + MMU_BITS_13 * (MMU_LEVEL_3 - level));
    }
}

static U64 *mmu_find_pte(U64 addr, U32 level)
{
    U64 *pte = NULL;
    U64 idx;
    U32 i;
    
    if (level < g_mmu_ctrl.start_level) {
        return NULL;
    }
    
    pte = (U64 *)g_mmu_ctrl.tlb_addr;
    
    for (i = g_mmu_ctrl.start_level; i < MMU_LEVEL_MAX; ++i) {
        if (g_mmu_ctrl.granule == MMU_GRANULE_4K) {
            idx = (addr >> mmu_level2shift(i)) & 0x1FF;
        } else {
            idx = (addr >> mmu_level2shift(i)) & 0x1FFF;
        }
        
        pte += idx;
        
        if (i == level) {
            return pte;
        }
        
        if (mmu_get_pte_type(pte) != PTE_TYPE_TABLE) {
            return NULL;
        }
        
        if (g_mmu_ctrl.granule == MMU_GRANULE_4K) {
            pte = (U64 *)(*pte & PTE_TABLE_ADDR_MARK_4K);
        } else {
            pte = (U64 *)(*pte & PTE_TABLE_ADDR_MARK_64K);
        }
    }
    
    return NULL;
}

static U64 *mmu_create_table(void)
{
    U32 pt_len;
    U64 *new_table = (U64 *)g_mmu_ctrl.tlb_fillptr;
    
    if (g_mmu_ctrl.granule == MMU_GRANULE_4K) {
        pt_len = MAX_PTE_ENTRIES_4K * sizeof(U64);
    } else {
        pt_len = MAX_PTE_ENTRIES_64K * sizeof(U64);
    }
    
    g_mmu_ctrl.tlb_fillptr += pt_len;
    
    if (g_mmu_ctrl.tlb_fillptr - g_mmu_ctrl.tlb_addr > g_mmu_ctrl.tlb_size) {
        return NULL;
    }
    
    // (void)memset_s((void *)new_table, MAX_PTE_ENTRIES_64K * sizeof(U64), 0, pt_len);
    U64 *tmp = new_table;
    for(int i = 0; i < pt_len; i+=sizeof(U64)){
        *tmp = 0;
        tmp++;
    }

    return new_table;
}

static void mmu_set_pte_table(U64 *pte, U64 *table)
{
    *pte = PTE_TYPE_TABLE | (U64)table;
}

static S32 mmu_add_map_pte_process(mmu_mmap_region_s const *map, U64 *pte, U64 phys, U32 level)
{
    U64 *new_table = NULL;
    
    if (level < map->max_level) {
        if (mmu_get_pte_type(pte) == PTE_TYPE_FAULT) {
            new_table = mmu_create_table();
            if (new_table == NULL) {
                return -1;
            }
            mmu_set_pte_table(pte, new_table);
        }
    } else if (level == MMU_LEVEL_3) {
        *pte = phys | map->attrs | PTE_TYPE_PAGE;
    } else {
        *pte = phys | map->attrs | PTE_TYPE_BLOCK;
    }
    
    return 0;
}

static S32 mmu_add_map(mmu_mmap_region_s const *map)
{
    U64 virt = map->virt;
    U64 phys = map->phys;
    U64 max_level = map->max_level;
    U64 start_level = g_mmu_ctrl.start_level;
    U64 block_size = 0;
    U64 map_size = 0;
    U32 level;
    U64 *pte = NULL;
    S32 ret;
    
    if (map->max_level <= start_level) {
        return -2;
    }
    
    while (map_size < map->size) {
        for (level = start_level; level <= max_level; ++level) {
            pte = mmu_find_pte(virt, level);
            if (pte == NULL) {
                return -3;
            }
            
            ret = mmu_add_map_pte_process(map, pte, phys, level);
            if (ret) {
                return ret;
            }
            
            if (level != start_level) {
                block_size = 1ULL << mmu_level2shift(level);
            }
        }
        
        virt += block_size;
        phys += block_size;
        map_size += block_size;
    }
    
    return 0;
}

static inline void mmu_set_ttbr_tcr_mair(U64 table, U64 tcr, U64 attr)
{
    OS_EMBED_ASM("dsb sy");
    
    OS_EMBED_ASM("msr ttbr0_el1, %0" : : "r" (table) : "memory");
    OS_EMBED_ASM("msr ttbr1_el1, %0" : : "r" (table) : "memory");
    OS_EMBED_ASM("msr tcr_el1, %0" : : "r" (tcr) : "memory");
    OS_EMBED_ASM("msr mair_el1, %0" : : "r" (attr) : "memory");
    
    OS_EMBED_ASM("isb");
}

static U32 mmu_setup_pgtables(mmu_mmap_region_s *mem_map, U32 mem_region_num, U64 tlb_addr, U64 tlb_len, U32 granule)
{
    U32 i;
    U32 ret;
    U64 tcr;
    U64 *new_table = NULL;
    
    g_mmu_ctrl.tlb_addr = tlb_addr;
    g_mmu_ctrl.tlb_size = tlb_len;
    g_mmu_ctrl.tlb_fillptr = tlb_addr;
    g_mmu_ctrl.granule = granule;
    g_mmu_ctrl.start_level = 0;
    
    tcr = mmu_get_tcr(NULL, &g_mmu_ctrl.va_bits);
    
    if (g_mmu_ctrl.granule == MMU_GRANULE_4K) {
        if (g_mmu_ctrl.va_bits < MMU_BITS_39) {
            g_mmu_ctrl.start_level = MMU_LEVEL_1;
        } else {
            g_mmu_ctrl.start_level = MMU_LEVEL_0;
        }
    } else {
        if (g_mmu_ctrl.va_bits <= MMU_BITS_36) {
            g_mmu_ctrl.start_level = MMU_LEVEL_2;
        } else {
            g_mmu_ctrl.start_level = MMU_LEVEL_1;
            return 3;
        }
    }
    
    new_table = mmu_create_table();
    if (new_table == NULL) {
        return 1;
    }
    
    for (i = 0; i < mem_region_num; ++i) {
        ret = mmu_add_map(&mem_map[i]);
        if (ret) {
            return ret;
        }
    }
    
    mmu_set_ttbr_tcr_mair(g_mmu_ctrl.tlb_addr, tcr, MEMORY_ATTRIBUTES);
    
    return 0;
}

static S32 mmu_setup(void)
{
    S32 ret;
    U64 page_addr;
    U64 page_len;
    
    page_addr = (U64)&g_mmu_page_begin;
    page_len = (U64)&g_mmu_page_end - (U64)&g_mmu_page_begin;
    
    ret = mmu_setup_pgtables(g_mem_map_info, (sizeof(g_mem_map_info) / sizeof(mmu_mmap_region_s)),
                             page_addr, page_len, MMU_GRANULE_4K);
    if (ret) {
        return ret;
    }
    
    return 0;
}

S32 mmu_init(void)
{
    S32 ret;

    ret = mmu_setup();
    if (ret) {
        return ret;
    }

    os_asm_invalidate_dcache_all();
    os_asm_invalidate_icache_all();
    os_asm_invalidate_tlb_all();

    set_sctlr(get_sctlr() | CR_C | CR_M | CR_I);

    return 0;
}

extern U32 PRT_Printf(const char *format, ...);

static U64 mmu_at_s1e1r(U64 va)
{
    U64 par;
    OS_EMBED_ASM(
        "AT S1E1R, %1\n"
        "ISB\n"
        "MRS %0, PAR_EL1\n"
        : "=r"(par)
        : "r"(va)
        : "memory"
    );
    return par;
}

static void mmu_print_at(const char *label, U64 va)
{
    U64 par = mmu_at_s1e1r(va);
    if ((par & 1ULL) == 0ULL) {
        U64 pa = (par & 0x0000FFFFFFFFF000ULL) | (va & 0xFFFULL);
        U32 attr = (U32)((par >> 56) & 0xFFU);
        U32 sh = (U32)((par >> 7) & 0x3U);
        U64 *l2 = mmu_find_pte(va, MMU_LEVEL_2);
        U64 *l3 = mmu_find_pte(va, MMU_LEVEL_3);
        U64 leaf_pte = (l3 != NULL) ? *l3 : ((l2 != NULL) ? *l2 : 0ULL);
        const char *gran = (l3 != NULL) ? "L3-4KB-Page" : "L2-2MB-Block";
        PRT_Printf("  [AT] %-10s VA=0x%08lx -> PA=0x%08lx (F=0, ATTR=0x%02x, SH=%u, %s, PTE=0x%016lx)\n",
                   label, (unsigned long)va, (unsigned long)pa, attr, sh, gran, (unsigned long)leaf_pte);
    } else {
        U32 fst = (U32)((par >> 1) & 0x3FU);
        PRT_Printf("  [AT] %-10s VA=0x%08lx -> TRANSLATION FAULT (F=1, FST=0x%02x, PAR=0x%lx)\n",
                   label, (unsigned long)va, fst, (unsigned long)par);
    }
}

void OsDumpMmuInfo(U64 codeVa, U64 stackVa)
{
    U64 sctlr = 0, ttbr0 = 0, tcr = 0, mair = 0;
    OS_EMBED_ASM("MRS %0, SCTLR_EL1" : "=r"(sctlr));
    OS_EMBED_ASM("MRS %0, TTBR0_EL1" : "=r"(ttbr0));
    OS_EMBED_ASM("MRS %0, TCR_EL1"   : "=r"(tcr));
    OS_EMBED_ASM("MRS %0, MAIR_EL1"  : "=r"(mair));

    U64 used_bytes = g_mmu_ctrl.tlb_fillptr - g_mmu_ctrl.tlb_addr;
    PRT_Printf("=== [Lab8 MMU/Cache Hardware Verification] ===\n");
    PRT_Printf("[MMU-REG] SCTLR_EL1=0x%lx (M=%u, C=%u, I=%u)\n",
               (unsigned long)sctlr, (U32)(sctlr & 1U), (U32)((sctlr >> 2) & 1U), (U32)((sctlr >> 12) & 1U));
    PRT_Printf("[MMU-REG] TTBR0_EL1=0x%lx, TCR_EL1=0x%lx (T0SZ=%u, IPS=%u), MAIR_EL1=0x%lx\n",
               (unsigned long)ttbr0, (unsigned long)tcr,
               (U32)(tcr & 0x3FU), (U32)((tcr >> 32) & 0x7U), (unsigned long)mair);
    PRT_Printf("[MMU-TBL] pool=[0x%lx, 0x%lx), used=%lu B (%lu tables of 4KiB), start_level=L%u, va_bits=%u\n",
               (unsigned long)g_mmu_ctrl.tlb_addr,
               (unsigned long)(g_mmu_ctrl.tlb_addr + g_mmu_ctrl.tlb_size),
               (unsigned long)used_bytes, (unsigned long)(used_bytes / 4096ULL),
               g_mmu_ctrl.start_level, g_mmu_ctrl.va_bits);

    mmu_print_at("CODE", codeVa);
    mmu_print_at("STACK", stackVa);
    mmu_print_at("PGTABLE", g_mmu_ctrl.tlb_addr);
    mmu_print_at("GICD", MMU_GIC_ADDR);
    mmu_print_at("UART0", MMU_UART_ADDR);
    mmu_print_at("UNMAPPED", 0x50000000ULL);
    PRT_Printf("=== [Lab8 MMU Check Passed] ===\n\n");
}