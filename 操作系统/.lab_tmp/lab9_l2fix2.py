p = '/home/CQUCS/ucore-loongarch32-lab9/kern/fs/devs/dev_disk0.c'
s = open(p).read()
old = """        int copied;
        if (write) {
            iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 1, &copied);
            assert(copied == DISK0_BLKSIZE);
            disk0_write_blks_nolock(blkno, 1);
        } else {
            disk0_read_blks_nolock(blkno, 1);
            iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 0, &copied);
            assert(copied == DISK0_BLKSIZE);
        }"""
new = """        int copied;
        if (write) {
            iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 0, &copied);
            assert(copied == DISK0_BLKSIZE);
            disk0_write_blks_nolock(blkno, 1);
        } else {
            disk0_read_blks_nolock(blkno, 1);
            iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 1, &copied);
            assert(copied == DISK0_BLKSIZE);
        }"""
assert old in s, 'block not found'
s = s.replace(old, new, 1)
open(p, 'w').write(s)
print('fixed block')
