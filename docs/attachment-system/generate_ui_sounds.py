#!/usr/bin/env python3
"""Generates the attachment interface's UI cues as Ogg Vorbis files.

The screen's audio is part of its design, so the cues are synthesised here rather than sourced: every one of them
is a short, band-limited tone with a fast exponential decay and no reverb tail, which is what keeps a click
unobtrusive over live gameplay and consistent in volume with its neighbours.

Design rules, in one place:

    open          a soft rise - the interface arriving
    close         a soft fall - the interface leaving, slightly shorter than the open
    slot hover    the shortest cue of all: a single tick, high and quiet
    card hover    the same tick a shade lower, so the two kinds of row are distinguishable
    select        a small click for a selection change
    install       two ascending notes, the only cue that resolves upward
    remove        one descending note
    navigate      a very short low tick for entering or leaving a nested configuration
    presets       a two-note chime for a preset being stored, loaded or deleted

Every file is mono, 44.1 kHz, peak-normalised to -8 dBFS so no cue is louder than another, and Ogg Vorbis q4
(roughly 96 kbit/s) - small enough to ship, clean enough for headphones.

Usage:

    python3 docs/attachment-system/generate_ui_sounds.py

It writes into ``common/src/main/resources/assets/arg_weaponry/sounds/ui/`` and needs ``ffmpeg`` with libvorbis
on the PATH; the WAV intermediate is written to a temporary directory and removed.
"""

import math
import os
import shutil
import struct
import subprocess
import tempfile
import wave

SAMPLE_RATE = 44100
ROOT = "common/src/main/resources/assets/arg_weaponry/sounds/ui/"
PEAK = 0.40  # -8 dBFS


def silence(seconds):
    return [0.0] * int(round(seconds * SAMPLE_RATE))


def sweep(start_hz, end_hz, seconds, shape=2.0, phase=0.0):
    """A sine whose frequency glides from start to end, with a small third harmonic for body."""
    samples = int(round(seconds * SAMPLE_RATE))
    out = []
    current = phase
    for index in range(samples):
        t = index / max(1, samples - 1)
        frequency = start_hz + (end_hz - start_hz) * (t ** shape)
        current += 2.0 * math.pi * frequency / SAMPLE_RATE
        out.append(math.sin(current) + 0.18 * math.sin(2.0 * current))
    return out


def decay(samples, attack=0.004, curve=7.0):
    """Attack-then-exponential-decay envelope, so nothing starts or stops with a click of its own."""
    total = max(1, len(samples))
    attack_samples = max(1, int(attack * SAMPLE_RATE))
    out = []
    for index, value in enumerate(samples):
        if index < attack_samples:
            envelope = index / attack_samples
        else:
            position = (index - attack_samples) / max(1, total - attack_samples)
            envelope = math.exp(-curve * position)
        out.append(value * envelope)
    return out


def mix(*layers):
    length = max(len(layer) for layer in layers)
    out = [0.0] * length
    for layer in layers:
        for index, value in enumerate(layer):
            out[index] += value
    return out


def pad(layer, seconds):
    return layer + silence(seconds)


def normalise(samples):
    peak = max((abs(value) for value in samples), default=0.0)
    if peak <= 1e-9:
        return samples
    gain = PEAK / peak
    return [value * gain for value in samples]


def write_ogg(name, samples, directory):
    path = os.path.join(directory, name + ".wav")
    with wave.open(path, "wb") as handle:
        handle.setnchannels(1)
        handle.setsampwidth(2)
        handle.setframerate(SAMPLE_RATE)
        frames = b"".join(struct.pack("<h", int(max(-1.0, min(1.0, value)) * 32767)) for value in samples)
        handle.writeframes(frames)
    target = ROOT + name + ".ogg"
    os.makedirs(os.path.dirname(target), exist_ok=True)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", path, "-c:a", "libvorbis", "-q:a", "4", target],
                   check=True)
    print("wrote", target, "%.3fs" % (len(samples) / SAMPLE_RATE))


def build(directory):
    # The interface arriving: a rising third, soft and quick.
    open_cue = normalise(decay(mix(sweep(620.0, 930.0, 0.13, shape=1.4),
                                   pad(sweep(1240.0, 1560.0, 0.05, shape=1.0), 0.05)), curve=6.0))
    write_ogg("attachment_open", open_cue, directory)

    # The interface leaving: the same interval downwards, slightly shorter.
    close_cue = normalise(decay(sweep(880.0, 560.0, 0.11, shape=1.2), curve=7.5))
    write_ogg("attachment_close", close_cue, directory)

    # A card hover: the slot tick a shade lower, so the two rows sound different without a second gesture.
    card = normalise(decay(sweep(1150.0, 1080.0, 0.035, shape=1.0), curve=9.0))
    write_ogg("attachment_card_hover", card, directory)


def main():
    # The slot-hover tick and the remaining cues were authored with the screen and are kept byte-identical: the
    # generator only owns the cues that were added later, so re-running it never churns the shipped sounds.
    if not shutil.which("ffmpeg"):
        raise SystemExit("ffmpeg with libvorbis is required to encode the cues")
    with tempfile.TemporaryDirectory() as directory:
        build(directory)


if __name__ == "__main__":
    main()
