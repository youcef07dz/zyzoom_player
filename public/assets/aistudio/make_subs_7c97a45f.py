#!/usr/bin/env python3
"""Audio -> clean SRT using Vosk word timings, pauses and punctuation.

python make_subs.py input.mp3 --model vosk-model-en-us-0.22 [--punct vosk-recasepunc-en-0.22]
"""
import argparse, difflib, json, os, subprocess, sys, textwrap

LINE, MAX_DUR, MIN_DUR, MAX_CPS, LONG_PAUSE = 42, 7.0, 1.0, 20, 1.0


def transcribe(audio, model_dir):
    from vosk import Model, KaldiRecognizer
    rec = KaldiRecognizer(Model(model_dir), 16000)
    rec.SetWords(True)
    ff = subprocess.Popen(["ffmpeg", "-loglevel", "error", "-i", audio,
                           "-ar", "16000", "-ac", "1", "-f", "s16le", "-"],
                          stdout=subprocess.PIPE)
    words = []
    while data := ff.stdout.read(8000):
        if rec.AcceptWaveform(data):
            words += json.loads(rec.Result()).get("result", [])
    words += json.loads(rec.FinalResult()).get("result", [])
    if ff.wait() != 0:
        sys.exit("ffmpeg could not read the audio file")
    return words


def letters(text):
    """Letters and digits only, plus the index in text each one came from."""
    idx = [i for i, ch in enumerate(text) if ch.isalnum()]
    return "".join(text[i].lower() for i in idx), idx


def punctuate(words, punct_dir, chunk=500):
    """Copy punctuation and capitals onto the words; timings stay untouched."""
    for start in range(0, len(words), chunk):
        part = words[start:start + chunk]
        out = subprocess.run(
            [sys.executable, "recasepunc.py", "predict", "checkpoint"],
            cwd=punct_dir, input=" ".join(w["word"] for w in part),
            capture_output=True, text=True, encoding="utf-8", check=True).stdout
        src, owner = "", []
        for n, w in enumerate(part):
            s = letters(w["word"])[0]
            src += s
            owner += [n] * len(s)
        dst, pos = letters(out)
        match = {}
        sm = difflib.SequenceMatcher(None, src, dst, autojunk=False)
        for a, b, size in sm.get_matching_blocks():
            for k in range(size):
                match[a + k] = pos[b + k]
        for n, w in enumerate(part):
            mine = [match[i] for i, o in enumerate(owner) if o == n and i in match]
            if not mine:
                continue
            if out[mine[0]].isupper():
                w["word"] = w["word"][0].upper() + w["word"][1:]
            tail = out[mine[-1] + 1:].lstrip()[:1]
            if tail and tail in ".,?!;:":
                w["word"] += tail


def wrap(text):
    """At most two lines, as even as possible. None if it cannot fit."""
    if len(text) <= LINE:
        return text
    parts = text.split()
    options = []
    for i in range(1, len(parts)):
        a, b = " ".join(parts[:i]), " ".join(parts[i:])
        if len(a) <= LINE and len(b) <= LINE:
            score = abs(len(a) - len(b))
            if a[-1] in ".,?!;:":
                score -= 10
            if parts[i].lower() in ("and", "but", "or", "because", "so"):
                score -= 6
            options.append((score, a + "\n" + b))
    return min(options)[1] if options else None


def cost(seg, nxt):
    text = " ".join(w["word"] for w in seg)
    dur = seg[-1]["end"] - seg[0]["start"]
    if len(seg) > 1 and (wrap(text) is None or dur > MAX_DUR):
        return float("inf")
    c = ((len(text) - 55) / 20) ** 2
    if len(seg) < 3:
        c += 5
    shown = max(dur, MIN_DUR)
    if nxt:
        gap = max(0, nxt["start"] - seg[-1]["end"])
        shown = max(dur, min(MIN_DUR, dur + gap))
        c -= min(gap, 1.0) * 6
        last = text[-1]
        if last in ".?!":
            c -= 3
            if gap >= 0.3:
                c -= 3          # pause and sentence end together
        elif last in ",;:":
            c -= 1
    c += max(0, len(text) / max(shown, 0.1) - MAX_CPS) * 0.5
    for a, b in zip(seg, seg[1:]):
        c += max(0, b["start"] - a["end"] - 0.3) * 8
        if a["word"][-1] in ".?!":
            c += 2              # sentence end hidden inside a subtitle
    return c


def split_block(words):
    n = len(words)
    best = [(0, 0)] + [(float("inf"), 0)] * n
    for i in range(1, n + 1):
        for j in range(i - 1, max(-1, i - 31), -1):
            c = best[j][0] + cost(words[j:i], words[i] if i < n else None)
            if c < best[i][0]:
                best[i] = (c, j)
    segs, i = [], n
    while i > 0:
        j = best[i][1]
        segs.append(words[j:i])
        i = j
    return segs[::-1]


def segment(words):
    segs, start = [], 0
    for i in range(1, len(words) + 1):
        if i == len(words) or words[i]["start"] - words[i - 1]["end"] > LONG_PAUSE:
            segs += split_block(words[start:i])
            start = i
    return segs


def stamp(t):
    ms = round(t * 1000)
    h, ms = divmod(ms, 3600000)
    m, ms = divmod(ms, 60000)
    s, ms = divmod(ms, 1000)
    return f"{h:02}:{m:02}:{s:02},{ms:03}"


def to_srt(segs):
    out = []
    for n, seg in enumerate(segs):
        start, end = seg[0]["start"], seg[-1]["end"]
        end_min = max(end, start + MIN_DUR)
        if n + 1 < len(segs):
            end_min = min(end_min, max(end, segs[n + 1][0]["start"]))
        text = " ".join(w["word"] for w in seg)
        out.append(f"{n + 1}\n{stamp(start)} --> {stamp(end_min)}\n{wrap(text) or text}\n")
    return "\n".join(out)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("audio")
    p.add_argument("--model", required=True, help="Vosk model folder")
    p.add_argument("--punct", help="recasepunc model folder (optional)")
    p.add_argument("-o", "--output")
    a = p.parse_args()
    words = transcribe(a.audio, a.model)
    if not words:
        sys.exit("No speech recognised")
    if a.punct:
        punctuate(words, a.punct)
    path = a.output or os.path.splitext(a.audio)[0] + ".srt"
    with open(path, "w", encoding="utf-8") as f:
        f.write(to_srt(segment(words)))
    print("Saved", path)


if __name__ == "__main__":
    main()
