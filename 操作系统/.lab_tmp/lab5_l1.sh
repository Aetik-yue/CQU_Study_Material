set -e
cd /home/CQUCS/ucore-loongarch32-lab4-noanswer
# enable LAB4
sed -i 's/^# LAB4\t:= -DLAB4_EX1 -DLAB4_EX2/LAB4\t:= -DLAB4_EX1 -DLAB4_EX2/' Makefile
grep -n '^LAB4' Makefile
chmod +x tools/mksfs
python3 - <<'PY'
p='kern/fs/sfs/sfs_inode.c'
lines=open(p).read().split('\n')
start=next(i for i,l in enumerate(lines) if 'LAB4:EXERCISE1 YOUR CODE HINT' in l)
end=next(i for i in range(start,len(lines)) if lines[i].strip()=='#endif')
block=[
"    if((blkoff = offset % SFS_BLKSIZE)!= 0) {",
"        size = (nblks != 0) ? (SFS_BLKSIZE - blkoff) : (endpos - offset);",
"        if((ret = sfs_bmap_load_nolock(sfs, sin, blkno, &ino)) != 0)",
"            goto out;",
"        if ((ret = sfs_buf_op(sfs, buf, size, ino, blkoff)) != 0)",
"            goto out;",
"        alen += size;",
"        if (nblks == 0)",
"            goto out;",
"        buf += size, blkno ++, nblks --;",
"    }",
"    size = SFS_BLKSIZE;",
"    while(nblks != 0) {",
"        if((ret = sfs_bmap_load_nolock(sfs, sin, blkno, &ino)) != 0)",
"            goto out;",
"        if((ret = sfs_block_op(sfs, buf, ino, 1)) != 0)",
"            goto out;",
"        alen += size, buf += size, blkno ++, nblks --;",
"    }",
"    if((size = endpos % SFS_BLKSIZE) != 0) {",
"        if((ret = sfs_bmap_load_nolock(sfs, sin, blkno, &ino)) != 0)",
"            goto out;",
"        if((ret = sfs_buf_op(sfs, buf, size, ino, 0)) != 0)",
"            goto out;",
"        alen += size;",
"    }",
]
lines[end:end]=block
open(p,'w').write('\n'.join(lines))
print("patched sfs_io_nolock before line", end)
PY
find . -type f | xargs -n 5 touch
make clean >/dev/null 2>&1
make >/tmp/build_lab4.log 2>&1 || { tail -40 /tmp/build_lab4.log; exit 1; }
ls -la obj/ucore-kernel-initrd 2>/dev/null || ls obj | head
