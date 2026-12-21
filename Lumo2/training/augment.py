"""Generate a separate corpus of phonetic prompts. No evaluation clips used here."""
import os,random,pickle,sys
import numpy as np
from speech import Speaker
from pathlib import Path
worker=int(sys.argv[1])
rng=random.Random(170+worker)
model=Speaker(next(Path('sdk').glob('*libritts_r*.onnx')))
vowels=['ɑ','a','æ','ʌ','ə','ɛ','eɪ','iː','ɪ','uː','oʊ','ɔː','aɪ','ɒ','ʊ','o','e','u','i']
cons=list('ppbbbmmmwwffvvθðjtkdɡnlɹlssʃzhʒ')
data=[]
for j in range(115):
 words=[]
 for k in range(rng.randint(4,8)):
  word=''
  for l in range(rng.randint(1,3)):
   word+=(rng.choice(cons) if rng.random()<.87 else '')+('ˈ' if not l else '')+rng.choice(vowels)
   if rng.random()<.38:word+=rng.choice(cons)
  words.append(word)
 x,sr,labels,_=model.synth(" ".join(words),True,rng.randint(0,903),rng.uniform(.83,1.16))
 data.append((x,sr,labels))
 if j%25==0: print(worker,j,flush=True)
with open('lab/aug'+str(worker)+'.data','wb') as fp:pickle.dump(data,fp)
