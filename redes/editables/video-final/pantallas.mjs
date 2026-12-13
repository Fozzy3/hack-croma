// node pantallas.mjs [prueba]: dibuja insumos/pantallas.html en trabajo/pantallas/*.mp4. Necesita playwright-core y Chrome.
import { chromium } from 'playwright-core'; import { spawn } from 'node:child_process'; import { once } from 'node:events';
const A=process.env.AQUI ?? process.cwd(), prueba=process.argv[2]; const b=await chromium.launch({channel:'chrome'}); const p=await b.newPage({viewport:{width:1920,height:1080}});
await p.goto('file://'+A+'/insumos/pantallas.html'); await p.evaluate(()=>listo());
const P=await p.evaluate(()=>Object.fromEntries(Object.entries(P).map(([i,x])=>[i,{de:x.de,a:x.a,k:x.k.map(k=>k[0])}])));
for (const [id,{de,a,k}] of Object.entries(P)) {
  if (prueba) { for (let i=0;i<k.length;i++){ await p.evaluate(([id,t])=>pinta(id,t),[id,(k[i+1]??a)-.04]); await p.screenshot({path:`${A}/trabajo/pantallas/${id}-${i}.png`}); } continue; }
  const f=spawn('ffmpeg',['-v','error','-y','-f','image2pipe','-framerate','30','-c:v','mjpeg','-i','-','-c:v','libx264','-preset','veryfast','-crf','14','-pix_fmt','yuv420p',`${A}/trabajo/pantallas/${id}.mp4`],{stdio:['pipe','inherit','inherit']});
  let ant='', foto; const n=Math.round(a*30)-Math.round(de*30)+3;
  for (let i=0;i<n;i++){ const c=await p.evaluate(([id,t])=>pinta(id,t),[id,Math.min(de+i/30,a-.01)]); if(!c||c!==ant) foto=await p.screenshot({type:'jpeg',quality:96}); ant=c; if(!f.stdin.write(foto)) await once(f.stdin,'drain'); }
  f.stdin.end(); await once(f,'close'); console.log(id,n);
}
await b.close();
