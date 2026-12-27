p='/home/CQUCS/ucore-loongarch32-lab9/kern/fs/devs/dev_disk0.c'
s=open(p).read()
s=s.replace("iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 1, &copied);","iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 0, &copied);",1)
s=s.replace("iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 0, &copied);","iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 1, &copied);",1)
open(p,'w').write(s)
print('swapped m2b flags')
