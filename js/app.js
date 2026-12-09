/* BlindMate — UI, detection and interaction */
/* =================== STATE =================== */
const S={cvs:document.createElement('canvas'),ctx:null,w:0,h:0,items:[],active:null,sel:0,showAvg:true,pal:[],last:null,src:null};
S.ctx=S.cvs.getContext('2d',{willReadFrequently:true});
const $=id=>document.getElementById(id);
function toast(m){const t=$('toast');t.textContent=m;t.classList.add('on');clearTimeout(t._t);t._t=setTimeout(()=>t.classList.remove('on'),1600);}
function store(k,v){try{localStorage.setItem(k,JSON.stringify(v));}catch(e){}}
function load(k,d){try{const v=localStorage.getItem(k);return v?JSON.parse(v):d;}catch(e){return d;}}
S.pal=load('blindmate_pal',[]);

/* =================== SAMPLING =================== */
function sample(xp,yp){
  const x=cl(Math.round(xp/100*S.w),0,S.w-1), y=cl(Math.round(yp/100*S.h),0,S.h-1);
  const rad=Math.max(2,Math.round(S.w/190));
  const x0=cl(x-rad,0,S.w-1),y0=cl(y-rad,0,S.h-1);
  const w=cl(rad*2+1,1,S.w-x0),h=cl(rad*2+1,1,S.h-y0);
  const d=S.ctx.getImageData(x0,y0,w,h).data;
  let r=0,g=0,b=0,n=0;
  for(let i=0;i<d.length;i+=4){r+=d[i];g+=d[i+1];b+=d[i+2];n++;}
  return [r/n,g/n,b/n];
}
function avgOf(pts){
  let r=0,g=0,b=0;
  for(const p of pts){const c=sample(p.x,p.y);r+=c[0];g+=c[1];b+=c[2];}
  const n=pts.length||1;return [r/n,g/n,b/n];
}

/* =================== AUTO DETECTION =================== */
function analyse(){
  const step=Math.max(1,Math.round(Math.sqrt(S.w*S.h/14000)));
  const d=S.ctx.getImageData(0,0,S.w,S.h).data, px=[];
  for(let y=0;y<S.h;y+=step)for(let x=0;x<S.w;x+=step){
    const i=(y*S.w+x)*4; if(d[i+3]<200)continue;
    px.push({rgb:[d[i],d[i+1],d[i+2]],lab:rgb2lab(d[i],d[i+1],d[i+2]),x:x/S.w*100,y:y/S.h*100});
  }
  if(!px.length)return [];
  const K=7, cen=[px[Math.floor(Math.random()*px.length)].lab];
  while(cen.length<K){ /* k-means++ */
    let bi=0,bd=-1;
    for(let t=0;t<260;t++){
      const j=Math.floor(Math.random()*px.length), p=px[j];
      let m=1e9; for(const c of cen)m=Math.min(m,dE(p.lab,c));
      if(m>bd){bd=m;bi=j;}
    }
    cen.push(px[bi].lab);
  }
  let asg=new Array(px.length).fill(0);
  for(let it=0;it<10;it++){
    for(let i=0;i<px.length;i++){let b=0,bd=1e9;for(let k=0;k<K;k++){const dd=dE(px[i].lab,cen[k]);if(dd<bd){bd=dd;b=k;}}asg[i]=b;}
    const sums=Array.from({length:K},()=>[0,0,0,0]);
    for(let i=0;i<px.length;i++){const s=sums[asg[i]];s[0]+=px[i].lab[0];s[1]+=px[i].lab[1];s[2]+=px[i].lab[2];s[3]++;}
    for(let k=0;k<K;k++) if(sums[k][3]) cen[k]=[sums[k][0]/sums[k][3],sums[k][1]/sums[k][3],sums[k][2]/sums[k][3]];
  }
  let groups=Array.from({length:K},(_,k)=>px.filter((_,i)=>asg[i]===k)).filter(g=>g.length>px.length*0.02);
  groups.sort((a,b)=>b.length-a.length);
  /* merge perceptually similar clusters */
  const out=[];
  for(const g of groups){
    const lab=meanLab(g);
    if(out.some(o=>dE(lab,meanLab(o))<11)) continue;
    out.push(g);
  }
  return out.slice(0,6).map((g,i)=>buildItem(g,i));
}
function meanLab(g){let a=0,b=0,c=0;for(const p of g){a+=p.lab[0];b+=p.lab[1];c+=p.lab[2];}return [a/g.length,b/g.length,c/g.length];}
function interior(p,ml){
  const o=1.9, dirs=[[o,0],[-o,0],[0,o],[0,-o],[o,o],[-o,-o]];
  let bad=0;
  for(const [dx,dy] of dirs){
    const x=p.x+dx, y=p.y+dy;
    if(x<1||x>99||y<1||y>99){bad++;continue;}
    if(dE(rgb2lab(...sample(x,y)),ml)>14) bad++;
    if(bad>1) return false;
  }
  return true;
}
function buildItem(g,idx){
  const ml=meanLab(g);
  /* densest spatial blob of this cluster */
  const G=20, grid=new Array(G*G).fill(0);
  for(const p of g){
    const gx=Math.min(G-1,Math.floor(p.x/100*G)), gy=Math.min(G-1,Math.floor(p.y/100*G));
    grid[gy*G+gx]++;
  }
  let bi=0; for(let i=1;i<grid.length;i++) if(grid[i]>grid[bi]) bi=i;
  const cx=((bi%G)+0.5)/G*100, cy=(Math.floor(bi/G)+0.5)/G*100;
  /* colour-true members, nearest the blob first */
  let base=g.filter(p=>dE(p.lab,ml)<11);
  if(base.length<8) base=g.slice();
  base.sort((a,b)=>Math.hypot(a.x-cx,a.y-cy)-Math.hypot(b.x-cx,b.y-cy));
  if(base.length>2500){ const st2=Math.ceil(base.length/2500); base=base.filter((_,i)=>i%st2===0); }
  const pts=[]; let guard=0;
  for(const p of base){ guard++; if(interior(p,ml)){pts.push({x:p.x,y:p.y});break;} if(guard>45)break; }
  if(!pts.length) pts.push({x:base[0].x,y:base[0].y});
  while(pts.length<5 && guard<170){
    const ranked=base.map(p=>({p,m:Math.min(...pts.map(q=>Math.hypot(p.x-q.x,p.y-q.y)))}))
                     .sort((a,b)=>b.m-a.m).slice(0,60);
    let placed=false;
    for(const c of ranked){
      guard++; if(c.m<2.5) break;
      if(interior(c.p,ml)){pts.push({x:c.p.x,y:c.p.y});placed=true;break;}
    }
    if(!placed) break;
  }
  while(pts.length<3){ const b=pts[0]; pts.push({x:cl(b.x+2.5,0,100),y:cl(b.y+2.5,0,100)}); }
  const rgb=avgOf(pts), info=describe(...rgb);
  return {id:'i'+Date.now()+'_'+idx,label:'',pts,info,share:g.length};
}

