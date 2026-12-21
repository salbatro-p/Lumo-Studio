import os,random,pickle,sys
import numpy as np
from speech import Speaker,phonemes
from pathlib import Path
worker=int(sys.argv[1])
rng=random.Random(198+worker)
lang=['es','es','fr','en'][worker]
path=next(p for p in Path('sdk').glob(lang+'*.onnx') if lang!='en' or 'libritts' in p.name)
model=Speaker(path)
lex={
'ar':'صَبَاح الْخَيْر بَاب مَكْتَب كِتَاب قَمَر شَمْس نَجْم بَيْت بَحْر فَرَس أَمَل مَطَر فَلَك جَمِيل صَوْت قَلْب وَرْدَة مِفْتَاح نُور حُبّ شَعْر سَيَّارَة مَدْرَسَة نَحْن مَعًا طَعَام مَاء تَمْر زَيْتُون عِنَب صَغِير خُبْز مَوْج زَهْرَة خُضْرَة يَوْم لَيْل سَمَاء فَوْق كَثِير طَبِيب بَابَا غَابَة مُعَلِّم دَرْس بَرْد ثَلْج سُوق بُسْتَان',
'en':'every story begins and ends with a very interesting small detail remember the last time we went to the city mother father baby blue problem apple happy hope dream how when what where she read a book many people like the warm weather here we walk through big streets in the morning do not forget your familiar voice will always make me smile feel fresh it must be very beautiful lovely flowers older younger school before never tomorrow new only together pretty book window speak breath moving family group question food homework first time now safe',
'tr':'evde bahçede birlikte çok güzel seviyorum akşam pencereden küçük mavi kitap yeni bugün önce güneş kalem yol uzun büyük terzi gözlük insan günaydın nasıl gidiyor yavaş tekrar açık bana bak oyun aile deniz öğretmen yapabilir arkadaşlar hayır konuşurken sonra gelmek istiyorum ben ses böyle hava biri görmek köprü baba anne evler içinde şehir yok vapur masa çocuk şimdi akıcı hızla sen daha sana sadece iş örnek birkaç sevimli ders biliyorum bilmiyorum soruyorum',
'fr':"le petit village au bord de la mer avec une belle maison une fleur rouge dans le jardin ma famille aime beaucoup la vie et les enfants sont toujours heureux petit déjeuner après une bonne nuit toutes mes pensées pour toi je suis très content de te voir nouvelle lumière livres demain souvent avant sans pourquoi encore ici comme parler vous voulez venir maintenant bien sûr vite temps musique parmi bonjour bienvenue image école papa porte bleu jaune loin raconter phrase facile essayer première attention ville",
'es':'la pequeña niña juega en el jardín con sus amigos mientras su madre lee un libro bajo los árboles grandes y verdes antes de volver a casa salimos por la mañana hay muchos animales en el mundo pueblo playa verano bienvenidos nuestra nueva historia puede empezar hoy vamos a aprender palabras importantes familia bonito bonito mesa fuerza siempre gracias poco muy bien tiempo después cada persona diferente usted comida fruta papel pelota ventana blanca flor libro madre padre sol cielo lluvia tren barco cámara voz amor música agua'
}
phon={k:[phonemes('en-us' if k=='en' else k,word) for word in words.split()] for k,words in lex.items()}
data=[]
for j in range(100):
 code=lang if j<50 else rng.choice(list(lex))
 line=' '.join(rng.choices(phon[code],k=rng.randint(6,11)))
 x,sr,labels,_=model.synth(line,True,worker if lang=='es' else (rng.randint(0,903) if lang=='en' else 0),rng.uniform(.88,1.12))
 data.append((x,sr,labels))
 if j%25==0: print(worker,j,flush=True)
with open('lab/multi'+str(worker)+'.data','wb') as fp:pickle.dump(data,fp)
