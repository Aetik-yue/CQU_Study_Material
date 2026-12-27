set -e
cd /home/CQUCS/ucore-loongarch32-lab3-noanswer
python3 - <<'PY'
p='kern/mm/pmm.c'
s=open(p).read()
old="""			 * (4) build the map of phy addr of  nage with the linear addr start
			 */


#endif"""
new="""			 * (4) build the map of phy addr of  nage with the linear addr start
			 */
			uintptr_t src_kvaddr = page2kva(page);
			uintptr_t dst_kvaddr = page2kva(npage);
			memcpy((void *)dst_kvaddr, (void *)src_kvaddr, PGSIZE);
			ret = page_insert(to, npage, start, perm);
#endif"""
assert old in s, "anchor not found"
s=s.replace(old,new,1)
open(p,'w').write(s)
print("patched pmm.c copy_range")
PY
make clean >/dev/null 2>&1
make >/tmp/build2.log 2>&1 || { tail -30 /tmp/build2.log; exit 1; }
ls -la obj/ucore-kernel-piggy