/* =================== IMAGE LOADING =================== */
function openFile(file){
  if(!file)return;
  const fr=new FileReader();
  fr.onload=()=>{ S.src=fr.result; go('v-scan'); $('load1').style.display='flex';
    const im=new Image();
    im.onload=()=>{
      const max=1400, sc=Math.min(1,max/Math.max(im.width,im.height));
      S.w=Math.round(im.width*sc); S.h=Math.round(im.height*sc);
      S.cvs.width=S.w; S.cvs.height=S.h; S.ctx.drawImage(im,0,0,S.w,S.h);
      $('img1').src=S.src; $('img2').src=S.src;
      setTimeout(()=>{ S.items=analyse(); S.active=null; S.sel1=0;
        $('load1').style.display='none'; renderScan(); showHints(); toast(S.items.length+' colours found'); },60);
    };
    im.onerror=()=>{$('load1').style.display='none';toast("Couldn't read that image");};
    im.src=fr.result;
  };
  fr.readAsDataURL(file);
}
$('b-upload').onclick=()=>$('f-up').click();
$('b-camera').onclick=()=>$('f-cam').click();
$('f-up').onchange=e=>openFile(e.target.files[0]);
$('f-cam').onchange=e=>openFile(e.target.files[0]);
$('b-redo').onclick=()=>{ if(!S.w)return; $('load1').style.display='flex';
  setTimeout(()=>{S.items=analyse();$('load1').style.display='none';renderScan();toast('Re-analysed');},60); };

/* =================== SCAN VIEW =================== */
const NS='http://www.w3.org/2000/svg';
const inkOf=h=>{const[r,g,b]=[1,3,5].map(i=>parseInt(h.slice(i,i+2),16));return (r*.299+g*.587+b*.114)>150?'#1B2328':'#FFFFFF';};
S.sel1=0; S.mode='mono';

