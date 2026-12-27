p='/data/workspace/myshixun/step2/tishi.txt'
lines=open(p, errors='replace').read().split('\n')
start=next(i for i,x in enumerate(lines) if 'CYLINDERS =' in x)
end=next(i for i in range(start,len(lines)) if lines[i].strip().startswith('time ='))
out='\n'.join(lines[start:end+1])+'\n'
open(p,'w').write(out)
print(out)
