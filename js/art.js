/* BlindMate — palette sheet + colour-scheme mockups, drawn on-device (no network, no AI service) */
const Art=(()=>{
  const FONT='-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif';
  const h2r=h=>[1,3,5].map(i=>parseInt(h.slice(i,i+2),16));
  const lum=h=>{const[r,g,b]=h2r(h).map(v=>{v/=255;return v<=.03928?v/12.92:Math.pow((v+.055)/1.055,2.4);});return .2126*r+.7152*g+.0722*b;};
  const sat=h=>{const[r,g,b]=h2r(h).map(v=>v/255),mx=Math.max(r,g,b),mn=Math.min(r,g,b);return mx===0?0:(mx-mn)/mx;};
  const ink=h=>lum(h)>.45?'#1B2328':'#FFFFFF';
  const mix=(a,b,t)=>{const A=h2r(a),B=h2r(b);return '#'+A.map((v,i)=>Math.round(v+(B[i]-v)*t).toString(16).padStart(2,'0')).join('');};
  const rr=(c,x,y,w,h,r,f)=>{c.beginPath();c.roundRect(x,y,w,h,r);c.fillStyle=f;c.fill();};
  const mk=(w,h)=>{const c=document.createElement('canvas');c.width=w;c.height=h;return c;};

  /* ---- palette sheet: colours = [{label,name,hex,rgb,pantone}] ---- */
  function sheet(cols,title){
    const W=1240,pad=70,cols_n=cols.length>4?3:2,gap=30,cw=(W-pad*2-gap*(cols_n-1))/cols_n,ch=330;
    const rows=Math.ceil(cols.length/cols_n),H=Math.max(1754,230+rows*(ch+gap)+150);
    const cv=mk(W,H),c=cv.getContext('2d');
    c.fillStyle='#FFFFFF';c.fillRect(0,0,W,H);
    c.fillStyle='#1B2328';c.font=`700 54px ${FONT}`;c.fillText(title||'Colour palette',pad,110);
    c.fillStyle='#6C7680';c.font=`26px ${FONT}`;
    c.fillText(new Date().toLocaleDateString('en-AU',{day:'numeric',month:'long',year:'numeric'})+'  ·  '+cols.length+' colours',pad,155);
    cols.forEach((p,i)=>{
      const x=pad+(i%cols_n)*(cw+gap),y=200+Math.floor(i/cols_n)*(ch+gap);
      c.save();c.shadowColor='rgba(0,0,0,.12)';c.shadowBlur=14;rr(c,x,y,cw,ch,22,'#fff');c.restore();
      c.strokeStyle='#E8E1D8';c.lineWidth=2;c.beginPath();c.roundRect(x,y,cw,ch,22);c.stroke();
      c.save();c.beginPath();c.roundRect(x,y,cw,190,[22,22,0,0]);c.clip();c.fillStyle=p.hex;c.fillRect(x,y,cw,190);c.restore();
      c.fillStyle='#1B2328';c.font=`700 30px ${FONT}`;c.fillText((p.label||p.name).slice(0,22),x+22,y+232);
      c.fillStyle='#6C7680';c.font=`24px monospace`;
      c.fillText(p.hex+'   RGB '+p.rgb.join(' '),x+22,y+270);
      c.fillText('PANTONE '+p.pantone+' (approx.)',x+22,y+304);
    });
    c.fillStyle='#9AA2AA';c.font=`20px ${FONT}`;
    c.fillText('Made with BlindMate. Pantone values are approximate: check a physical swatch book before ordering.',pad,H-50);
    return cv;
  }

  /* ---- assign roles from a palette ---- */
  function roles(cols,shift){
    let hx=[...new Set(cols.map(p=>p.hex))];
    if(hx.length<2)hx.push('#FFFFFF','#1B2328');
    const n=shift||0,byL=[...hx].sort((a,b)=>lum(b)-lum(a));
    const bg=byL[n%byL.length];                                   // wall / screen background changes every shuffle
    const dark=lum(bg)>.4?byL[byL.length-1]:byL[0];               // contrast colour for text and trim
    let rest=hx.filter(h=>h!==bg&&h!==dark).sort((a,b)=>sat(b)-sat(a));
    if(!rest.length)rest=[mix(bg,dark,.5)];
    for(let i=0;i<n%rest.length;i++)rest.push(rest.shift());
    const g=i=>rest[i%rest.length];
    let floor=mix(g(4),dark,.25);
    if(Math.abs(lum(floor)-lum(bg))<.08)floor=mix(dark,bg,.4);
    return {bg,dark,a:g(0),b:g(1),c:g(2),d:g(3),floor,soft:mix(bg,g(0),.18),mid:mix(bg,dark,.35)};
  }

  /* ---- UI mockup: a phone screen ---- */
  function ui(cols,shift){
    const R=roles(cols,shift),W=1000,H=1500,cv=mk(W,H),c=cv.getContext('2d');
    c.fillStyle=mix(R.bg,R.dark,.12);c.fillRect(0,0,W,H);
    const px=230,py=70,pw=540,ph=1130+130;
    rr(c,px-16,py-16,pw+32,ph+32,70,'#14181C');rr(c,px,py,pw,ph,56,R.bg);
    c.save();c.beginPath();c.roundRect(px,py,pw,ph,56);c.clip();
    c.fillStyle=R.a;c.fillRect(px,py,pw,170);
    c.fillStyle=ink(R.a);c.font=`700 34px ${FONT}`;c.fillText('Good morning',px+34,py+100);
    c.globalAlpha=.7;c.font=`22px ${FONT}`;c.fillText('Your colour scheme',px+34,py+136);c.globalAlpha=1;
    rr(c,px+34,py+200,pw-68,260,28,R.b);
    c.fillStyle=ink(R.b);c.font=`700 36px ${FONT}`;c.fillText('Featured',px+64,py+270);
    c.font=`22px ${FONT}`;c.globalAlpha=.8;c.fillText('Tap to see what is new today',px+64,py+308);c.globalAlpha=1;
    rr(c,px+64,py+345,200,66,33,R.dark);c.fillStyle=ink(R.dark);c.font=`700 24px ${FONT}`;c.fillText('Get started',px+96,py+388);
    ['Home','Search','Saved'].forEach((t,i)=>{
      const y=py+500+i*110;rr(c,px+34,y,pw-68,92,22,R.soft);
      rr(c,px+54,y+16,60,60,18,[R.c,R.d,R.a][i]);
      c.fillStyle=R.dark;c.font=`700 26px ${FONT}`;c.fillText(t+' item',px+134,y+42);
      c.fillStyle=R.mid;c.font=`21px ${FONT}`;c.fillText('Short description here',px+134,y+72);
    });
    ['Tag','Offer','New'].forEach((t,i)=>{const x=px+34+i*150;rr(c,x,py+850,130,50,25,[R.c,R.d,R.b][i]);
      c.fillStyle=ink([R.c,R.d,R.b][i]);c.font=`600 21px ${FONT}`;c.textAlign='center';c.fillText(t,x+65,py+884);c.textAlign='left';});
    rr(c,px,py+ph-150,pw,150,0,R.dark);
    [R.a,R.c,R.d,R.b].forEach((f,i)=>{c.beginPath();c.arc(px+95+i*117,py+ph-75,26,0,7);c.fillStyle=f;c.fill();});
    c.restore();
    return cv;
  }

  /* ---- room mockup: flat illustration of a living room ---- */
  function room(cols,shift){
    const R=roles(cols,shift),W=1500,H=1100,cv=mk(W,H),c=cv.getContext('2d');
    const wall=R.bg,floor=R.floor,sofa=R.a,cush=[R.b,R.c,R.d];
    c.fillStyle=wall;c.fillRect(0,0,W,760);
    c.fillStyle=mix(wall,R.dark,.08);c.fillRect(0,690,W,70);           // skirting
    c.fillStyle=floor;c.fillRect(0,760,W,340);
    c.fillStyle=mix(floor,'#000000',.1);for(let i=0;i<7;i++)c.fillRect(0,760+i*50,W,3);
    // window + curtains
    rr(c,980,130,330,380,10,mix(R.bg,'#BFE3FF',.55));
    c.fillStyle=R.bg;c.fillRect(1142,130,6,380);c.fillRect(980,315,330,6);
    rr(c,940,100,70,470,8,R.c);rr(c,1280,100,70,470,8,R.c);rr(c,920,86,450,20,10,R.dark);
    // picture frame
    rr(c,300,150,300,210,8,R.dark);rr(c,318,168,264,174,4,R.b);
    c.fillStyle=R.d;c.beginPath();c.arc(430,235,34,0,7);c.fill();
    c.fillStyle=R.a;c.beginPath();c.moveTo(318,342);c.lineTo(420,260);c.lineTo(500,342);c.fill();
    // rug
    c.fillStyle=R.d;c.beginPath();c.ellipse(750,950,520,110,0,0,7);c.fill();
    c.fillStyle=mix(R.d,R.bg,.35);c.beginPath();c.ellipse(750,950,410,80,0,0,7);c.fill();
    // sofa
    rr(c,260,470,780,260,40,sofa);                                        // back
    rr(c,230,600,840,190,36,mix(sofa,'#000000',.12));                   // base
    rr(c,300,590,340,120,24,mix(sofa,'#FFFFFF',.1));rr(c,660,590,340,120,24,mix(sofa,'#FFFFFF',.1));
    rr(c,200,540,110,250,40,mix(sofa,'#000000',.2));rr(c,990,540,110,250,40,mix(sofa,'#000000',.2));
    c.fillStyle='#2a2a2a';[260,1000].forEach(x=>c.fillRect(x,790,22,40));
    // cushions
    [[330,520,130,cush[0],-.12],[470,540,110,cush[1],.08],[830,525,130,cush[2],.1]].forEach(([x,y,s,f,a])=>{
      c.save();c.translate(x+s/2,y+s/2);c.rotate(a);rr(c,-s/2,-s/2,s,s,22,f);c.restore();});
    // side table + lamp
    rr(c,1110,640,150,18,6,R.dark);c.fillStyle=R.dark;c.fillRect(1125,658,12,150);c.fillRect(1233,658,12,150);
    c.fillStyle=R.dark;c.fillRect(1180,520,8,120);
    c.fillStyle=R.b;c.beginPath();c.moveTo(1130,520);c.lineTo(1240,520);c.lineTo(1215,445);c.lineTo(1155,445);c.fill();
    // plant
    rr(c,90,650,110,140,14,R.dark);
    [-1,0,1].forEach(k=>{c.fillStyle=R.c;c.beginPath();c.ellipse(145+k*45,600-Math.abs(k)*20,28,85,k*.5,0,7);c.fill();});
    return cv;
  }

  const toBlob=cv=>new Promise(r=>cv.toBlob(r,'image/png'));
  return {sheet,ui,room,toBlob};
})();
