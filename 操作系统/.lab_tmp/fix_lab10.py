p = '/home/CQUCS/ucore-loongarch32-lab10-noanswer/kern/iotest/io_scheduler.c'
s = open(p).read()
bad = 'kprintf("\n");'
good = 'kprintf("' + chr(92) + 'n");'
print('found:', bad in s)
s = s.replace(bad, good, 1)
open(p, 'w').write(s)
