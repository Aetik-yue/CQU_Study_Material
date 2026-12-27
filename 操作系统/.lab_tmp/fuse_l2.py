p='/root/fuse/libfuse-fuse-3.10.4/example/hello.c'
lines=open(p).read().split('\n')
out=[]
i=0
while i < len(lines):
    l=lines[i]
    if l.strip().startswith('/*static int xmp_mkdir'):
        out.append(l.replace('/*static int xmp_mkdir','static int xmp_mkdir'))
        i+=1
        continue
    if l.strip()=='}*/' and any('xmp_mkdir' in x for x in out[-20:]):
        out.append(l.replace('}*/','}'))
        i+=1
        continue
    if l.strip().startswith('//') and '.mkdir' in l and 'xmp_mkdir' in l:
        out.append(l.replace('//','',1))
        i+=1
        continue
    out.append(l)
    i+=1
open(p,'w').write('\n'.join(out))
print('patched')
