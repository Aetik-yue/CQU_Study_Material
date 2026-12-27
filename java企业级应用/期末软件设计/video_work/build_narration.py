# -*- coding: utf-8 -*-
"""把分段配音按采样点精确拼成 narration.wav，并输出 timeline.json。"""
import json
import pathlib
import wave

BASE = pathlib.Path(__file__).resolve().parent
AUDIO = BASE / "audio"
SR, BYTES = 44100, 4

LEAD_IN = 1.0
TAIL_OUT = 1.5


def read_wav(path):
    with wave.open(str(path), "rb") as w:
        assert w.getframerate() == SR, f"{path} 采样率 {w.getframerate()}"
        assert w.getnchannels() == 2, f"{path} 声道 {w.getnchannels()}"
        assert w.getsampwidth() == 2, f"{path} 位深 {w.getsampwidth()}"
        return w.readframes(w.getnframes())


def sil(sec):
    return b"\x00" * int(round(sec * SR)) * BYTES


def main():
    segs = json.loads((BASE / "segments.json").read_text(encoding="utf-8"))["segments"]
    chunks, timeline = [], []
    t = 0

    chunks.append(sil(LEAD_IN))
    t += int(round(LEAD_IN * SR))

    for s in segs:
        data = read_wav(AUDIO / f"seg{s['seg']:02d}.wav")
        n = len(data) // BYTES
        start = t / SR
        chunks.append(data)
        t += n
        end = t / SR
        timeline.append({
            "seg": s["seg"], "name": s["name"], "shot": s["shot"],
            "start": round(start, 3), "end": round(end, 3),
            "duration": round(end - start, 3), "display": s["spoken"],
        })
        if s.get("gap", 0) > 0:
            chunks.append(sil(s["gap"]))
            t += int(round(s["gap"] * SR))

    chunks.append(sil(TAIL_OUT))
    t += int(round(TAIL_OUT * SR))

    out = BASE / "narration.wav"
    with wave.open(str(out), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        for c in chunks:
            w.writeframes(c)

    total = t / SR
    (BASE / "timeline.json").write_text(
        json.dumps({"total": round(total, 3), "segments": timeline},
                   ensure_ascii=False, indent=2), encoding="utf-8")

    print(f"拼接完成 {total:.3f} 秒 = {total/60:.2f} 分钟")
    for x in timeline:
        print(f"  seg{x['seg']:02d} {x['name']:<10} {x['start']:8.3f} -> {x['end']:8.3f}  ({x['duration']:6.3f}s)  {x['shot']}")


if __name__ == "__main__":
    main()
