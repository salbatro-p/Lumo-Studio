"""Train a CPU temporal convolution network. The exported file holds only inference weights."""
import torch as t
from torch import nn
import numpy as np
from pathlib import Path
import random, time
t.manual_seed(124);np.random.seed(2026);t.set_num_threads(3)
def model():
 net=[];n=27
 for step in [1,2,3,4]:
  net.extend([nn.Conv1d(n,64,3,padding=step,dilation=step,bias=False),nn.BatchNorm1d(64),nn.ReLU(),nn.Dropout(.15)])
  n=64
 net.append(nn.Conv1d(64,10,1))
 return nn.Sequential(*net)
def save(net):
 net.eval()
 with open('lab/temporal.bin','wb') as out:
  out.write(b'LUM2')
  for i in range(0,17,4):
   layer=net[i] if i==16 else nn.utils.fusion.fuse_conv_bn_eval(net[i],net[i+1])
   out.write(layer.weight.detach().permute(0,2,1).contiguous().numpy().astype('>f4').tobytes())
   out.write(layer.bias.detach().numpy().astype('>f4').tobytes())
 net.train()
if __name__=='__main__':
 data=[np.load(f) for f in sorted(Path('lab').glob('*.data.npz'))]
 X=t.tensor(np.concatenate([d['X'] for d in data]));y=t.tensor(np.concatenate([d['y'] for d in data])).long()
 print('training',X.shape,flush=True)
 freq=t.bincount(y[y>=0]);w=(freq.float().mean()/freq)**.46
 net=model();opt=t.optim.AdamW(net.parameters(),lr=.003)
 loss=nn.CrossEntropyLoss(weight=w)
 n=30;length=96;batch=48
 for j in range(n):
  start=time.time();total=0
  if j in [18,25]:opt.param_groups[0]['lr']*=.35
  idx=t.randperm((len(X)-length)//length)*length+np.random.randint(length)
  for a in idx.split(batch):
   index=a[:,None]+t.arange(length)[None,:]
   q=X[index].transpose(1,2)
   q=q+t.randn(len(a),27,1)*.058+t.randn_like(q)*.035
   out=net(q);l=loss(out[:,:,8:-8],y[index][:,8:-8]);opt.zero_grad();l.backward();opt.step();total+=l.item()
  print(j,round(total*batch/len(idx),4),round(time.time()-start,3),flush=True)
  if j%3==2 or j==n-1:save(net)

