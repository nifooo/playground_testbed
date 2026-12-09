# Generates the app's voice clips with Chatterbox Multilingual (unmodified voices).
import os, sys, json, subprocess, torch, torchaudio as ta
from chatterbox.mtl_tts import ChatterboxMultilingualTTS
OUT=sys.argv[1]; only=json.loads(sys.argv[2]) if len(sys.argv)>2 else None   # {"de/n5":seed,...}
W={'de':['null','Eins','Zwei','Drei','Vier','Fünf','Sechs','Sieben','Acht','Neun','Zehn','Elf','Zwölf','Dreizehn','Vierzehn','Fünfzehn','Sechzehn','Siebzehn','Achtzehn','Neunzehn','Zwanzig'],
   'en':['zero','One','Two','Three','Four','Five','Six','Seven','Eight','Nine','Ten','Eleven','Twelve','Thirteen','Fourteen','Fifteen','Sixteen','Seventeen','Eighteen','Nineteen','Twenty']}
P={'de':{'good':['Juhu! Richtig!','Hurra! Super gemacht!','Ja! Toll!','Wow, klasse!','Jippie! Genau!'],
         'again':['Hoppla! Nochmal:','Ui, fast! Hör nochmal:','Nö, das nicht! Nochmal:'],
         'hello':'Hallo! Wir lernen Zahlen! Eins, zwei, drei!'},
   'en':{'good':['Hooray! You got it!','Woohoo! Well done!','Yes! Awesome!','Wow, brilliant!',"Yippee! That's it!"],
         'again':['Oops! Try again:','Ooh, nearly! Listen:','Not that one! Again:'],
         'hello':"Hi! Let's learn numbers! One, two, three!"}}
VOICE={'de':dict(audio_prompt_path=os.path.join(os.path.dirname(os.path.abspath(__file__)),'ref','ref_13871.wav'),exaggeration=0.6,cfg_weight=0.5),
       'en':dict(exaggeration=0.8,cfg_weight=0.3)}
def items(lang):
    d={f'n{i}':W[lang][i]+'!' for i in range(1,21)}
    d.update({f'good{i}':t for i,t in enumerate(P[lang]['good'])})
    d.update({f'again{i}':t for i,t in enumerate(P[lang]['again'])})
    d['hello']=P[lang]['hello']; return d
if __name__=='__main__':
    m=ChatterboxMultilingualTTS.from_pretrained(device='cpu')
    default_conds=m.conds
    for lang in ['de','en']:
        m.conds=default_conds
        os.makedirs(f'{OUT}/{lang}',exist_ok=True)
        for k,t in items(lang).items():
            key=f'{lang}/{k}'
            if only is not None and key not in only: continue
            torch.manual_seed(only[key] if only else 3)
            w=m.generate(t,language_id=lang,**VOICE[lang])
            ta.save(f'{OUT}/{key}.wav',w,m.sr); print(key,flush=True)
