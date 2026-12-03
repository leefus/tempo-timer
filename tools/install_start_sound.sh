#!/usr/bin/env bash
# Installs a short recording (e.g. you saying "Go!" or "Hajime!") as a Work-start sound.
#   tools/install_start_sound.sh path/to/go.mp3 [output_dir] [name]
#   name defaults to work_start_voice (the "Hajime" option); "Go" uses work_start_go.
# Trims leading/trailing silence so the word lands on the beat, peak-normalises, and refuses
# recordings that are silent or too long. The trim thresholds adapt to the recording's
# background noise, so a noisy room doesn't leave hiss (and a late word) at the start.
set -euo pipefail
in="$1"; out="${2:-app/src/main/res/raw}"; name="${3:-work_start_voice}"
peak=$(ffmpeg -hide_banner -i "$in" -af volumedetect -f null - 2>&1 | sed -n 's/.*max_volume: \(-\?[0-9.]*\) dB/\1/p')
if [ -z "$peak" ] || awk "BEGIN{exit !($peak < -40)}"; then
  echo "ERROR: '$in' is silent or nearly silent (peak ${peak:-?} dB). Re-record and play it back first." >&2
  exit 1
fi

# Noise floor = median loudness of 50 ms windows in the first 0.2 s (before the word).
noise=$(ffmpeg -v error -i "$in" -t 0.2 -ac 1 -ar 44100 -f s16le - | python3 -I -c '
import sys, array, math
a = array.array("h", sys.stdin.buffer.read()); w = 2205
v = sorted(20 * math.log10((math.sqrt(sum(x * x for x in a[i:i + w]) / len(a[i:i + w])) or 1e-9) / 32768)
           for i in range(0, max(len(a) - w + 1, 1), w) if len(a[i:i + w]))
print(round(v[len(v) // 2], 1) if v else -90)')
# Start: 10 dB above the noise (never below -50 dB). End: 6 dB above (never below -55 dB).
start_db=$(awk "BEGIN{x=$noise+10; print (x>-50)?x:-50}")
end_db=$(awk "BEGIN{x=$noise+6; print (x>-55)?x:-55}")

tmp=$(mktemp -d)
ffmpeg -v error -y -i "$in" -ac 1 -ar 44100 \
  -af "silenceremove=start_periods=1:start_threshold=${start_db}dB:start_silence=0.02,areverse,silenceremove=start_periods=1:start_threshold=${end_db}dB:start_silence=0.06,areverse" \
  "$tmp/trim.wav"
# Peak-normalise to -1 dB (loudness filters misbehave on sub-second clips) + 10 ms fades vs clicks.
tpeak=$(ffmpeg -hide_banner -i "$tmp/trim.wav" -af volumedetect -f null - 2>&1 | sed -n 's/.*max_volume: \(-\?[0-9.]*\) dB/\1/p')
gain=$(awk "BEGIN{print -1 - ($tpeak)}")
tlen=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$tmp/trim.wav")
ffmpeg -v error -y -i "$tmp/trim.wav" \
  -af "volume=${gain}dB,afade=t=in:d=0.01,afade=t=out:st=$(awk "BEGIN{print $tlen-0.01}"):d=0.01" \
  "$tmp/$name.wav"
len=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$tmp/$name.wav")
if awk "BEGIN{exit !($len > 2.0)}"; then
  echo "ERROR: after trimming the clip is ${len}s; keep it under 2s (just the word)." >&2; exit 1
fi
rm -f "$out/$name".*
mv "$tmp/$name.wav" "$out/$name.wav"
echo "Installed $out/$name.wav (${len}s; noise ${noise} dB -> trim at ${start_db}/${end_db} dB; peak was ${peak} dB)"
