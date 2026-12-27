p='/home/CQUCS/ucore-loongarch32-lab4-noanswer/kern/process/proc.c'
lines=open(p).read().split('\n')
for i in range(len(lines)-1):
    if lines[i].strip().startswith('panic("load_icode: current->mm must be empty.') and lines[i].rstrip().endswith('empty.'):
        print('fixing line', i+1, repr(lines[i]), repr(lines[i+1]))
        indent=' ' * (len(lines[i]) - len(lines[i].lstrip()))
        lines[i]=indent+'panic("load_icode: current->mm must be empty.\n");'
        del lines[i+1]
        break
open(p,'w').write('\n'.join(lines))
