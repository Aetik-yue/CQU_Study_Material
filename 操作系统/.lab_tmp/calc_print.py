seq=[9824,15522,18553,3744,1466,1224,1111,676,65]; begin=8000; SPT,HPC=50,100
T={
'global':lambda a,b:abs(a//SPT-b//SPT),
'trackcyl':lambda a,b:abs((a//SPT)%HPC-(b//SPT)%HPC),
'cyl':lambda a,b:abs(a//5000-b//5000),
'by_hpc':lambda a,b:abs(a//HPC-b//HPC),
'by_hpc_cyl':lambda a,b:abs((a//HPC)%5000-(b//HPC)%5000),
}
S={
'abs':lambda a,b:abs(a%SPT-b%SPT),
'fwd':lambda a,b:(b%SPT-a%SPT)%SPT,
'bwd':lambda a,b:(a%SPT-b%SPT)%SPT,
'min':lambda a,b:min((b%SPT-a%SPT)%SPT,(a%SPT-b%SPT)%SPT),
}
for tn,tf in T.items():
  tot=0; prev=begin
  for x in seq: tot+=tf(prev,x); prev=x
  print('T',tn,tot)
for sn,sf in S.items():
  tot=0; prev=begin
  for x in seq: tot+=sf(prev,x); prev=x
  print('S',sn,tot)
