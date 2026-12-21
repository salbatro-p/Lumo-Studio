import numpy as np, onnx, onnxruntime as ort
from ctypes import *
import espeakng_loader as loader
from pathlib import Path
import glob,unicodedata,json,os,random
s=CDLL(str(loader.get_library_path()))
s.espeak_Initialize(2,0,str(Path(loader.get_data_path()).parent).encode(),0)
s.espeak_TextToPhonemes.restype=c_char_p
def phonemes(voice,text):
 assert s.espeak_SetVoiceByName(voice.encode())==0
 value=c_char_p(text.encode())
 result=''
 while value.value:
  result+=s.espeak_TextToPhonemes(byref(value),1,2).decode()
 return unicodedata.normalize("NFD",result.strip())
groups=["aɑɐæʌ","eəɛɜɚ","iɪɨɯj","oɔɒøœ","uʊʉyʏwɥ","mpbɱ","fvβʋ","szʒʃʂʐɕ","tθdðkɡgnŋɲɾɹrhχxçħʁʔʕɣq","lɫʎ"]
ids={x:i+1 for i,g in enumerate(groups) for x in g}
class Speaker:
 def __init__(self,path):
  self.config=c=json.load(open(str(path)+'.json'));self.v=c["espeak"]["voice"];self.rate=c["audio"]["sample_rate"]
  self.table=c['phoneme_id_map']
  m=onnx.load(str(path)); node=next(n for n in m.graph.node if n.op_type=='Ceil')
  m.graph.output.append(onnx.helper.make_tensor_value_info(node.output[0],onnx.TensorProto.FLOAT,None))
  opt=ort.SessionOptions();opt.intra_op_num_threads=1;opt.inter_op_num_threads=1
  self.net=ort.InferenceSession(m.SerializeToString(),opt,providers=['CPUExecutionProvider'])
 def synth(self,line,raw=False,sid=0,pace=1):
  ipa=line if raw else phonemes(self.v,line)
  tokens=['^','_']
  for c in ipa+'.':
   if c in self.table:tokens.extend([c,'_'])
  tokens.append('$')
  nums=[self.table[x][0] for x in tokens]
  payload={'input':np.asarray([nums],np.int64),'input_lengths':np.asarray([len(nums)],np.int64),
   'scales':np.array([.53,pace,.38],np.float32)}
  if self.config["num_speakers"]>1:payload['sid']=np.array([sid],np.int64)
  wave,dur=self.net.run(None,payload)
  wave=wave.flatten();dur=dur.flatten()
  assert len(dur)==len(nums)
  frames=dur.cumsum()*len(wave)/dur.sum()/self.rate
  mid=frames-.5*np.diff(frames,prepend=0)
  items=[(mid[i],ids[x]) for i,x in enumerate(tokens) if x in ids]
  ends=[(a[0]+b[0])*.5 for a,b in zip(items,items[1:])]+[frames[-1]]
  return wave,self.rate,[(a[1],float(b)) for a,b in zip(items,ends)],ipa
samples={
 "ar":"مَرْحَبًا بِكُمْ فِي مَدِينَتِنَا. الْيَوْمَ سَنَذْهَبُ مَعًا إِلَى الْبَحْرِ.",
 "en":"My little brother bought a blue balloon. We love to play by the sea.",
 "tr":"Bugün babamla markete gittim. Bir elma ve bir muz aldım.",
 "fr":"Bonjour mes amis. Vous pouvez venir avec moi à la plage.",
 "es":"Mi mamá prepara la comida. Vamos a pasear por el parque."}
if __name__=='__main__':
 import subprocess
 from scipy.io import wavfile
 for code,line in samples.items():
  path=next(p for p in Path('sdk').glob(code+'*.onnx') if 'libritts' not in p.name)
  voice=Speaker(path);print(path,voice.v,flush=True)
  audio,sr,labels,ipa=voice.synth(line)
  print(ipa,len(audio)/sr,flush=True)
  wavfile.write('lab/'+code+'.wav',sr,(np.pad(audio/max(.01,abs(audio).max())*.86,(sr//2,sr//2))*32767).astype('int16'))
  json.dump([[k,v+.5] for k,v in labels],open('lab/'+code+'.json','w'))
  subprocess.run(['ffmpeg','-y','-v','error','-i','lab/'+code+'.wav','-b:a','128k','lab/'+code+'.mp3'],check=True)
  subprocess.run(['ffmpeg','-y','-v','error','-i','lab/'+code+'.mp3','-ar','44100','-ac','1','-f','s16le','lab/'+code+'.pcm'],check=True)
