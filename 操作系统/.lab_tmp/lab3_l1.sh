set -e
cd /home/CQUCS/ucore-loongarch32-lab3-noanswer
# uncomment LAB3 line
sed -i 's/^# LAB3\t:= -DLAB3_EX1 -DLAB3_EX2/LAB3\t:= -DLAB3_EX1 -DLAB3_EX2/' Makefile
grep -n 'LAB3' Makefile | head -3
python3 - <<'PY'
p='kern/process/proc.c'
s=open(p).read()
old="""     *          tf->tf_regs.reg_r[LOONGARCH_REG_SP] should be the top addr of user stack (USTACKTOP)
     */

    #endif"""
new="""     *          tf->tf_regs.reg_r[LOONGARCH_REG_SP] should be the top addr of user stack (USTACKTOP)
     */
    tf->tf_era = elf->e_entry;
    tf->tf_regs.reg_r[LOONGARCH_REG_SP] = USTACKTOP;
    uint32_t status = 0;
    status |= PLV_USER; // set plv=3(User Mode)
    status |= CSR_CRMD_IE;
    tf->tf_prmd = status;
    #endif"""
assert old in s, "anchor not found"
s=s.replace(old,new,1)
open(p,'w').write(s)
print("patched proc.c")
PY
which loongarch32r-linux-gnusf-gcc || ls /opt
