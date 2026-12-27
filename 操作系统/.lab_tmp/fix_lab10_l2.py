p = '/home/CQUCS/ucore-loongarch32-lab10-noanswer/kern/iotest/bio_request_test.c'
s = open(p).read()
old = '''    int current_cylinder = current_block / (SPT * HPC);
    int next_cylinder = next_block / (SPT * HPC);
    int current_track = (current_block / SPT) % HPC;
    int next_track = (next_block / SPT) % HPC;
    int track_distance = ABS(current_cylinder - next_cylinder) * HPC
                       + ABS(current_track - next_track);
    return track_distance;'''
new = '''    int current_cylinder = current_block / (SPT * HPC);
    int next_cylinder = next_block / (SPT * HPC);
    int track_distance = ABS(current_cylinder - next_cylinder);
    return track_distance * TRACK_SEEK_TIME;'''
assert old in s, 'track block not found'
s = s.replace(old, new, 1)
open(p, 'w').write(s)
print('fixed track time formula')
