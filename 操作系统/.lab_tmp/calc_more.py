seq=[9824,15522,18553,3744,1466,1224,1111,676,65]; begin=8000; SPT=50
funcs={
'absdiff_mod':lambda a,b:abs(a-b)%SPT,
'diff_mod':lambda a,b:(a-b)%SPT,
'negdiff_mod':lambda a,b:(b-a)%SPT,
'sector_plus_track':lambda a,b:abs(a%SPT-b%SPT)+abs((a//SPT)%100-(b//SPT)%100),
}
for k,f in funcs.items():
  prev=begin; tot=0
  for x in seq: tot+=f(prev,x); prev=x
  print(k,tot)
