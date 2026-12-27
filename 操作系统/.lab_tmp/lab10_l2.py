p = '/home/CQUCS/ucore-loongarch32-lab10-noanswer/kern/iotest/bio_request_test.c'
s = open(p).read()

old1 = '''static int calculate_track_to_track_time(int current_block, int next_block) {
#ifdef LAB10_EX2
    // LAB10 EXERCISE2: YOUR CODE
#endif
}'''
new1 = '''static int calculate_track_to_track_time(int current_block, int next_block) {
#ifdef LAB10_EX2
    // LAB10 EXERCISE2: YOUR CODE
    int current_cylinder = current_block / (SPT * HPC);
    int next_cylinder = next_block / (SPT * HPC);
    int current_track = (current_block / SPT) % HPC;
    int next_track = (next_block / SPT) % HPC;
    int track_distance = ABS(current_cylinder - next_cylinder) * HPC
                       + ABS(current_track - next_track);
    return track_distance;
#endif
}'''
assert old1 in s, 'anchor1 not found'
s = s.replace(old1, new1, 1)

old2 = '''static int calculate_sector_to_sector_time(int current_block, int next_block) {
#ifdef LAB10_EX2
    // LAB10 EXERCISE2: YOUR CODE
#endif
}'''
new2 = '''static int calculate_sector_to_sector_time(int current_block, int next_block) {
#ifdef LAB10_EX2
    // LAB10 EXERCISE2: YOUR CODE
    int current_sector = current_block % SPT;
    int next_sector = next_block % SPT;
    int sector_distance = (next_sector - current_sector + SPT) % SPT;
    return sector_distance * SECTOR_SEEK_TIME;
#endif
}'''
assert old2 in s, 'anchor2 not found'
s = s.replace(old2, new2, 1)

old3 = '''static int measure_time(int* traversed_blocks, int size, int begin_pos, int direction) {
#ifdef LAB10_EX2
    // LAB10 EXERCISE2: YOUR CODE
    return 0;
#endif
}'''
new3 = '''static int measure_time(int* traversed_blocks, int size, int begin_pos, int direction) {
#ifdef LAB10_EX2
    // LAB10 EXERCISE2: YOUR CODE
    int total_time = 0;
    int current_block = begin_pos;
    for (int i = 0; i < size; i ++) {
        total_time += TIME_DATA_BLOCK_TRANSFER;
        total_time += calculate_track_to_track_time(current_block, traversed_blocks[i]);
        total_time += calculate_sector_to_sector_time(current_block, traversed_blocks[i]);
        current_block = traversed_blocks[i];
    }
    return total_time;
#endif
}'''
assert old3 in s, 'anchor3 not found'
s = s.replace(old3, new3, 1)
open(p, 'w').write(s)
print('patched bio_request_test.c')
