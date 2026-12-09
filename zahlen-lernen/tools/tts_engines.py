import sys, wave, numpy as np, soundfile as sf
from kokoro_onnx import Kokoro
from piper import PiperVoice
from piper.config import SynthesisConfig
_k=None; _p={}
def kokoro(text, voice, out, speed=1.0):
    global _k
    if _k is None: _k=Kokoro('kokoro.onnx','voices.bin')
    lang='en-gb' if voice.startswith('b') else 'en-us'
    s,sr=_k.create(text, voice=voice, speed=speed, lang=lang)
    sf.write(out, s, sr)
def piper(text, model, out, scale=1.0):
    if model not in _p: _p[model]=PiperVoice.load(model+'.onnx')
    v=_p[model]
    with wave.open(out,'wb') as w:
        v.synthesize_wav(text, w, syn_config=SynthesisConfig(length_scale=scale, noise_scale=0.75, noise_w_scale=0.9))
if __name__=='__main__':
    kokoro("Hi! Let's learn numbers! One, two, three! Hooray, you got it!", 'bf_lily', 't_en.wav')
    piper("Hallo! Wir lernen Zahlen! Eins, zwei, drei! Juhu, richtig!", 'de_DE-kerstin-medium', 't_de.wav')
