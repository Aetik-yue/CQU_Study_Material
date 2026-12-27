p='/root/fuse/libfuse-fuse-3.10.4/example/hello.c'
lines=open(p).read().split('\n')
out=[]; inrename=False
for l in lines:
    if l.strip().startswith('/*static int xmp_rename'):
        out.append(l.replace('/*static int xmp_rename','static int xmp_rename'))
        inrename=True
        continue
    if inrename and l.strip()=='}*/':
        out.append(l.replace('}*/','}'))
        inrename=False
        continue
    if l.strip().startswith('//') and '.rename' in l and 'xmp_rename' in l:
        out.append(l.replace('//','',1))
        continue
    out.append(l)
open(p,'w').write('\n'.join(out))
print('patched rename')