/* initial bubble spots: pushed out from each item's dots, then spread apart */
function layoutBubbles(){
  const W=$('stage1').clientWidth||360, H=W*(S.h||1)/(S.w||1), min=74;
  S.items.forEach(it=>{
    if(it.bub)return;
    const cx=it.pts.reduce((a,p)=>a+p.x,0)/it.pts.length, cy=it.pts.reduce((a,p)=>a+p.y,0)/it.pts.length;
    let dx=cx-50,dy=cy-50;const L=Math.hypot(dx,dy)||1;
    it.bub={x:cl(cx+dx/L*20,9,91),y:cl(cy+dy/L*20,9,91)};
  });
  for(let k=0;k<60;k++){
    for(let i=0;i<S.items.length;i++)for(let j=i+1;j<S.items.length;j++){
      const a=S.items[i].bub,b=S.items[j].bub;
      let dx=(b.x-a.x)/100*W,dy=(b.y-a.y)/100*H;const d=Math.hypot(dx,dy)||.01;
      if(d<min){const m=(min-d)/2/d;
        a.x=cl(a.x-dx*m/W*100,8,92);a.y=cl(a.y-dy*m/H*100,8,92);b.x=cl(b.x+dx*m/W*100,8,92);b.y=cl(b.y+dy*m/H*100,8,92);}
    }
  }
}
function setLine(ln,p,bub){ln.setAttribute('x1',p.x);ln.setAttribute('y1',p.y);ln.setAttribute('x2',bub.x);ln.setAttribute('y2',bub.y);}
function paintBubble(it){
  const e=it._e; if(!e)return;
  e.bub.style.background=it.info.hex;e.bub.style.color=inkOf(it.info.hex);
  e.bub.innerHTML=`<b>${it.info.hex}</b><span>${it.label||it.info.name}</span>`;
}
function renderOverlay(){
  const st=$('stage1'),svg=$('lines');
  st.querySelectorAll('.ov').forEach(e=>e.remove()); svg.innerHTML='';
  layoutBubbles();
  S.items.forEach((it,i)=>{
    const e=it._e={bub:document.createElement('div'),dots:[],lines:[]};
    it.pts.forEach((p,j)=>{
      const ln=document.createElementNS(NS,'line');setLine(ln,p,it.bub);svg.appendChild(ln);e.lines.push(ln);
    });
    it.pts.forEach((p,j)=>{
      const d=document.createElement('div');d.className='ov ov-dot';
      d.style.left=p.x+'%';d.style.top=p.y+'%';d.style.background=hx(...sample(p.x,p.y));
      d.addEventListener('pointerdown',ev=>dragDot(ev,i,j,d));
      st.appendChild(d);e.dots.push(d);
    });
    const b=e.bub;b.className='ov bub';b.style.left=it.bub.x+'%';b.style.top=it.bub.y+'%';
    b.addEventListener('pointerdown',ev=>dragBubble(ev,i));
    st.appendChild(b);paintBubble(it);
  });
  markSel();
}
function markSel(){
  S.items.forEach((it,i)=>{if(!it._e)return;it._e.bub.classList.toggle('sel',i===S.sel1);
    it._e.lines.forEach(l=>l.classList.toggle('dim',i!==S.sel1));});
  [...$('detected').children].forEach((r,i)=>r.style.background=i===S.sel1?'var(--teal-l)':'');
}
function dragDot(ev,i,j,el){
  ev.preventDefault();ev.stopPropagation();
  const it=S.items[i],st=$('stage1');
  try{el.setPointerCapture(ev.pointerId);}catch(e){}
  el.classList.add('drag');let raf=0,moved=false;
  const move=e=>{
    moved=true;
    const r=st.getBoundingClientRect();
    const x=cl((e.clientX-r.left)/r.width*100,0,100),y=cl((e.clientY-r.top)/r.height*100,0,100);
    it.pts[j]={x,y};el.style.left=x+'%';el.style.top=y+'%';el.style.background=hx(...sample(x,y));
    setLine(it._e.lines[j],it.pts[j],it.bub);
    if(!raf)raf=requestAnimationFrame(()=>{raf=0;it.info=describe(...avgOf(it.pts));paintBubble(it);paintRow(i);});
  };
  const up=()=>{
    el.classList.remove('drag');
    el.removeEventListener('pointermove',move);el.removeEventListener('pointerup',up);el.removeEventListener('pointercancel',up);
    it.info=describe(...avgOf(it.pts));paintBubble(it);paintRow(i);
    S.sel1=i;markSel();renderScheme();
  };
  el.addEventListener('pointermove',move);el.addEventListener('pointerup',up);el.addEventListener('pointercancel',up);
}
function dragBubble(ev,i){
  ev.preventDefault();ev.stopPropagation();
  const it=S.items[i],el=it._e.bub,st=$('stage1');
  try{el.setPointerCapture(ev.pointerId);}catch(e){}
  const sx=ev.clientX,sy=ev.clientY;let moved=false;
  const move=e=>{
    if(!moved&&Math.hypot(e.clientX-sx,e.clientY-sy)<5)return;
    moved=true;el.classList.add('drag');
    const r=st.getBoundingClientRect();
    it.bub={x:cl((e.clientX-r.left)/r.width*100,4,96),y:cl((e.clientY-r.top)/r.height*100,4,96)};
    el.style.left=it.bub.x+'%';el.style.top=it.bub.y+'%';
    it._e.lines.forEach((l,j)=>setLine(l,it.pts[j],it.bub));
  };
  const up=()=>{
    el.classList.remove('drag');
    el.removeEventListener('pointermove',move);el.removeEventListener('pointerup',up);el.removeEventListener('pointercancel',up);
    S.sel1=i;markSel();renderScheme();
  };
  el.addEventListener('pointermove',move);el.addEventListener('pointerup',up);el.addEventListener('pointercancel',up);
}
function paintRow(i){
  const r=$('detected').children[i],it=S.items[i];if(!r)return;
  r.querySelector('.sw').style.background=it.info.hex;
  r.querySelector('.rowtxt').innerHTML=`<b>${it.label||it.info.name}</b><span>${it.info.hex} &middot; PANTONE ${it.info.pantone}</span>`;
}
function renderScan(){
  if(S.sel1>=S.items.length)S.sel1=0;
  const box=$('detected'); box.innerHTML='';
  if(!S.items.length){box.innerHTML='<div class="empty">No clear colours found. Try a closer, better-lit photo.</div>';$('lines').innerHTML='';$('stage1').querySelectorAll('.ov').forEach(e=>e.remove());renderScheme();return;}
  S.items.forEach((it,i)=>{
    const r=document.createElement('div'); r.className='row';
    r.innerHTML=`<div class="sw" style="background:${it.info.hex}"></div>
      <div class="rowtxt"><b>${it.label||it.info.name}</b><span>${it.info.hex} &middot; PANTONE ${it.info.pantone}</span></div>
      <div class="chev">&#8250;</div>`;
    r.onclick=()=>{S.sel1=i;markSel();renderScheme();};
    r.querySelector('.chev').onclick=ev=>{ev.stopPropagation();openItem(i);};
    box.appendChild(r);
  });
  renderOverlay();renderScheme();
}

