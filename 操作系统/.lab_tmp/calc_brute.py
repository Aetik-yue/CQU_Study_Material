seq=[9824,15522,18553,3744,1466,1224,1111,676,65]; begin=8000; SPT,HPC=50,100
funcs={
'd1':lambda a,b:abs(a-b),
'd2':lambda a,b:abs(a//SPT-b//SPT),
'd3':lambda a,b:abs((a//SPT)%HPC-(b//SPT)%HPC),
'd4':lambda a,b:abs(a//5000-b//5000),
'd5':lambda a,b:abs(a%SPT-b%SPT),
'd6':lambda a,b:(b%SPT-a%SPT)%SPT,
'd7':lambda a,b:(a%SPT-b%SPT)%SPT,
'd8':lambda a,b:abs(a%5000-b%5000),
'd9':lambda a,b:abs(a//HPC-b//HPC),
'd10':lambda a,b:abs(a%HPC-b%HPC),
'd11':lambda a,b:(b%HPC-a%HPC)%HPC,
'd12':lambda a,b:min((b%SPT-a%SPT)%SPT,(a%SPT-b%SPT)%SPT),
'd13':lambda a,b:abs((a//SPT)-(b//SPT))*HPC + abs(a%SPT-b%SPT),
'd14':lambda a,b:abs(a//(SPT*HPC)-b//(SPT*HPC))*HPC + abs((a//SPT)%HPC-(b//SPT)%HPC),
}
sums={k:0 for k in funcs}
for k,f in funcs.items():
  prev=begin
  for x in seq:
    sums[k]+=f(prev,x); prev=x
print(sums)
for k1 in funcs:
  for k2 in funcs:
    for w1 in [1,2]:
      for w2 in [1,2]:
        for tr in [0,36,9*4,9]:
          if sums[k1]*w1+sums[k2]*w2+tr==1060:
            print('MATCH',k1,w1,k2,w2,tr)
