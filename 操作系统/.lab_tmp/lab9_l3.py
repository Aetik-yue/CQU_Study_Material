p='/home/CQUCS/ucore-loongarch32-lab9/kern/driver/intr.c'
s=open(p).read()
old='''void
intr_enable(void) {
	__csrxchg(, , );
}

/* intr_disable - disable irq interrupt */
void
intr_disable(void) {
	__csrxchg(, , );
}'''
new='''void
intr_enable(void) {
	__csrxchg(LISA_CSR_CRMD_IE, LISA_CSR_CRMD_IE, LISA_CSR_CRMD);
}

/* intr_disable - disable irq interrupt */
void
intr_disable(void) {
	__csrxchg(0, LISA_CSR_CRMD_IE, LISA_CSR_CRMD);
}'''
assert old in s, 'anchor not found'
s=s.replace(old,new,1)
open(p,'w').write(s)
print('patched intr.c')
