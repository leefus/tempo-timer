#!/usr/bin/env bash
# Installs a recording (e.g. you saying "Hajime!") as the voice option for the Work-start sound.
#   tools/install_start_sound.sh path/to/go.mp3 [output_dir]
# Trims leading/trailing silence so the word lands on the beat, normalises loudness,
# and refuses recordings that are silent or too long.
set -euo pipefail
in="$1"; out="${2:-app/src/main/res/raw}"
peak=$(ffmpeg -hide_banner -i "$in" -af volumedetect -f null - 2>&1 | sed -n 's/.*max_volume: \(-\?[0-9.]*\) dB/\1/p')
if [ -z "$peak" ] || awk "BEGIN{exit !($peak < -40)}"; then
  echo "ERROR: '$in' is silent or nearly silent (peak ${peak:-?} dB). Re-record and play it back first." >&2
  exit 1
fi
tmp=$(mktemp -d)
# Trim: start at -50 dB so soft consonants ("H" of "Hajime") survive, end at -55 dB so the
# word's tail decays naturally. Room noise is usually well below these.
ffmpeg -v error -y -i "$in" -ac 1 -ar 44100 \
  -af "silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.03,areverse,silenceremove=start_periods=1:start_threshold=-55dB:start_silence=0.06,areverse" \
  "$tmp/trim.wav"
# Peak-normalise to -1 dB (loudness filters misbehave on sub-second clips) + 10 ms fades vs clicks.
tpeak=$(ffmpeg -hide_banner -i "$tmp/trim.wav" -af volumedetect -f null - 2>&1 | sed -n 's/.*max_volume: \(-\?[0-9.]*\) dB/\1/p')
gain=$(awk "BEGIN{print -1 - ($tpeak)}")
tlen=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$tmp/trim.wav")
ffmpeg -v error -y -i "$tmp/trim.wav" \
  -af "volume=${gain}dB,afade=t=in:d=0.01,afade=t=out:st=$(awk "BEGIN{print $tlen-0.01}"):d=0.01" \
  "$tmp/work_start_voice.wav"
len=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$tmp/work_start_voice.wav")
if awk "BEGIN{exit !($len > 2.0)}"; then
  echo "ERROR: after trimming the clip is ${len}s; keep it under 2s (just the word)." >&2; exit 1
fi
rm -f "$out"/work_start_voice.*
mv "$tmp/work_start_voice.wav" "$out/work_start_voice.wav"
echo "Installed $out/work_start_voice.wav (${len}s, from peak ${peak} dB)"
