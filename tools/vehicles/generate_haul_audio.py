"""Generate original mono sound effects and a loop for the freight tractors."""
from array import array
from math import exp, sin, tau
from pathlib import Path
from random import Random
import subprocess
import tempfile
import wave

DEST = Path(__file__).resolve().parents[2] / "src/main/resources/assets/create_roads/sounds/vehicle"
RATE = 24000
rng = Random(725)


def output(name, duration, sample):
    pcm = array("h", (round(32767 * max(-1, min(1, sample(i / RATE)))) for i in range(round(duration * RATE))))
    with tempfile.TemporaryDirectory() as directory:
        source = Path(directory) / "sound.wav"
        with wave.open(str(source), "wb") as wav:
            wav.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
            wav.writeframes(pcm.tobytes())
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(source), "-c:a", "libvorbis",
                        "-q:a", "5", str(DEST / f"semi_{name}.ogg")], check=True)


def diesel(t):
    pulse = (1 + sin(tau * 27 * t)) / 2
    engine = sin(tau * 54 * t) + .38*sin(tau*81*t) + .22*sin(tau*135*t) + .16*sin(tau*216*t)
    return .34 * (.65 + .35*pulse) * engine + .025*sin(tau*297*t)


def horn(t):
    breath = min(1, t / .05) * max(0, min(1, (.75 - t) / .16))
    chord = sum(sin(tau*f*t + .06*sin(29*t)) + .27*sin(tau*f*2*t) for f in (138, 174, 207))
    return .18 * chord * breath


def brake(t):
    decay = min(1, t / .018) * exp(-4.7*t) * max(0, min(1, (.63-t)/.13))
    return decay * (.37*rng.uniform(-1,1) + .06*sin(tau*(780-390*t)*t))

output("diesel", 2, diesel)
output("horn", .75, horn)
output("brake", .63, brake)
