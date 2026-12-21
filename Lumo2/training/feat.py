"""Create mel features and targets from synthetic utterances."""
import numpy as np
from pathlib import Path
rng=np.random.default_rng(938)
M=26
mel=np.geomspace(760,8100,M+2)-700
hz=np.arange(257)*16000/512
filt=np.array([np.maximum(0,np.minimum((hz-a)/(b-a),(c-hz)/(c-b))) for a,b,c in zip(mel,mel[1:],mel[2:])]).T

def features(x):
 n=int(np.ceil(len(x)/160))
 frames=np.lib.stride_tricks.sliding_window_view(np.pad(x,(120,400)),400)[::160][:n]
 spec=np.abs(np.fft.rfft(frames*np.hanning(400),512))**2@filt
 db=np.log(np.maximum(1e-12,spec.sum(axis=1)))
 baseline=np.percentile(db,92)
 rel=np.clip((db-baseline)/5,-2.3,1)
 l=np.log(spec+np.exp(baseline)*1e-7)
 l-=l.mean(axis=1,keepdims=True)
 l-=l[rel>-.85].mean(axis=0,keepdims=True)*.72
 mat=np.c_[l/3,rel]
 return mat,rel
import pickle
def cache(filename):
 with open(filename,'rb') as fp:items=pickle.load(fp)
 Z=[];Y=[]
 for x,sr,labels in items:
  for ratio in [1,rng.uniform(.89,1.13)]:
   y=np.interp(np.arange(0,len(x),sr*ratio/16000),np.arange(len(x)),x)
   y+=rng.normal(0,np.std(y)*10**rng.uniform(-3.4,-1.38),len(y))
   X,r=features(y)
   f=X
   ends=np.array([t for c,t in labels]); t=(np.arange(len(X))+.5)*.01*ratio
   ix=np.minimum(len(ends)-1,np.searchsorted(ends,t))
   k=np.array([c for c,_ in labels])[ix]-1
   k[r<-1.42]=-100
   Z.append(f.astype('f'));Y.append(k)
 np.savez(str(filename)+'.npz',X=np.concatenate(Z),y=np.concatenate(Y))
if __name__=='__main__':
 import sys
 for f in sys.argv[1:]:cache(f)
