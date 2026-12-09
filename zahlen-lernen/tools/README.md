# Stimmen neu erzeugen

```
pip install piper-tts kokoro-onnx soundfile
```

Modelle in dieses Verzeichnis laden (Hugging Face):
- `rhasspy/piper-voices`: `de_DE-thorsten-high.onnx(.json)`, `de_DE-thorsten_emotional-medium.onnx(.json)`
- `onnx-community/Kokoro-82M-v1.0-ONNX`: `onnx/model.onnx` → `kokoro.onnx`;
  `voices/af_heart.bin` als npz-Datei `voices.bin` (Schlüssel `af_heart`, Form 510×1×256)

Dann `python3 make_voices.py` – schreibt nach `../web/voice/`. Braucht `ffmpeg` mit Rubber Band.