/* =================== COLOUR SCHEMES =================== */
const MODES=[['mono','Monochrome'],['comp','Complementary'],['ana','Analogous'],['tri','Triadic'],['split','Split'],['sq','Square']];
function schemeOf(c,mode){
  const [h,s,l]=c.hsl;
  const H=(dh,ds,dl)=>hx(...hsl2rgb((h+dh+360)%360,cl(s+(ds||0),0,100),cl(l+(dl||0),6,95)));
  const neutral=H(0,-s+8,l>55?-30:30);
  return {
    mono:[H(0,0,22),H(0,0,11),c.hex,H(0,0,-11),H(0,0,-22)],
    comp:[c.hex,H(0,0,18),H(180),H(180,0,-18),neutral],
    ana:[H(-30),H(-15),c.hex,H(15),H(30)],
    tri:[c.hex,H(120),H(240),H(0,0,18),neutral],
    split:[c.hex,H(150),H(210),H(0,0,18),neutral],
    sq:[c.hex,H(90),H(180),H(270),neutral]
  }[mode];
}
function palEntry(hex,label){
  const [r,g,b]=[1,3,5].map(i=>parseInt(hex.slice(i,i+2),16)),c=describe(r,g,b);
  return {label:label||c.name,name:c.name,hex:c.hex,rgb:[r,g,b],hsl:c.hsl,cmyk:c.cmyk,pantone:c.pantone,pts:0,when:Date.now()};
}
function renderScheme(){
  const it=S.items[S.sel1],mb=$('modes'),box=$('scheme');
  if(!it){mb.innerHTML='';box.innerHTML='<div class="empty">Load a photo to build a scheme.</div>';return;}
  $('sch-title').textContent='Scheme from '+(it.label||it.info.name);
  mb.innerHTML='';
  MODES.forEach(([k,n])=>{const b=document.createElement('button');b.textContent=n;b.className=k===S.mode?'on':'';
    b.onclick=()=>{S.mode=k;renderScheme();};mb.appendChild(b);});
  S.scheme=schemeOf(it.info,S.mode);
  box.innerHTML='';
  S.scheme.forEach((h,i)=>{
    const e=palEntry(h),r=document.createElement('div');r.className='srow';
    r.style.background=h;r.style.color=inkOf(h);
    r.innerHTML=`<div class="tx"><b>${h}</b><span>${e.name} &middot; PANTONE ${e.pantone}${i===0&&S.mode!=='mono'?' &middot; base':''}</span></div>
      <button title="Copy">&#10697;</button><button title="Add to palette">+</button>`;
    const [cp,ad]=r.querySelectorAll('button');
    cp.onclick=()=>copy(h);
    ad.onclick=()=>{addPal([e]);};
    box.appendChild(r);
  });
}
function addPal(list){
  let n=0;
  list.forEach(e=>{if(S.pal.some(p=>p.hex===e.hex))return;S.pal.unshift(e);n++;});
  store('blindmate_pal',S.pal);renderPal();toast(n?('Added '+n+' to palette'):'Already in palette');
}
$('b-schsave').onclick=()=>{if(S.scheme)addPal(S.scheme.map(h=>palEntry(h)).reverse());};
$('b-schdesign').onclick=()=>{if(S.scheme)openDesign(S.scheme.map(h=>palEntry(h)));};
$('b-finetune').onclick=()=>{if(S.items[S.sel1])openItem(S.sel1);};
$('b-newitem').onclick=()=>{
  if(!S.w){toast('Load a photo first');return;}
  const pts=[{x:40,y:45},{x:55,y:45},{x:47,y:57},{x:60,y:57}];
  const rgb=avgOf(pts);
  S.items.push({id:'i'+Date.now(),label:'New item',pts,info:describe(...rgb)});
  renderScan(); openItem(S.items.length-1); toast('Drag the points onto your item');
};

