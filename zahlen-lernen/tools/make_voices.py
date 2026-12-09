import os, subprocess, wave, numpy as np, soundfile as sf, json
from tts_engines import kokoro
from piper import PiperVoice
from piper.config import SynthesisConfig
OUT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','web','voice')
W={'de':['null','Eins','Zwei','Drei','Vier','Fünf','Sechs','Sieben','Acht','Neun','Zehn','Elf','Zwölf','Dreizehn','Vierzehn','Fünfzehn','Sechzehn','Siebzehn','Achtzehn','Neunzehn','Zwanzig'],
   'en':['zero','One','Two','Three','Four','Five','Six','Seven','Eight','Nine','Ten','Eleven','Twelve','Thirteen','Fourteen','Fifteen','Sixteen','Seventeen','Eighteen','Nineteen','Twenty']}
P={'de':{'good':['Juhu! Richtig!','Hurra! Super gemacht!','Ja! Toll!','Wow, klasse!','Jippie! Genau!'],
         'again':['Hoppla! Nochmal:','Ui, fast! Hör nochmal:','Nö, das nicht! Nochmal:'],
         'hello':'Hallo! Wir lernen Zahlen! Eins, zwei, drei!'},
   'en':{'good':['Hooray! You got it!','Woohoo! Well done!','Yes! Awesome!','Wow, brilliant!','Yippee! That’s it!'],
         'again':['Oops! Try again:','Ooh, nearly! Listen:','Not that one! Again:'],
         'hello':'Hi! Let’s learn numbers! One, two, three!'}}
PITCH={'kid':{'de':1.45,'en':1.25},'adult':{'de':1.0,'en':1.0}}
pv=PiperVoice.load('de_DE-thorsten_emotional-medium.onnx')
ph=PiperVoice.load('de_DE-thorsten-high.onnx')
def synth(lang,text,path):
    if lang=='de':
        num=text.rstrip('!') in W['de']
        with wave.open(path,'wb') as w:
            if num: ph.synthesize_wav(text,w,syn_config=SynthesisConfig(length_scale=1.05))
            else: pv.synthesize_wav(text,w,syn_config=SynthesisConfig(speaker_id=0,length_scale=1.05))
    else:
        kokoro(text.replace('’',"'"),'af_heart',path,speed=0.95)
def finish(src,dst,pitch):
    tmp=dst+'.wav'
    af=f"silenceremove=start_periods=1:start_threshold=-45dB,areverse,silenceremove=start_periods=1:start_threshold=-45dB,areverse"
    if pitch!=1.0: af=f"rubberband=pitch={pitch}:formant=shifted,"+af
    subprocess.run(['ffmpeg','-v','error','-y','-i',src,'-af',af,'-ar','24000','-ac','1',tmp],check=True)
    x,sr=sf.read(tmp); rms=np.sqrt((x**2).mean())+1e-9
    x=x*min(0.12/rms, 0.95/ (np.abs(x).max()+1e-9))
    x=np.concatenate([np.zeros(int(.04*sr)),x,np.zeros(int(.08*sr))])
    sf.write(tmp,x,sr)
    subprocess.run(['ffmpeg','-v','error','-y','-i',tmp,'-c:a','libmp3lame','-b:a','48k',dst],check=True); os.remove(tmp)
os.makedirs('raw',exist_ok=True)
for lang in ['de','en']:
    items={f'n{i}':W[lang][i]+'!' for i in range(1,21)}
    items.update({f'good{i}':t for i,t in enumerate(P[lang]['good'])})
    items.update({f'again{i}':t for i,t in enumerate(P[lang]['again'])})
    items['hello']=P[lang]['hello']
    for k,t in items.items():
        raw=f'raw/{lang}_{k}.wav'; synth(lang,t,raw)
        for mode in ['kid','adult']:
            d=f'{OUT}/{lang}-{mode}'; os.makedirs(d,exist_ok=True)
            finish(raw,f'{d}/{k}.mp3',PITCH[mode][lang])
    print(lang,'done',len(items))
