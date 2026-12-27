import subprocess
raw='/tmp/lab10_raw.txt'
lines=open(raw, errors='replace').read().split('\n')
end=next(i for i,x in enumerate(lines) if x.strip().startswith('time ='))
out='\n'.join(lines[:end+1])+'\n'
open('/data/workspace/myshixun/step2/tishi.txt','w').write(out)
print('lines', len(lines), 'end', end)
print('\n'.join(lines[max(0,end-6):end+1]))
