p='/home/CQUCS/ucore-loongarch32-lab9/kern/fs/iobuf.c'
s=open(p).read()
old="""// LAB9 EXERCISE1: YOUR CODE
//(1)Determine whether the data size to be transferred is greater than 0Determine if Alen is greater than 0
//(2)Determine the direction of transmission based on m2b
//(3)transfer date and update iobuf
//You may need use the 'memmove()' and  'iobuf_skip()' functions

    if (copiedp != NULL) {"""
new="""// LAB9 EXERCISE1: YOUR CODE
//(1)Determine whether the data size to be transferred is greater than 0Determine if Alen is greater than 0
//(2)Determine the direction of transmission based on m2b
//(3)transfer date and update iobuf
//You may need use the 'memmove()' and  'iobuf_skip()' functions
    if (alen > 0) {
        void *src = iob->io_base, *dst = data;
        if (m2b) {
            void *tmp = src;
            src = dst, dst = tmp;
        }
        memmove(dst, src, alen);
        iobuf_skip(iob, alen);
        len -= alen;
    }

    if (copiedp != NULL) {"""
assert old in s, 'anchor not found'
s=s.replace(old,new,1)
open(p,'w').write(s)
print('patched iobuf_move')
