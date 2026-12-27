#!/usr/bin/env python3
"""Проверка имени «Muse» на синтезированных голосах: tools/wake_lab.py <папка модели> <куда писать>.

Какие слова знает модель, как часто ловится имя и как часто оно мерещится в обычной речи.
"""
import json, re, subprocess, sys, wave
from pathlib import Path
from vosk import Model, KaldiRecognizer, SetLogLevel

SetLogLevel(-1)
model = Model(sys.argv[1])
out = Path(sys.argv[2]); out.mkdir(parents=True, exist_ok=True)
VOICES = ["anna", "elena", "irina", "aleksandr", "artemiy", "pavel", "tatiana", "victoria", "mikhail", "vitaliy", "yuriy", "arina"]
CALLS = ["Хей мьюз", "Эй мьюз", "Мьюз", "Хей, мьюс"]
COMMANDS = ["вруби мой плейлист", "громче", "следующий трек", "включи кино группа крови", "громкость пятьдесят", "поставь на паузу"]
OTHER = [
    "Мы уже идём домой, потом поговорим", "Включи музыку погромче, мне нравится", "Какой музей сегодня открыт",
    "Мой муж пришёл с работы и лёг спать", "Союз нерушимый республик свободных", "Он ввёл меня в конфуз своим вопросом",
    "Моя муза сегодня молчит", "Мои друзья уехали на море", "Музыкант играл на гитаре весь вечер", "Эй, ты куда пошёл",
    "Я купил арбуз и дыню на рынке", "Минус пять градусов на улице", "Блюз и джаз звучали до утра", "Хей, ребята, привет всем",
]
CANDIDATES = """мьюз мюз мьюс мюс муз муза музы музу мисс мюзик мьюзик мюсли юз юс узы муж мус мьюзе мюзе мью мю ньюс ньюз
мюзикл мьюзикл мисью мюзет союз блюз хей эй хэй хай окей гей спотифай спотифае спотик ютуб ютубе ютюб яндекс яндексе фонк
плейлист вруби громче громкость""".split()

def say(voice, text, path):
    raw = str(path) + ".raw.wav"
    subprocess.run(["RHVoice-test", "-p", voice, "-o", raw], input=text.encode(), check=True, stderr=subprocess.DEVNULL)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", raw, "-af", "adelay=700,apad=pad_dur=1.6", "-ar", "16000", "-ac", "1", "-sample_fmt", "s16", str(path)], check=True)
    Path(raw).unlink()

def chunks(path):
    data = wave.open(str(path)).readframes(10**9)
    return [data[i:i + 3200] for i in range(0, len(data), 3200)]

def wake(path, words, conf):
    """Секунда, когда имя поймано, конец имени, хвост текста."""
    g = words + [f"{c} {w}" for c in ("хей", "эй", "хэй", "окей") for w in words] + ["[unk]"]
    r = KaldiRecognizer(model, 16000, json.dumps(g, ensure_ascii=False)); r.SetWords(True); r.SetPartialWords(True)
    cs = chunks(path)
    for i, c in enumerate(cs):
        closed = r.AcceptWaveform(c)
        j = json.loads(r.Result() if closed else r.PartialResult())
        for w in j.get("result", j.get("partial_result", [])):
            if w["word"] in words and w.get("conf", 1) >= conf:
                end = w["end"]
                f = KaldiRecognizer(model, 16000)
                data = b"".join(cs)[int(end * 16000) * 2:]
                f.AcceptWaveform(data)
                return (i + 1) * 0.1, end, json.loads(f.FinalResult())["text"]
    return None

def free(path):
    r = KaldiRecognizer(model, 16000)
    for c in chunks(path): r.AcceptWaveform(c)
    return json.loads(r.FinalResult())["text"]

known = [w for w in CANDIDATES if model.vosk_model_find_word(w) >= 0]
print("знает:", known); print("не знает:", [w for w in CANDIDATES if w not in known])

pos, neg = [], []
for vi, v in enumerate(VOICES):
    for ci, c in enumerate(CALLS):
        cmd = COMMANDS[(vi + ci) % len(COMMANDS)]
        p = out / f"pos_{v}_{ci}.wav"; say(v, f"{c}, {cmd}.", p); pos.append((p, c, cmd))
for i, t in enumerate(OTHER):
    for v in VOICES[i % 3::3]:
        p = out / f"neg_{i}_{v}.wav"; say(v, t + ".", p); neg.append((p, t))

print("\nкак слышится имя целиком:")
for p, c, cmd in pos: print(f"  {p.stem:22} {c}, {cmd} -> {free(p)}")

src = Path(__file__).parent.parent / "app/src/main/java/app/muse/voice/Wake.kt"
shipped = re.findall(r'"([^"]+)"', re.search(r"val words = listOf\((.*?)\)", src.read_text(), re.S).group(1))
sets = {"в приложении": shipped}
for w in ["мьюз", "мюз", "мьюс", "мюс", "муз", "мюзик", "юз", "мью", "мю", "ньюс", "ньюз", "мус", "мисс"]:
    if w in known: sets[w] = [w]
for name, words in sets.items():
    words = [w for w in words if w in known]
    if not words: print(f"\n{name}: ни одного известного слова"); continue
    for conf in (0.5, 0.7, 0.9):
        hits = [(p, cmd, wake(p, words, conf)) for p, _, cmd in pos]
        false = [(p.stem, t) for p, t in neg if wake(p, words, conf)]
        ok = [h for h in hits if h[2]]
        good = sum(h[1] == h[2][2] for h in ok)
        print(f"\n{name} {words} порог {conf}: поймано {len(ok)}/{len(hits)}, команда слово в слово {good}, ложных {len(false)}/{len(neg)}")
        if name == "в приложении" and conf == 0.7:
            for p, cmd, h in hits: print("   ", p.stem, "|", cmd, "|", h)
            for f in false: print("    ложно:", f)
