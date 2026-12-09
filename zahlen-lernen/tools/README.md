# Stimmen neu erzeugen

Die Sprachclips in `../web/voice/{de,en}/` stammen aus **Chatterbox Multilingual**
(Resemble AI, MIT-Lizenz) und sind nicht nachbearbeitet. Nur die Lautstärke ist
angeglichen, und bei einigen Zahlen ist ein Nachgeräusch nach dem Wort abgeschnitten.

- **Deutsch:** Die Stimme richtet sich nach `ref/ref_13871.wav`, einer Hörbuch-Aufnahme
  aus dem CML-TTS-Datensatz (CC-BY 4.0, LibriVox, Sprecherin 13871).
  Einstellungen: `exaggeration=0.6`, `cfg_weight=0.5`
- **Englisch:** Chatterbox-Standardstimme, `exaggeration=0.8`, `cfg_weight=0.3`

```
python3 -m venv cb && cb/bin/pip install chatterbox-tts "setuptools<81"
cb/bin/python make_voices.py OUT_DIR                      # alle Clips als WAV
cb/bin/python make_voices.py OUT_DIR '{"en/n8": 11}'      # einzelne Clips mit anderem Seed
python3 check_clips.py OUT_DIR de/n1 en/n8 ...            # Prüfung per Whisper (faster-whisper)
python3 bursts.py OUT_DIR/*/n*.wav                        # findet Nachgeräusche/Wiederholungen
```

Hinweise:
- Chatterbox stürzt bei sehr kurzen Texten ab: In
  `chatterbox/models/t3/inference/alignment_stream_analyzer.py` muss `alignment_repetition`
  zusätzlich `A.shape[1] > 5` prüfen.
- Kurze Wörter wiederholt das Modell gelegentlich oder hängt Geräusche an. Darum jeden Clip
  prüfen und bei Bedarf mit anderem Seed neu erzeugen. „Eight“ funktioniert am besten als
  `eight!` mit Seed 5.
- WAV → MP3: `ffmpeg -i X.wav -af "apad=pad_dur=0.1,loudnorm=I=-18:TP=-1.5" -ar 24000 -ac 1 -b:a 56k X.mp3`
