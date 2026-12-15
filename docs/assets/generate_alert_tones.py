"""Rebuild Zaman's two original alert tones in the supplied output directory."""

import argparse
import math
import pathlib
import struct
import wave

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("out_dir", type=pathlib.Path)
raw_dir = parser.parse_args().out_dir
raw_dir.mkdir(parents=True, exist_ok=True)


def write_wav(path: pathlib.Path, samples: list[float], sample_rate: int = 22050):
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)
        frames = bytearray()
        for s in samples:
            clamped = max(-1.0, min(1.0, s))
            frames.extend(struct.pack("<h", int(clamped * 32767)))
        wf.writeframes(bytes(frames))

# Synthesize gentle two-note harmonic chime (C5 -> G5, ~0.65s, ~28KB)
sr = 22050
chime_samples = []
n_chime = int(sr * 0.65)
for i in range(n_chime):
    t = i / sr
    # Note 1: C5 (523.25 Hz) starting at 0.0s
    env1 = math.exp(-t * 6.5) * min(1.0, t / 0.012)
    s1 = (0.55 * math.sin(2 * math.pi * 523.25 * t) + 0.20 * math.sin(2 * math.pi * 1046.5 * t)) * env1
    # Note 2: G5 (783.99 Hz) starting at 0.14s
    t2 = t - 0.14
    s2 = 0.0
    if t2 >= 0.0:
        env2 = math.exp(-t2 * 5.5) * min(1.0, t2 / 0.012)
        s2 = (0.50 * math.sin(2 * math.pi * 783.99 * t2) + 0.15 * math.sin(2 * math.pi * 1567.98 * t2)) * env2
    chime_samples.append(0.75 * (s1 + s2))
write_wav(raw_dir / "chime_gentle.wav", chime_samples, sr)

# Synthesize soft resonant bell (A5 880 Hz with warm overtone, ~0.60s, ~26KB)
bell_samples = []
n_bell = int(sr * 0.60)
for i in range(n_bell):
    t = i / sr
    attack = min(1.0, t / 0.008)
    env_fund = math.exp(-t * 5.2) * attack
    env_over = math.exp(-t * 11.0) * attack
    s = (
        0.60 * math.sin(2 * math.pi * 880.0 * t) * env_fund
        + 0.22 * math.sin(2 * math.pi * 1760.0 * t) * env_over
        + 0.10 * math.sin(2 * math.pi * 2637.0 * t) * env_over
    )
    bell_samples.append(0.80 * s)
write_wav(raw_dir / "bell_soft.wav", bell_samples, sr)
