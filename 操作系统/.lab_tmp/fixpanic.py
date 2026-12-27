p='/home/CQUCS/ucore-loongarch32-lab4-noanswer/kern/process/proc.c'
s=open(p).read()
bad='panic("load_icode: current->mm must be empty.\n");'
good='panic("load_icode: current->mm must be empty.\n");'
print('found', bad in s)
s=s.replace(bad,good,1)
open(p,'w').write(s)
