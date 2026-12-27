seq=[9824,15522,18553,3744,1466,1224,1111,676,65]
begin=8000
SPT,HPC=50,100
def tr_global(a,b): return abs(a//SPT-b//SPT)
def tr_trackcyl(a,b): return abs((a//SPT)%HPC-(b//SPT)%HPC)
def tr_cyl(a,b): return abs(a//(SPT*HPC)-b//(SPT*HPC))
def sec_abs(a,b): return abs(a%SPT-b%SPT)
def sec_fwd(a,b): return (b%SPT-a%SPT)%SPT
def sec_bwd(a,b): return (a%SPT-b%SPT)%SPT
for tn,tf in [('global',tr_global),('trackcyl',tr_trackcyl),('cyl',tr_cyl)]:
  for sn,sf in [('abs',sec_abs),('fwd',sec_fwd),('bwd',sec_bwd)]:
    total=9*4
    prev=begin
    for x in seq:
      total+=tf(prev,x)*2+sf(prev,x)*1
      prev=x
    print(tn,sn,total)
