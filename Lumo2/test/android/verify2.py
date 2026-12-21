import zipfile, os, sys, numpy as np, subprocess, json, io
from pathlib import Path
from PIL import Image
p=Path('snow/QA')
for f in sorted(p.glob('*.zip')):
 try:
  with zipfile.ZipFile(f) as z:
   motion=json.loads(z.read('motion.json'))
   ar=[i for i in z.namelist() if i.endswith('.png')]
   assert len(ar)==motion['frames']
   widths=[]
   for name in ar:
    a=np.asarray(Image.open(io.BytesIO(z.read(name))))
    y,x=np.nonzero(a[:,:,3])
    h,w=a.shape[:2]
    widths.append([x.min(),y.min(),w-1-x.max(),h-1-y.max()])
    assert len(x)>w*h*.01 and np.max(a[:,:,3])==255 and a[0,0,3]==0
   print(f.name,len(ar),'frames',w,h,'left top right bottom',np.min(widths,axis=0),'edge contacts',sum(0 in r for r in widths),[i for i,r in enumerate(widths) if 0 in r])
   if 'Layers' in f.name: assert z.read('voice.wav')[44:]==Path('Lumo2/assets/burak.pcm').read_bytes()[:44100*2*3]
 except zipfile.BadZipFile:print(f,'in progress')
for f in sorted(p.glob('*.mp4')):
 try:
  data=subprocess.check_output(['ffmpeg','-v','error','-i',str(f),'-vf','crop=16:16:6:6','-f','rawvideo','-pix_fmt','rgb24','-'])
  frames=np.frombuffer(data,dtype=np.uint8).reshape(-1,16*16,3)
  print(f.name, frames.shape[0], 'frames. corner',frames.mean((0,1)))
 except Exception as e:print(e)
