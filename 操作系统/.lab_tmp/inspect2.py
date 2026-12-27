p='/home/CQUCS/ucore-loongarch32-lab4-noanswer/kern/process/proc.c'
lines=open(p,'rb').read().split(b'\n')
for i,l in enumerate(lines,1):
    if b'must be empty' in l:
        print(i, repr(l))
