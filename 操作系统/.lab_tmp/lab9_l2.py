p='/home/CQUCS/ucore-loongarch32-lab9/kern/fs/devs/dev_disk0.c'
s=open(p).read()
old="""    // LAB9 EXERCISE2: YOUR CODE
    //(1)Distinguish Read and Write by using the 'write' flag
    //(2)Move data between 'iobuf' and 'disk0_buf'
    //Note that the order of read and write operations is different
    //(3)Ensure 'copied' is a multiple of 'DISK0_BLKSIZE' and move date between'disk0_buf' and disk0
    //Your may need to use 'iobuf_move()' , 'disk0_write_blks_nolock()' and 'disk0_read_blks_nolock()' functions 
    }"""
new="""    // LAB9 EXERCISE2: YOUR CODE
    //(1)Distinguish Read and Write by using the 'write' flag
    //(2)Move data between 'iobuf' and 'disk0_buf'
    //Note that the order of read and write operations is different
    //(3)Ensure 'copied' is a multiple of 'DISK0_BLKSIZE' and move date between'disk0_buf' and disk0
    //Your may need to use 'iobuf_move()' , 'disk0_write_blks_nolock()' and 'disk0_read_blks_nolock()' functions 
        int copied;
        if (write) {
            iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 1, &copied);
            assert(copied == DISK0_BLKSIZE);
            disk0_write_blks_nolock(blkno, 1);
        } else {
            disk0_read_blks_nolock(blkno, 1);
            iobuf_move(iob, disk0_buffer, DISK0_BLKSIZE, 0, &copied);
            assert(copied == DISK0_BLKSIZE);
        }
        resid -= DISK0_BLKSIZE;
        blkno += 1;
    }"""
assert old in s, 'anchor not found'
s=s.replace(old,new,1)
open(p,'w').write(s)
print('patched disk0_io')
