p='/home/CQUCS/ucore-loongarch32-lab4-noanswer/kern/process/proc.c'
data=open(p,'rb').read()
i=data.find(b'load_icode: current->mm must be empty.')
print(repr(data[i-20:i+80]))