/* =================== ITEM VIEW =================== */
function openItem(i){
  S.active=i; S.sel=0; const it=S.items[i];
  $('itemtitle').textContent=it.label||it.info.name;
  $('itemlabel').value=it.label||'';
  go('v-item'); drawPts(); updateInfo();
}
function drawPts(){
  const st=$('stage2'), it=S.items[S.active];
  [...st.querySelectorAll('.pt')].forEach(e=>e.remove());
  it.pts.forEach((p,i)=>{
    const d=document.createElement('div');
    d.className='pt'+(i===S.sel?' sel':'');
    d.style.left=p.x+'%'; d.style.top=p.y+'%';
    const c=sample(p.x,p.y); d.style.background=hx(...c);
    d.addEventListener('pointerdown',ev=>startDrag(ev,i,d));
    st.appendChild(d);
  });
  drawHull();
}
function drawHull(){
  const it=S.items[S.active], poly=$('hullpoly'), st=$('stage2');
  const r=st.getBoundingClientRect();
  $('hull').setAttribute('viewBox',`0 0 100 100`);
  $('hull').setAttribute('preserveAspectRatio','none');
  if(it.pts.length<3){poly.setAttribute('points','');return;}
  const pts=hullOf(it.pts.map(p=>[p.x,p.y]));
  poly.setAttribute('points',pts.map(p=>p[0]+','+p[1]).join(' '));
  poly.setAttribute('vector-effect','non-scaling-stroke');
}
function hullOf(P){
  P=[...P].sort((a,b)=>a[0]-b[0]||a[1]-b[1]);
  const cr=(o,a,b)=>(a[0]-o[0])*(b[1]-o[1])-(a[1]-o[1])*(b[0]-o[0]);
  const lo=[],up=[];
  for(const p of P){while(lo.length>=2&&cr(lo[lo.length-2],lo[lo.length-1],p)<=0)lo.pop();lo.push(p);}
  for(let i=P.length-1;i>=0;i--){const p=P[i];while(up.length>=2&&cr(up[up.length-2],up[up.length-1],p)<=0)up.pop();up.push(p);}
  lo.pop();up.pop();return lo.concat(up);
}
function startDrag(ev,i,el){
  ev.preventDefault(); ev.stopPropagation();
  S.sel=i;
  [...$('stage2').querySelectorAll('.pt')].forEach((n,j)=>n.classList.toggle('sel',j===i));
  el.classList.add('drag');
  try{ el.setPointerCapture(ev.pointerId); }catch(e){}
  const st=$('stage2');
  const move=e=>{
    const r=st.getBoundingClientRect();
    const x=cl((e.clientX-r.left)/r.width*100,0,100), y=cl((e.clientY-r.top)/r.height*100,0,100);
    S.items[S.active].pts[i]={x,y};
    el.style.left=x+'%'; el.style.top=y+'%';
    el.style.background=hx(...sample(x,y));
    drawHull(); updateInfo();
  };
  const up=()=>{
    el.classList.remove('drag');
    el.removeEventListener('pointermove',move);
    el.removeEventListener('pointerup',up);
    el.removeEventListener('pointercancel',up);
    drawPts(); updateInfo();
  };
  el.addEventListener('pointermove',move);
  el.addEventListener('pointerup',up);
  el.addEventListener('pointercancel',up);
}
$('stage2').addEventListener('pointerdown',ev=>{
  if(ev.target.classList.contains('pt'))return;
  const it=S.items[S.active]; if(!it||it.pts.length>=8){toast('Max 8 points');return;}
  const r=$('stage2').getBoundingClientRect();
  it.pts.push({x:cl((ev.clientX-r.left)/r.width*100,0,100),y:cl((ev.clientY-r.top)/r.height*100,0,100)});
  S.sel=it.pts.length-1; drawPts(); updateInfo();
});
$('b-rmpt').onclick=()=>{
  const it=S.items[S.active];
  if(it.pts.length<=3){toast('Keep at least 3 points');return;}
  it.pts.splice(S.sel,1); S.sel=0; drawPts(); updateInfo();
};
$('t-avg').onclick=function(){S.showAvg=!S.showAvg;this.classList.toggle('on',S.showAvg);updateInfo();};
$('itemlabel').oninput=e=>{S.items[S.active].label=e.target.value;$('itemtitle').textContent=e.target.value||S.items[S.active].info.name;};
$('b-del').onclick=()=>{S.items.splice(S.active,1);renderScan();go('v-scan');toast('Item removed');};
$('b-back1').onclick=()=>go('v-home');
$('b-back2').onclick=()=>{renderScan();go('v-scan');};

