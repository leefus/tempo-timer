"""Generates the bundled cue sounds (original, synthesized):
  work_start.wav  rising two-note chirp  (placeholder until a recorded "Go" replaces it)
  work_stop.wav   falling two-note tone  (end of a Work interval)
Run: python3 tools/make_tones.py
"""
import math, struct, wave, sys

RATE = 44100

def note(freq, ms, vol=0.8):
    n = int(RATE * ms / 1000)
    out = []
    for i in range(n):
        t = i / RATE
        # short attack/release envelope to avoid clicks
        env = min(1.0, i / (0.005 * RATE), (n - i) / (0.02 * RATE))
        s = math.sin(2 * math.pi * freq * t) + 0.25 * math.sin(4 * math.pi * freq * t)
        out.append(vol * env * s / 1.25)
    return out

def silence(ms):
    return [0.0] * int(RATE * ms / 1000)

PEAK = 10 ** (-1 / 20)  # -1 dBFS: as loud as possible without clipping, same as the recorded clips

def write(path, samples):
    top = max(abs(s) for s in samples)
    samples = [s * PEAK / top for s in samples]
    with wave.open(path, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, s)) * 32767)) for s in samples))

args = [a for a in sys.argv[1:] if not a.startswith("--")]
out = args[0] if args else "app/src/main/res/raw"
# work_start.wav is the recorded "Hajime" (tools/install_start_sound.sh); pass --chirp to regenerate the tone.
if "--chirp" in sys.argv:
    write(f"{out}/work_start.wav", note(784, 120) + silence(30) + note(1175, 220))   # G5 -> D6, up
write(f"{out}/work_stop.wav", note(880, 160) + silence(40) + note(440, 380))     # A5 -> A4, down

# Tempo (per-rep) cues: short, so they fit even 1-second parts.
def quiet(samples, level):  # peak level relative to the -1 dBFS cue sounds
    return [s * level for s in samples]

write(f"{out}/rep_up.wav", note(1319, 110))                          # E6, high: start lifting
write(f"{out}/rep_down.wav", note(330, 140))                         # E4, low: start lowering
# hold: soft woodblock-like click (fast decay), written quieter than the other cues
click = [math.sin(2 * math.pi * 1800 * i / RATE) * math.exp(-i / (0.004 * RATE)) for i in range(int(RATE * 0.03))]
with wave.open(f"{out}/rep_hold.wav", "wb") as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
    peak = 10 ** (-9 / 20)  # -9 dBFS: noticeably softer than up/down
    top = max(abs(x) for x in click)
    w.writeframes(b"".join(struct.pack("<h", int(x * peak / top * 32767)) for x in click))
print("ok")
