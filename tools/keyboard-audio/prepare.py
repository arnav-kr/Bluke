"""Regenerate low-latency keyboard samples from the original mono 44.1 kHz assets with FFmpeg."""
from array import array
from pathlib import Path
import subprocess
import sys
import wave

source = Path(__file__).resolve().parent / "source"
dest = source.parents[2] / "app/src/main/assets/audio"
for path in sorted(source.rglob("*.mp3")):
    target = (dest / path.relative_to(source)).with_suffix(".wav")
    target.parent.mkdir(parents=True, exist_ok=True)
    raw = subprocess.check_output([
        "ffmpeg", "-v", "error", "-i", str(path), "-ar", "44100", "-ac", "1", "-f", "s16le", "-"
    ])
    samples = array("h", raw)
    if sys.byteorder != "little":
        samples.byteswap()
    # Preserve 1 ms before the first attack above -50 dBFS, including the zero crossing.
    onset = next(i for i, sample in enumerate(samples) if abs(sample) >= 104)
    start = max(0, onset - 44)
    while start and samples[start] * samples[start - 1] > 0 and start > onset - 88:
        start -= 1
    with wave.open(str(target), "wb") as clip:
        clip.setparams((1, 2, 44100, 0, "NONE", ""))
        clip.writeframes(raw[start * 2:])