function updateInfo(){
  const it=S.items[S.active]; if(!it)return;
  const rgb = S.showAvg ? avgOf(it.pts) : sample(it.pts[S.sel].x,it.pts[S.sel].y);
  const c=describe(...rgb); it.info=describe(...avgOf(it.pts)); S.last=c;
  $('d-dot').style.background=c.hex;
  $('d-name').textContent=c.name;
  $('d-sub').textContent = c.tone + ' · ' + (S.showAvg ? ('average of ' + it.pts.length + ' points') : ('point ' + (S.sel+1) + ' only'));
  $('d-codes').innerHTML=[
    ['HEX',c.hex],['RGB',c.r.toFixed(0)+', '+c.g.toFixed(0)+', '+c.b.toFixed(0)],
    ['HSL',c.hsl[0]+'°, '+c.hsl[1]+'%, '+c.hsl[2]+'%'],
    ['CMYK',c.cmyk.join(', ')],
    ['PANTONE',c.pantone+(c.pantoneDist>8?' (loose)':'')]
  ].map(([k,v])=>`<div class="code" data-c="${v}"><span class="k">${k}</span><span class="v">${v}</span><span class="cp">Copy</span></div>`).join('');
  [...$('d-codes').children].forEach(el=>el.onclick=()=>{copy(el.dataset.c);});
  const ch=$('chips'); ch.innerHTML='';
  it.pts.forEach((p,i)=>{
    const d=document.createElement('div'); d.className='chip'+(i===S.sel&&!S.showAvg?' sel':'');
    d.innerHTML=`<i style="background:${hx(...sample(p.x,p.y))}"></i><em>${i+1}</em>`;
    d.onclick=()=>{S.sel=i;S.showAvg=false;$('t-avg').classList.remove('on');drawPts();updateInfo();};
    ch.appendChild(d);
  });
  $('itemtitle').textContent=it.label||it.info.name;
}
function copy(t){ navigator.clipboard?.writeText(t).then(()=>toast('Copied '+t),()=>toast(t)); }

/* =================== PALETTE =================== */
$('b-save').onclick=()=>{
  const it=S.items[S.active], c=it.info;
  S.pal.unshift({label:it.label||c.name,name:c.name,hex:c.hex,rgb:[Math.round(c.r),Math.round(c.g),Math.round(c.b)],
    hsl:c.hsl,cmyk:c.cmyk,pantone:c.pantone,pts:it.pts.length,when:Date.now()});
  store('blindmate_pal',S.pal); renderPal(); toast('Saved to palette');
};
function renderPal(){
  const b=$('pallist'); b.innerHTML='';
  if(!S.pal.length){b.innerHTML='<div class="empty">Nothing saved yet. Open an item and tap <b>Save to palette</b>.</div>';return;}
  S.pal.forEach((p,i)=>{
    const r=document.createElement('div'); r.className='row';
    r.innerHTML=`<div class="sw" style="background:${p.hex}"></div>
      <div class="rowtxt"><b>${p.label}</b><span>${p.hex} &middot; PANTONE ${p.pantone} &middot; ${p.pts} pts</span></div>
      <div class="chev">&#10697;</div>`;
    r.onclick=()=>copy(`${p.label} — ${p.name} — ${p.hex} — RGB ${p.rgb.join(', ')} — CMYK ${p.cmyk.join(', ')} — PANTONE ${p.pantone}`);
    r.oncontextmenu=e=>{e.preventDefault();S.pal.splice(i,1);store('blindmate_pal',S.pal);renderPal();toast('Removed');};
    b.appendChild(r);
  });
}
$('b-clear').onclick=()=>{if(!S.pal.length)return;S.pal=[];store('blindmate_pal',S.pal);renderPal();toast('Palette cleared');};
$('b-copyall').onclick=()=>{
  if(!S.pal.length){toast('Palette is empty');return;}
  copy(S.pal.map(p=>`${p.label} | ${p.name} | ${p.hex} | RGB ${p.rgb.join(' ')} | CMYK ${p.cmyk.join(' ')} | PANTONE ${p.pantone}`).join('\n'));
};
$('b-export').onclick=()=>{
  if(!S.pal.length){toast('Palette is empty');return;}
  const rows=[['Label','Colour name','HEX','R','G','B','H','S','L','C','M','Y','K','Pantone (approx)'],
    ...S.pal.map(p=>[p.label,p.name,p.hex,...p.rgb,...p.hsl,...p.cmyk,p.pantone])];
  const csv=rows.map(r=>r.map(v=>`"${String(v).replace(/"/g,'""')}"`).join(',')).join('\n');
  saveCsv(csv);
};

