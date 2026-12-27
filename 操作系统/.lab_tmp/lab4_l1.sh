set -e
cd /home/CQUCS/ucore_cqu_2024_lab5
python3 - <<'PY'
p='kern/process/proc.c'
s=open(p).read()
old="""    // LAB5 YOUR CODE EX1 -----------------
    // use kmalloc to alloc space for pipe_port


    // LAB5 YOUR CODE EX1 -----------------"""
new="""    // LAB5 YOUR CODE EX1 -----------------
    // use kmalloc to alloc space for pipe_port
    ppt0 = (struct pipe_port*)kmalloc(sizeof(struct pipe_port));
    ppt1 = (struct pipe_port*)kmalloc(sizeof(struct pipe_port));

    // LAB5 YOUR CODE EX1 -----------------"""
assert old in s, "anchor not found"
s=s.replace(old,new,1)
open(p,'w').write(s)
print("patched pipealloc")
PY
mkdir -p /data/workspace/myshixun/step1
cat proc.c > /data/workspace/myshixun/step1/a.txt
wc -l /data/workspace/myshixun/step1/a.txt
