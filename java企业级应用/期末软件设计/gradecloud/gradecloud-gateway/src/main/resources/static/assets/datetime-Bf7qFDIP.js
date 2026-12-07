const n=(t,r)=>{if(t==null)return"-";const e=String(t).trim();return e?e.replace("T"," ").slice(0,r):"-"},T=t=>n(t,16),s=t=>{const r=n(t,16);return r==="-"?r:r.slice(5)};export{T as a,s as f};