/* =================== TOOLS =================== */
function renderTools(mode){
  const box=$('toolbox');
  const c=S.last||describe(79,107,138);
  const [h,s,l]=c.hsl;
  const mk=(t,arr)=>`<div style="margin-bottom:14px"><div style="font-size:12px;font-weight:700;letter-spacing:.3px;margin-bottom:7px">${t}</div>
    <div style="display:flex;gap:7px">${arr.map(x=>`<div style="flex:1"><div style="height:46px;border-radius:11px;background:${x[1]};border:1px solid rgba(0,0,0,.08)"></div>
    <div style="font-size:9.5px;text-align:center;margin-top:4px;color:var(--muted);font-weight:600">${x[0]}</div></div>`).join('')}</div></div>`;
  const H=(dh,ds,dl)=>hx(...hsl2rgb(h+dh,cl(s+(ds||0),0,100),cl(l+(dl||0),0,100)));
  if(mode==='har'){
    box.innerHTML=
      `<div style="display:flex;align-items:center;gap:12px;margin-bottom:14px"><div style="width:48px;height:48px;border-radius:14px;background:${c.hex};border:1px solid rgba(0,0,0,.08)"></div>
       <div><b style="font-size:15px">${c.name}</b><div style="font-size:11.5px;color:var(--muted);font-family:ui-monospace,monospace">${c.hex} · PANTONE ${c.pantone}</div></div></div>`+
      mk('Complementary',[['base',c.hex],['opposite',H(180)]])+
      mk('Analogous',[['−30°',H(-30)],['base',c.hex],['+30°',H(30)]])+
      mk('Triadic',[['base',c.hex],['+120°',H(120)],['+240°',H(240)]])+
      mk('Split-complementary',[['base',c.hex],['+150°',H(150)],['+210°',H(210)]])+
      mk('Monochromatic',[['−24',H(0,0,-24)],['−12',H(0,0,-12)],['base',c.hex],['+12',H(0,0,12)],['+24',H(0,0,24)]])+
      mk('Neutrals that sit with it',[['light',H(0,-s+8,18)],['mid',H(0,-s+5,-4)],['deep',H(0,-s+10,-26)]]);
  }else{
    box.innerHTML=
      mk('Tints & shades',[['−30',H(0,0,-30)],['−15',H(0,0,-15)],['base',c.hex],['+15',H(0,0,15)],['+30',H(0,0,30)]])+
      mk('Temperature',[['cooler',H(-22)],['base',c.hex],['warmer',H(22)]])+
      mk('Saturation',[['−40',H(0,-40)],['−20',H(0,-20)],['base',c.hex],['+20',H(0,20)]])+
      mk('Value contrast (for piping)',[['light',H(0,-12,34)],['base',c.hex],['dark',H(0,6,-32)]])+
      `<p class="note" style="margin-top:2px">Text on this colour reads best as <b>${c.hsl[2]>55?'dark':'light'}</b>.</p>`;
  }
}
[...document.querySelectorAll('#v-learn .tabs button')].forEach(b=>b.onclick=()=>{
  document.querySelectorAll('#v-learn .tabs button').forEach(x=>x.classList.remove('on'));
  b.classList.add('on'); renderTools(b.dataset.t);
});

/* =================== NAV =================== */
function go(v){
  document.querySelectorAll('.view').forEach(x=>x.classList.toggle('on',x.id===v));
  document.querySelectorAll('.nav button').forEach(b=>b.classList.toggle('on',b.dataset.v===v));
  if(v==='v-pal')renderPal();
  if(v==='v-learn')renderTools(document.querySelector('#v-learn .tabs button.on').dataset.t);
  if(v==='v-item')setTimeout(drawHull,60);
  document.querySelector('#'+v+' .scroll').scrollTop=0;
}
document.querySelectorAll('.nav button').forEach(b=>b.onclick=()=>{
  if(b.dataset.v==='v-scan'&&!S.w){toast('Load a photo first');return;}
  go(b.dataset.v);
});
$('b-about').onclick=()=>toast('BlindMate · multi-point colour ID');
window.addEventListener('resize',()=>{if(S.active!=null)drawHull();});
async function saveCsv(csv){
  const name='blindmate-palette.csv';
  if(window.BlindMateApp){BlindMateApp.saveFile(btoa(unescape(encodeURIComponent(csv))),name,'text/csv');return;}
  try{
    const dl = window.claude && claude.use ? await claude.use('downloads') : null;
    if(dl){ await dl.save({filename:name,data:csv}); toast('CSV saved'); return; }
  }catch(e){ toast('Download declined'); return; }
  try{
    const a=document.createElement('a');
    a.href=URL.createObjectURL(new Blob([csv],{type:'text/csv'}));
    a.download=name; document.body.appendChild(a); a.click(); a.remove();
    toast('CSV downloaded');
  }catch(e){ copy(csv); }
}
/* ---- save all detected colours ---- */
$('b-saveall').onclick=()=>{
  if(!S.items.length){toast('Nothing detected yet');return;}
  let n=0;
  S.items.slice().reverse().forEach(it=>{
    const c=it.info,label=it.label||c.name;
    if(S.pal.some(p=>p.hex===c.hex&&p.label===label))return;
    S.pal.unshift({label,name:c.name,hex:c.hex,rgb:[Math.round(c.r),Math.round(c.g),Math.round(c.b)],
      hsl:c.hsl,cmyk:c.cmyk,pantone:c.pantone,pts:it.pts.length,when:Date.now()});n++;
  });
  store('blindmate_pal',S.pal);renderPal();
  toast(n?('Saved '+n+' colours to palette'):'Already in your palette');
};

