/* BlindMate — colour maths, naming and matching */
/* =================== COLOUR MATHS =================== */
const cl=(v,a,b)=>Math.max(a,Math.min(b,v));
function hx(r,g,b){return '#'+[r,g,b].map(v=>cl(Math.round(v),0,255).toString(16).padStart(2,'0')).join('').toUpperCase();}
function unhex(h){h=h.replace('#','');return [parseInt(h.slice(0,2),16),parseInt(h.slice(2,4),16),parseInt(h.slice(4,6),16)];}
function rgb2lab(r,g,b){
  let R=r/255,G=g/255,B=b/255;
  R=R>.04045?Math.pow((R+.055)/1.055,2.4):R/12.92;
  G=G>.04045?Math.pow((G+.055)/1.055,2.4):G/12.92;
  B=B>.04045?Math.pow((B+.055)/1.055,2.4):B/12.92;
  let X=(R*.4124+G*.3576+B*.1805)/.95047,
      Y=(R*.2126+G*.7152+B*.0722),
      Z=(R*.0193+G*.1192+B*.9505)/1.08883;
  const f=t=>t>.008856?Math.cbrt(t):(7.787*t+16/116);
  X=f(X);Y=f(Y);Z=f(Z);
  return [116*Y-16,500*(X-Y),200*(Y-Z)];
}
function rgb2hsl(r,g,b){
  r/=255;g/=255;b/=255;
  const mx=Math.max(r,g,b),mn=Math.min(r,g,b),d=mx-mn;let h=0;
  if(d){ if(mx===r)h=((g-b)/d)%6; else if(mx===g)h=(b-r)/d+2; else h=(r-g)/d+4; h*=60; if(h<0)h+=360;}
  const l=(mx+mn)/2, s=d?d/(1-Math.abs(2*l-1)):0;
  return [Math.round(h),Math.round(s*100),Math.round(l*100)];
}
function hsl2rgb(h,s,l){
  s/=100;l/=100;
  const c=(1-Math.abs(2*l-1))*s, x=c*(1-Math.abs((h/60)%2-1)), m=l-c/2;
  let t=[0,0,0];h=((h%360)+360)%360;
  if(h<60)t=[c,x,0];else if(h<120)t=[x,c,0];else if(h<180)t=[0,c,x];
  else if(h<240)t=[0,x,c];else if(h<300)t=[x,0,c];else t=[c,0,x];
  return t.map(v=>Math.round((v+m)*255));
}
function rgb2cmyk(r,g,b){
  const R=r/255,G=g/255,B=b/255,k=1-Math.max(R,G,B);
  if(k>=1)return [0,0,0,100];
  return [Math.round((1-R-k)/(1-k)*100),Math.round((1-G-k)/(1-k)*100),Math.round((1-B-k)/(1-k)*100),Math.round(k*100)];
}
function dE(l1,l2){ /* CIEDE2000 */
  const [L1,a1,b1]=l1,[L2,a2,b2]=l2, rad=Math.PI/180;
  const C1=Math.hypot(a1,b1),C2=Math.hypot(a2,b2),Cb=(C1+C2)/2;
  const G=.5*(1-Math.sqrt(Math.pow(Cb,7)/(Math.pow(Cb,7)+Math.pow(25,7))));
  const A1=(1+G)*a1,A2=(1+G)*a2;
  const Cp1=Math.hypot(A1,b1),Cp2=Math.hypot(A2,b2);
  let h1=Math.atan2(b1,A1)/rad; if(h1<0)h1+=360;
  let h2=Math.atan2(b2,A2)/rad; if(h2<0)h2+=360;
  const dL=L2-L1,dC=Cp2-Cp1;
  let dh=0; if(Cp1*Cp2!==0){dh=h2-h1; if(dh>180)dh-=360; else if(dh<-180)dh+=360;}
  const dH=2*Math.sqrt(Cp1*Cp2)*Math.sin(dh/2*rad);
  const Lb=(L1+L2)/2,Cbp=(Cp1+Cp2)/2;
  let hb=h1+h2; if(Cp1*Cp2!==0){ if(Math.abs(h1-h2)>180)hb+=360; hb/=2;} else hb=h1+h2;
  const T=1-.17*Math.cos((hb-30)*rad)+.24*Math.cos(2*hb*rad)+.32*Math.cos((3*hb+6)*rad)-.2*Math.cos((4*hb-63)*rad);
  const dTh=30*Math.exp(-Math.pow((hb-275)/25,2));
  const Rc=2*Math.sqrt(Math.pow(Cbp,7)/(Math.pow(Cbp,7)+Math.pow(25,7)));
  const Sl=1+(.015*Math.pow(Lb-50,2))/Math.sqrt(20+Math.pow(Lb-50,2));
  const Sc=1+.045*Cbp, Sh=1+.015*Cbp*T, Rt=-Math.sin(2*dTh*rad)*Rc;
  return Math.sqrt(Math.pow(dL/Sl,2)+Math.pow(dC/Sc,2)+Math.pow(dH/Sh,2)+Rt*(dC/Sc)*(dH/Sh));
}
const NL=NAMES.map(n=>({n:n[0],hex:'#'+n[1],lab:rgb2lab(...unhex(n[1]))}));
const PL=PANTONE.map(p=>({n:p[0],hex:'#'+p[1],lab:rgb2lab(...unhex(p[1]))}));
function nearest(list,lab){let best=list[0],bd=1e9;for(const e of list){const d=dE(lab,e.lab);if(d<bd){bd=d;best=e;}}return {...best,d:bd};}

function describe(r,g,b){
  const lab=rgb2lab(r,g,b),[h,s,l]=rgb2hsl(r,g,b);
  const nm=nearest(NL,lab), pt=nearest(PL,lab);
  const chroma=Math.hypot(lab[1],lab[2]);
  let tone='';
  if(chroma<6) tone = l>85?'A near-white neutral':l<14?'A near-black neutral':l>60?'A light neutral grey':l<35?'A dark neutral grey':'A neutral grey';
  else{
    const light = l>74?'light':l<20?'deep':l<38?'dark':'mid-tone';
    const sat = chroma<14?'muted':chroma<28?'soft':chroma<48?'rich':'vivid';
    const warm = (h<65||h>325)?'warm':(h>=65&&h<=175)?'cool green':'cool';
    tone=`A ${light}, ${sat} ${warm} tone`;
  }
  return {r,g,b,lab,hex:hx(r,g,b),hsl:[h,s,l],cmyk:rgb2cmyk(r,g,b),name:nm.n,nameDist:nm.d,pantone:pt.n,pantoneHex:pt.hex,pantoneDist:pt.d,tone};
}
