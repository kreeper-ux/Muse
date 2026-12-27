#!/usr/bin/env python3
"""Проверка имени «Muse» на синтезированных голосах: tools/wake_lab.py <папка модели> <куда писать>.

Какие слова знает модель, как часто ловится имя и как часто оно мерещится в обычной речи.
"""
import json, re, subprocess, sys, wave
from multiprocessing import get_context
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
    "Смотри новости на канале", "Семью с детьми пустили без очереди", "Все ушли, а он остался", "Возьми плюс один билет", "Эй, Миша, иди сюда",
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

def text_from(path, end):
    f = KaldiRecognizer(model, 16000)
    f.AcceptWaveform(b"".join(chunks(path))[int(end * 16000) * 2:])
    return json.loads(f.FinalResult())["text"]

def wake(job):
    """Для каждого порога: когда поймано имя и где оно кончилось."""
    path, words, decoys = job
    g = words + [f"{c} {w}" for c in ("хей", "эй", "хэй", "окей") for w in words] + decoys + ["[unk]"]
    r = KaldiRecognizer(model, 16000, json.dumps(g, ensure_ascii=False)); r.SetWords(True); r.SetPartialWords(True)
    found = {}
    for i, c in enumerate(chunks(path)):
        closed = r.AcceptWaveform(c)
        j = json.loads(r.Result() if closed else r.PartialResult())
        for w in j.get("result", j.get("partial_result", [])):
            if w["word"] in words:
                for conf in LEVELS:
                    if w.get("conf", 1) >= conf: found.setdefault(conf, (round((i + 1) * 0.1, 1), w["end"], w["word"], round(w.get("conf", 1), 2)))
    return found

LEVELS = (0.5, 0.7, 0.9, 0.99)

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

print("\nкак слышится имя целиком:", flush=True)
for p, c, cmd in pos: print(f"  {p.stem:22} {c}, {cmd} -> {free(p)}")

kt = (Path(__file__).parent.parent / "app/src/main/java/app/muse/voice/Wake.kt").read_text()
def kotlin(name):
    m = re.search(r"val " + name + r" = listOf\((.*?)\)", kt, re.S)
    return re.findall(r'"([^"]+)"', m.group(1)) if m else []
D = ["музыка", "музыку", "музыки", "музей", "муза", "муж", "мы уже", "минус", "союз", "мой", "мои", "эй ты", "юг", "мисс", "блюз", "арбуз"]
sets = {
    "в приложении": (kotlin("words"), kotlin("decoys")),
    "мьюз": (["мьюз"], []), "мьюз ньюс": (["мьюз", "ньюс", "ньюз"], []), "мьюз юз": (["мьюз", "ньюс", "ньюз", "юз", "юс"], []),
    "мьюз и обманки": (["мьюз"], D), "мьюз ньюс и обманки": (["мьюз", "ньюс", "ньюз"], D), "мьюз юз и обманки": (["мьюз", "ньюс", "ньюз", "юз", "юс"], D),
}
print("\nкак слышатся сервисы и английские имена:")
for t in ["вруби мой плейлист в спотифай", "включи кино в спотифае", "включи кино в ютубе", "поставь музыку в яндексе", "включи фонк", "вруби плейлист фонк",
          "включи линкин парк", "вруби металлику", "включи имэджин драгонс", "вруби музыку", "выруби музыку", "вруби погромче", "громкость тридцать пять"]:
    for v in ("anna", "aleksandr"):
        p = out / "x.wav"; say(v, t + ".", p); print(f"  {t} -> {free(p)}", flush=True)

with get_context("fork").Pool() as pool:
    for name, (words, decoys) in sets.items():
        words = [w for w in words if w in known]
        if not words: print(f"\n{name}: ни одного известного слова"); continue
        hits = pool.map(wake, [(p, words, decoys) for p, _, _ in pos])
        false = pool.map(wake, [(p, words, decoys) for p, _ in neg])
        print(f"\n{name} {words}: " + ", ".join(
            f"порог {c}: {sum(c in h for h in hits)}/{len(hits)} ложных {sum(c in f for f in false)}/{len(false)}" for c in LEVELS), flush=True)
        if name == "в приложении":
            for (p, _, cmd), h in zip(pos, hits): print("   ", p.stem, "|", cmd, "|", text_from(p, h[0.7][1]) if 0.7 in h else None, "|", h)
            for (p, t), f in zip(neg, false):
                if f: print("    ложно:", p.stem, t, f)
