set -e
cd /home/CQUCS/ucore_cqu_2024_lab5
python3 - <<'PY'
p='kern/process/proc.c'
lines=open(p).read().split('\n')
idxs=[i for i,l in enumerate(lines) if l.strip()=='//LAB5 YOUR CODE EX2 -----------------']
print("markers:", idxs)
assert len(idxs)>=2
i=idxs[0]
block=[
"            int x = 0;",
"            for (; x < size; x += 1) {",
"                *(pi->addr + w + x) = *(msg + x + w);",
"            }",
"            pi->nwrite += size;",
"            w += size;",
]
lines[i+1:i+1]=block
open(p,'w').write('\n'.join(lines))
print("patched pipewrite")
PY
sed -n '1310,1335p' kern/process/proc.c
find . -type f | xargs -n 5 touch
make clean >/dev/null 2>&1
make >/tmp/build_lab5.log 2>&1 || { tail -40 /tmp/build_lab5.log; exit 1; }
ls -la obj/ucore-kernel-piggy 2>/dev/null || ls obj/
