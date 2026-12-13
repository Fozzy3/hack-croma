// node hacer.mjs (con playwright-core instalado): rotulos/*.png transparentes y conexiones-09.mp4, de 6 s
import { chromium } from 'playwright-core'; import { spawn } from 'node:child_process'; import { once } from 'node:events';
const A=process.env.AQUI ?? process.cwd(); const b=await chromium.launch({channel:'chrome'}); const p=await b.newPage({viewport:{width:1920,height:1080}});
await p.goto('file://'+A+'/rotulos.html'); await p.evaluate(()=>document.fonts.ready);
const ve=id=>p.evaluate(id=>document.querySelectorAll('.l').forEach(e=>e.classList.toggle('v',e.id===id)),id);
for (const id of await p.$$eval('.l',e=>e.map(x=>x.id).filter(x=>x!=='red'))) { await ve(id); await p.screenshot({path:`${A}/rotulos/${id}.png`,omitBackground:true}); }
await ve('red'); const f=spawn('ffmpeg',['-v','error','-y','-f','image2pipe','-framerate','30','-i','-','-c:v','libx264','-crf','16','-pix_fmt','yuv420p','-movflags','+faststart',A+'/conexiones-09.mp4'],{stdio:['pipe','inherit','inherit']});
for (let k=0;k<180;k++){ await p.evaluate(t=>pinta(t),k/30); if(!f.stdin.write(await p.screenshot({type:'png'}))) await once(f.stdin,'drain'); } f.stdin.end(); await once(f,'close'); await b.close(); console.log('listo');