/* ---- output: save / share / print an image ---- */
const b64of=blob=>new Promise(r=>{const f=new FileReader();f.onload=()=>r(f.result.split(',')[1]);f.readAsDataURL(blob);});
async function outImage(cv,name,mode){
  const blob=await Art.toBlob(cv);
  if(window.BlindMateApp){
    const b=await b64of(blob);
    if(mode==='print')BlindMateApp.printImage(b,name);
    else if(mode==='share')BlindMateApp.shareFile(b,name,'image/png');
    else BlindMateApp.saveFile(b,name,'image/png');
    return;
  }
  const url=URL.createObjectURL(blob);
  if(mode==='print'){const w=window.open('');if(w){w.document.write('<img src="'+url+'" style="width:100%" onload="print()">');}return;}
  if(mode==='share'&&navigator.canShare){const f=new File([blob],name,{type:'image/png'});if(navigator.canShare({files:[f]})){navigator.share({files:[f]}).catch(()=>{});return;}}
  const a=document.createElement('a');a.href=url;a.download=name;document.body.appendChild(a);a.click();a.remove();toast('Image saved');
}
function palCols(){const seen=new Set();return S.pal.filter(p=>!seen.has(p.hex)&&seen.add(p.hex));}
function needPal(){if(!S.pal.length){toast('Save some colours first');return true;}return false;}
$('b-palimg').onclick=()=>{if(needPal())return;outImage(Art.sheet(S.pal,'My colour palette'),'blindmate-palette.png','save');};
$('b-palprint').onclick=()=>{if(needPal())return;outImage(Art.sheet(S.pal,'My colour palette'),'blindmate-palette.png','print');};

/* ---- design ideas ---- */
const A={kind:'room',shift:0,cv:null,cols:null,back:'v-pal'};
function drawArt(){
  const cols=(A.cols||palCols()).slice(0,8);
  A.cv=Art[A.kind](cols,A.shift);
  const v=$('artcv');v.width=A.cv.width;v.height=A.cv.height;v.getContext('2d').drawImage(A.cv,0,0);
}
function openDesign(cols,back){A.cols=cols;A.back=back||(cols?'v-scan':'v-pal');A.shift=0;go('v-art');drawArt();}
$('b-design').onclick=()=>{if(needPal())return;openDesign(null,'v-pal');};
$('b-backart').onclick=()=>go(A.back);
document.querySelectorAll('#v-art .tabs button').forEach(b=>b.onclick=()=>{
  document.querySelectorAll('#v-art .tabs button').forEach(x=>x.classList.toggle('on',x===b));
  A.kind=b.dataset.a;drawArt();
});
$('b-shuffle').onclick=()=>{A.shift++;drawArt();};
$('b-artsave').onclick=()=>outImage(A.cv,'blindmate-'+A.kind+'.png','save');
$('b-artshare').onclick=()=>outImage(A.cv,'blindmate-'+A.kind+'.png','share');
$('b-artprint').onclick=()=>outImage(A.cv,'blindmate-'+A.kind+'.png','print');
renderPal();
function fadeHints(){setTimeout(()=>{$('hint1').classList.add('off');$('hint2').classList.add('off');},5000);}
function showHints(){$('hint1').classList.remove('off');$('hint2').classList.remove('off');fadeHints();}

/* =================== PWA: offline + install =================== */
if ('serviceWorker' in navigator && location.protocol !== 'file:') {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('./sw.js').catch(() => {});
  });
}
let deferredPrompt = null;
window.addEventListener('beforeinstallprompt', e => {
  e.preventDefault();
  deferredPrompt = e;
  const b = $('b-install');
  if (b) b.style.display = 'flex';
});
const installBtn = $('b-install');
if (installBtn) installBtn.onclick = async () => {
  if (!deferredPrompt) { toast('Use your browser menu → Add to home screen'); return; }
  deferredPrompt.prompt();
  const { outcome } = await deferredPrompt.userChoice;
  deferredPrompt = null;
  installBtn.style.display = 'none';
  toast(outcome === 'accepted' ? 'Installing BlindMate' : 'Install cancelled');
};
window.addEventListener('appinstalled', () => {
  const b = $('b-install'); if (b) b.style.display = 'none';
  toast('BlindMate installed');
});
