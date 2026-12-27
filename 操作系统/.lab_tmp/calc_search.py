seq=[9824,15522,18553,3744,1466,1224,1111,676,65]
begin=8000
SPT,HPC,CYL=50,100,200
def f_global_track(a,b): return abs(a//SPT-b//SPT)
def f_track_in_cyl(a,b): return abs((a//SPT)%HPC-(b//SPT)%HPC)
def f_cyl(a,b): return abs(a//(SPT*HPC)-b//(SPT*HPC))
def f_by_hpc(a,b): return abs(a//HPC-b//HPC)
def f_by_hpc_cyl(a,b): return abs((a//HPC)%(SPT*HPC)-(b//HPC)%(SPT*HPC))
def f_by_1000(a,b): return abs(a//1000-b//1000)
def f_by_500(a,b): return abs(a//500-b//500)
def f_sec_abs(a,b): return abs(a%SPT-b%SPT)
def f_sec_fwd(a,b): return (b%SPT-a%SPT)%SPT
def f_sec_bwd(a,b): return (a%SPT-b%SPT)%SPT
def f_sec_min(a,b): return min((b%SPT-a%SPT)%SPT,(a%SPT-b%SPT)%SPT)
def f_sec_abs_hpc(a,b): return abs(a%HPC-b%HPC)
def f_sec_fwd_hpc(a,b): return (b%HPC-a%HPC)%HPC
def f_sec_min_hpc(a,b): return min((b%HPC-a%HPC)%HPC,(a%HPC-b%HPC)%HPC)
tracks={'global_track':f_global_track,'track_in_cyl':f_track_in_cyl,'cyl':f_cyl,'by_hpc':f_by_hpc,'by_hpc_cyl':f_by_hpc_cyl,'by_1000':f_by_1000,'by_500':f_by_500}
secs={'abs':f_sec_abs,'fwd':f_sec_fwd,'bwd':f_sec_bwd,'min':f_sec_min,'abs_hpc':f_sec_abs_hpc,'fwd_hpc':f_sec_fwd_hpc,'min_hpc':f_sec_min_hpc}
# try both direction handling: raw sequence order; and sector normalized based on movement direction of each step
for tn,tf in tracks.items():
  for sn,sf in secs.items():
    for transfers in [0,36,40,9*4]:
      total=transfers
      prev=begin
      for x in seq:
        total += tf(prev,x)*2 + sf(prev,x)*1
        prev=x
      if total==1060:
        print('MATCH',tn,sn,'transfer',transfers)
