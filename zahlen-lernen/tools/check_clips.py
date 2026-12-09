# usage: qa2.py DIR key1 key2 ...  -> prints JSON {key: [ok, dur, transcript]}
import sys, subprocess, numpy as np, re, json, difflib
from faster_whisper import WhisperModel
sys.path.insert(0,'.')
m=WhisperModel('small',device='cpu',compute_type='int8')
W={'de':['null','eins','zwei','drei','vier','fünf','sechs','sieben','acht','neun','zehn','elf','zwölf','dreizehn','vierzehn','fünfzehn','sechzehn','siebzehn','achtzehn','neunzehn','zwanzig'],
   'en':['zero','one','two','three','four','five','six','seven','eight','nine','ten','eleven','twelve','thirteen','fourteen','fifteen','sixteen','seventeen','eighteen','nineteen','twenty']}
P={'de':{'good':['Juhu! Richtig!','Hurra! Super gemacht!','Ja! Toll!','Wow, klasse!','Jippie! Genau!'],'again':['Hoppla! Nochmal:','Ui, fast! Hör nochmal:','Nö, das nicht! Nochmal:'],'hello':'Hallo! Wir lernen Zahlen! Eins, zwei, drei!'},
   'en':{'good':['Hooray! You got it!','Woohoo! Well done!','Yes! Awesome!','Wow, brilliant!',"Yippee! That's it!"],'again':['Oops! Try again:','Ooh, nearly! Listen:','Not that one! Again:'],'hello':"Hi! Let's learn numbers! One, two, three!"}}
PR={'de':'Zahlen von eins bis zwanzig.','en':'Numbers from one to twenty.'}
def words(t,lang):
    toks=re.sub(r"[^\wäöüß ]",' ',t.lower().replace("'",'')).split()
    out=[]
    for x in toks: out.append(str(W[lang].index(x)) if x in W[lang] else x)
    return out
def expected(lang,k):
    if k.startswith('n'): return k[1:]
    if k=='hello': return P[lang]['hello']
    return P[lang][k.rstrip('0123456789')][int(re.sub(r'\D','',k))]
D=sys.argv[1]; res={}
for key in sys.argv[2:]:
    lang,k=key.split('/')
    raw=subprocess.run(['ffmpeg','-v','error','-i',f'{D}/{key}.wav','-f','f32le','-ac','1','-ar','16000','-'],capture_output=True).stdout
    x=np.frombuffer(raw,np.float32); dur=len(x)/16000; pad=np.zeros(8000,np.float32)
    isnum=k.startswith('n')
    segs,_=m.transcribe(np.concatenate([pad,x,pad]),language=lang,beam_size=5,without_timestamps=True,initial_prompt=PR[lang] if isnum else None)
    t=' '.join(s.text.strip() for s in segs); got=words(t,lang)
    if isnum:
        ok = got==[k[1:]] and dur<2.0
    else:
        exp=words(expected(lang,k),lang)
        r=difflib.SequenceMatcher(a=exp,b=[g.replace('noch mal','nochmal') for g in got]).ratio()
        ok = r>=0.7 and len(got)<=len(exp)+1 and dur<0.45*len(exp)+1.6
    res[key]=[ok,round(dur,2),t]
print('JSON'+json.dumps(res,ensure_ascii=False))
