seq=[9824,15522,18553,3744,1466,1224,1111,676,65]; begin=8000; SPT,HPC=50,100
def d2(a,b): return abs(a//SPT-b//SPT)
def d3(a,b): return abs((a//SPT)%HPC-(b//SPT)%HPC)
def d4(a,b): return abs(a//5000-b//5000)
def d5(a,b): return abs(a%SPT-b%SPT)
def d6(a,b): return (b%SPT-a%SPT)%SPT
def d7(a,b): return (a%SPT-b%SPT)%SPT
def d8(a,b): return abs(a%5000-b%5000)
def d9(a,b): return abs(a//HPC-b//HPC)
def d10(a,b): return abs(a%HPC-b%HPC)
def d11(a,b): return (b%HPC-a%HPC)%HPC
def d12(a,b): return min((b%SPT-a%SPT)%SPT,(a%SPT-b%SPT)%SPT)
def d14(a,b): return d4(a,b)*HPC+d3(a,b)
def d15(a,b): return d4(a,b)*HPC
def d16(a,b): return d2(a,b)-d3(a,b)
def d17(a,b): return d2(a,b)-d4(a,b)*HPC
F={n:f for n,f in locals().copy().items() if n.startswith('d') and callable(f)}
S={}
for n,f in F.items():
  s=0; prev=begin
  for x in seq: s+=f(prev,x); prev=x
  S[n]=s
print(S)
for n1,s1 in S.items():
  for n2,s2 in S.items():
    if n1>=n2: continue
    for c1 in range(0,4):
      for c2 in range(0,4):
        if c1*s1+c2*s2==1024:
          print('combo',n1,c1,n2,c2)
