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
print("ok")
