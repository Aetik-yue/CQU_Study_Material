p='/home/CQUCS/ucore-loongarch32-lab10-noanswer/kern/iotest/io_scheduler.c'
s=open(p).read()
old='''#ifdef LAB10_EX1
    // LAB10 EXERCISE1: YOUR CODE
#endif
    request_count = 0;'''
new='''#ifdef LAB10_EX1
    // LAB10 EXERCISE1: YOUR CODE
    int n = 0;
    struct bio *p;
    for (p = list_head_look->next; p != NULL && p->block_num != -1; p = p->next) {
        if (p == disk_head_look) {
            continue;
        }
        traversed_blocks[n ++] = p->block_num;
    }

    int head = disk_head_look->block_num;
    int *ordered = (int*)kmalloc(n * sizeof(int));
    int m = 0;
    if (direction_look >= 0) {
        int i;
        for (i = 0; i < n; i ++) {
            if (traversed_blocks[i] >= head) {
                break;
            }
        }
        for (int j = i; j < n; j ++) {
            ordered[m ++] = traversed_blocks[j];
        }
        for (int j = i - 1; j >= 0; j --) {
            ordered[m ++] = traversed_blocks[j];
        }
    }
    else {
        int i;
        for (i = n - 1; i >= 0; i --) {
            if (traversed_blocks[i] <= head) {
                break;
            }
        }
        for (int j = i; j >= 0; j --) {
            ordered[m ++] = traversed_blocks[j];
        }
        for (int j = i + 1; j < n; j ++) {
            ordered[m ++] = traversed_blocks[j];
        }
    }

    for (int i = 0; i < m; i ++) {
        traversed_blocks[i] = ordered[i];
        kprintf("%d\t", ordered[i]);
        disk_head_look->block_num = ordered[i];
    }
    kprintf("\n");
    kfree(ordered);

    p = list_head_look->next;
    while (p != NULL && p->block_num != -1) {
        struct bio *next = p->next;
        if (p != disk_head_look) {
            kfree(p);
        }
        p = next;
    }
    list_head_look->next = disk_head_look;
    disk_head_look->prev = list_head_look;
    disk_head_look->next = list_tail_look;
    list_tail_look->prev = disk_head_look;
    *size = m;
#endif
    request_count = 0;'''
assert old in s, 'anchor not found'
s=s.replace(old,new,1)
open(p,'w').write(s)
print('patched look_schedule')
