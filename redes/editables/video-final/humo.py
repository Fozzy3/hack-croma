"""Adaptación para video del shader de apps/design-system/src/scripts/humo.ts."""
import numpy as np
from PIL import Image
import subprocess as sp

def smooth(a,b,x):
    t=np.clip((x-a)/(b-a),0,1)
    return t*t*(3-2*t)

def hash2(x,y):
    x,y=(x*123.34)%1,(y*456.21)%1
    d=x*(x+45.32)+y*(y+45.32)
    return ((x+d)*(y+d))%1

A,B=np.meshgrid(np.arange(-128,128),np.arange(-128,128))
lut=hash2(A,B).astype('f')
def fbm(x,y):
    s=0
    for i in range(4):
        a,b=np.floor(x).astype('i'),np.floor(y).astype('i')
        u,v=smooth(0,1,x-a),smooth(0,1,y-b)
        a,b=a+128,b+128
        s=s+(.5**(i+1))*((1-v)*((1-u)*lut[b,a]+u*lut[b,a+1])+v*((1-u)*lut[b+1,a]+u*lut[b+1,a+1]))
        x,y=(.8*x-.6*y)*2.02,(.6*x+.8*y)*2.02
    return s

sp.run(['ffmpeg','-v','error','-y','-i','../../../apps/design-system/src/assets/portada/gioconda-1120.avif','-frames:v','1','trabajo/obra.png'],check=True)
obra=Image.open('trabajo/obra.png').convert('RGB').resize((1228,1373)).crop((0,35,1228,1115))
logo=Image.open('insumos/rotulos/cierre.png').convert('RGBA')
X,Y=np.meshgrid(np.linspace(0,1,240),np.linspace(1,0,210))
x,y=X*1228/1080,Y
dist=np.hypot(x-.575,y-.53)/.55
velo=Image.fromarray((255*smooth(0,.42,X)).astype('uint8')).resize(obra.size)
p=sp.Popen('ffmpeg -v error -y -f rawvideo -pix_fmt rgb24 -s 1920x1080 -r 30 -i - -pix_fmt yuv420p -preset veryfast -crf 16 trabajo/humo.mp4'.split(),stdin=sp.PIPE)
for k in range(205):
    t=k/30*.07
    a,b=fbm(x*2.4+t,y*2.4+t),fbm(x*2.4+5.2-t,y*2.4+1.3-t)
    u,v=x*2.4+4*a,y*2.4+4*b
    r,z=fbm(u+1.7+t*1.4,v+9.2+t*1.4),fbm(u+8.3,v+2.8)
    f=fbm(x*2.4+4*r,y*2.4+4*z)
    orden=.25+.5*fbm(x*2.2+.6*r,y*2.2+.6*z)+.28*smooth(.2,1.6,dist)
    alpha=np.maximum(1-smooth(orden-.16,orden+.16,min(1,k/74)*1.4-.2),smooth(.75,1.7,dist)*smooth(.3,.75,f)*.8)
    m=.5*smooth(.55,1.05,np.hypot(a,b))
    gris=.055+.285*np.minimum(1,f*f*1.9)
    humo=Image.fromarray((np.stack([gris*(1-m)+m*c for c in (.41,.53,.64)]+[alpha],axis=2)*255).astype('uint8')).resize(obra.size)
    fondo=obra.copy()
    fondo.paste(humo,(0,0),humo)
    im=Image.new('RGB',(1920,1080),(14,14,14))
    im.paste(fondo,(692,0),velo)
    im.paste(logo,(-475,0),logo)
    p.stdin.write(im.tobytes())
p.stdin.close()
assert p.wait()==0
