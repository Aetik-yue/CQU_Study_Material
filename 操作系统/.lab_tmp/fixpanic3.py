p='/home/CQUCS/ucore-loongarch32-lab4-noanswer/kern/process/proc.c'
s=open(p).read()
s=s.replace('panic("load_icode: current->mm must be empty.\n");','panic("load_icode: current->mm must be empty.\n");')
open(p,'w').write(s)
s2=open(p).read()
i=s2.find('must be empty')
print(repr(s2[i-20:i+60]))
