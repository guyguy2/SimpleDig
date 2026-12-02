#!/usr/bin/env python3
"""
Deterministic 22050 Hz 16-bit mono PCM WAV synthesizer for Simple Dig.
- 21 SFX in app/src/main/assets/sfx/ peak-normalized to -0.7 dB.
- 3 BGM / stinger tracks in app/src/main/assets/music/ peak-normalized to -6.0 dB.
"""

from __future__ import annotations

import os
import wave
import numpy as np
from scipy import signal

SR = 22050
SFX_PEAK = 10.0 ** (-0.7 / 20.0)   # ~0.9226 (-0.7 dB)
BGM_PEAK = 10.0 ** (-6.0 / 20.0)   # ~0.5012 (-6.0 dB)

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SFX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sfx")
MUSIC_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "music")


def t_axis(dur_sec: float) -> np.ndarray:
    n = int(round(dur_sec * SR))
    return np.arange(n, dtype=np.float64) / SR


def bandpass(x: np.ndarray, lo_hz: float, hi_hz: float, order: int = 3) -> np.ndarray:
    nyq = 0.5 * SR
    lo = max(20.0, min(lo_hz, nyq - 150.0)) / nyq
    hi = max(lo + 0.005, min(hi_hz, nyq - 50.0) / nyq)
    sos = signal.butter(order, [lo, hi], btype="bandpass", output="sos")
    return signal.sosfilt(sos, x)


def lowpass(x: np.ndarray, cutoff_hz: float, order: int = 3) -> np.ndarray:
    nyq = 0.5 * SR
    c = max(20.0, min(cutoff_hz, nyq - 50.0)) / nyq
    sos = signal.butter(order, c, btype="lowpass", output="sos")
    return signal.sosfilt(sos, x)


def highpass(x: np.ndarray, cutoff_hz: float, order: int = 3) -> np.ndarray:
    nyq = 0.5 * SR
    c = max(20.0, min(cutoff_hz, nyq - 50.0)) / nyq
    sos = signal.butter(order, c, btype="highpass", output="sos")
    return signal.sosfilt(sos, x)


def sine_sweep(f_start: float, f_end: float, dur_sec: float, exp_curve: bool = True) -> np.ndarray:
    t = t_axis(dur_sec)
    u = t / max(dur_sec, 1e-6)
    freq = f_start * ((f_end / f_start) ** u) if exp_curve else (f_start + (f_end - f_start) * u)
    phase = 2.0 * np.pi * np.cumsum(freq) / SR
    return np.sin(phase)


def pulse_wave(freq: float, dur_sec: float, duty: float = 0.25) -> np.ndarray:
    t = t_axis(dur_sec)
    phase = (t * freq) % 1.0
    return np.where(phase < duty, 1.0, -1.0)


def triangle_wave(freq: float, dur_sec: float) -> np.ndarray:
    t = t_axis(dur_sec)
    return 2.0 * np.abs(2.0 * ((t * freq) % 1.0) - 1.0) - 1.0


def adsr_env(n: int, attack_s: float = 0.004, decay_s: float = 0.05, sustain: float = 0.5, release_s: float = 0.03) -> np.ndarray:
    env = np.ones(n, dtype=np.float64) * sustain
    a_n = min(n, max(1, int(round(attack_s * SR))))
    d_n = min(max(0, n - a_n), int(round(decay_s * SR)))
    r_n = min(n, max(1, int(round(release_s * SR))))
    env[:a_n] = np.linspace(0.0, 1.0, a_n)
    if d_n > 0:
        env[a_n : a_n + d_n] = np.linspace(1.0, sustain, d_n)
    env[-r_n:] *= np.linspace(1.0, 0.0, r_n)
    return env


def place(buf: np.ndarray, src: np.ndarray, start_sec: float, gain: float = 1.0) -> None:
    idx = int(round(start_sec * SR))
    if idx >= len(buf) or idx + len(src) <= 0:
        return
    src_start = max(0, -idx)
    dst_start = max(0, idx)
    count = min(len(src) - src_start, len(buf) - dst_start)
    if count > 0:
        buf[dst_start : dst_start + count] += gain * src[src_start : src_start + count]


def write_wav(path: str, samples: np.ndarray, target_peak: float) -> None:
    x = samples.astype(np.float64)
    x -= np.mean(x)
    fade = min(64, len(x) // 4)
    if fade > 1:
        x[:fade] *= np.linspace(0.0, 1.0, fade)
        x[-fade:] *= np.linspace(1.0, 0.0, fade)
    peak = float(np.max(np.abs(x)))
    if peak > 1e-9:
        x = x * (target_peak / peak)
    pcm = np.clip(np.round(x * 32767.0), -32768, 32767).astype(np.int16)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(pcm.tobytes())


def make_emerald_note(freq_hz: float) -> np.ndarray:
    dur = 0.16
    t = t_axis(dur)
    env = np.exp(-t / 0.048)
    tone = (
        0.70 * np.sin(2.0 * np.pi * freq_hz * t)
        + 0.25 * np.sin(2.0 * np.pi * (freq_hz * 2.0) * t) * np.exp(-t / 0.025)
        + 0.12 * np.sin(2.0 * np.pi * (freq_hz * 3.0) * t) * np.exp(-t / 0.015)
    )
    return tone * env


def make_sfx(rng: np.random.Generator) -> dict[str, np.ndarray]:
    out: dict[str, np.ndarray] = {}

    # 1..8: Ascending C5 major scale emerald chimes
    c_major = [523.25, 587.33, 659.25, 698.46, 783.99, 880.00, 987.77, 1046.50]
    for i, hz in enumerate(c_major, start=1):
        out[f"emerald_{i}"] = make_emerald_note(hz)

    # 9: octave_bonus
    buf = np.zeros(int(0.45 * SR), dtype=np.float64)
    for idx, hz in enumerate([523.25, 659.25, 783.99, 1046.50, 1318.51]):
        note = make_emerald_note(hz)
        place(buf, note, idx * 0.055, 0.85)
    out["octave_bonus"] = buf

    # 10: gold_pickup
    buf = np.zeros(int(0.30 * SR), dtype=np.float64)
    for idx, hz in enumerate([1174.66, 1567.98, 2093.00]):
        t = t_axis(0.14)
        ring = (np.sin(2 * np.pi * hz * t) + 0.4 * np.sin(2 * np.pi * hz * 1.5 * t)) * np.exp(-t / 0.045)
        place(buf, ring, idx * 0.045, 0.9)
    out["gold_pickup"] = buf

    # 11: bag_wobble
    t = t_axis(0.12)
    wob = (np.sin(2 * np.pi * 165.0 * t) + 0.5 * pulse_wave(220.0, 0.12, 0.2)) * np.exp(-t / 0.032)
    out["bag_wobble"] = lowpass(wob, 900.0)

    # 12: bag_fall
    t = t_axis(0.24)
    out["bag_fall"] = sine_sweep(760.0, 210.0, 0.24, exp_curve=True) * adsr_env(len(t), 0.005, 0.05, 0.7, 0.06)

    # 13: bag_break
    t = t_axis(0.28)
    thud = sine_sweep(170.0, 48.0, 0.16) * np.exp(-t[: int(0.16 * SR)] / 0.045)
    clatter = bandpass(rng.normal(0.0, 1.0, len(t)), 900.0, 4200.0) * np.exp(-t / 0.06)
    buf = np.zeros_like(t)
    place(buf, thud, 0.0, 1.0)
    place(buf, clatter, 0.015, 0.75)
    place(buf, make_emerald_note(1568.0), 0.04, 0.55)
    out["bag_break"] = buf

    # 14: fire_shoot
    t = t_axis(0.16)
    sw = sine_sweep(980.0, 210.0, 0.16, exp_curve=True)
    sq = np.sign(sw) * 0.45 + sw * 0.55
    out["fire_shoot"] = lowpass(sq, 3200.0) * np.exp(-t / 0.055)

    # 15: fire_explode
    t = t_axis(0.22)
    boom = sine_sweep(240.0, 55.0, 0.18) * np.exp(-t[: int(0.18 * SR)] / 0.05)
    noise = bandpass(rng.normal(0.0, 1.0, len(t)), 280.0, 2800.0) * np.exp(-t / 0.065)
    buf = noise * 0.85
    place(buf, boom, 0.0, 0.7)
    out["fire_explode"] = buf

    # 16: enemy_kill
    t = t_axis(0.26)
    zap = np.sign(sine_sweep(720.0, 130.0, 0.26)) * 0.5 + sine_sweep(720.0, 130.0, 0.26) * 0.5
    out["enemy_kill"] = lowpass(zap, 2600.0) * np.exp(-t / 0.085)

    # 17: enemy_eat_bonus
    t = t_axis(0.24)
    gulp = sine_sweep(310.0, 1140.0, 0.24, exp_curve=True)
    out["enemy_eat_bonus"] = (gulp + 0.3 * np.sin(2 * np.pi * 660.0 * t)) * adsr_env(len(t), 0.005, 0.06, 0.8, 0.05)

    # 18: bonus_pickup
    buf = np.zeros(int(0.42 * SR), dtype=np.float64)
    for idx, hz in enumerate([523.25, 659.25, 783.99, 1046.50, 1318.51, 1567.98]):
        note = (0.65 * pulse_wave(hz, 0.09, 0.25) + 0.35 * np.sin(2 * np.pi * hz * t_axis(0.09)))
        note = lowpass(note, 3800.0) * adsr_env(len(note), 0.003, 0.02, 0.6, 0.03)
        place(buf, note, idx * 0.052, 0.85)
    out["bonus_pickup"] = buf

    # 19: stage_clear
    buf = np.zeros(int(0.68 * SR), dtype=np.float64)
    fanfare = [(523.25, 0.00, 0.10), (659.25, 0.09, 0.10), (783.99, 0.18, 0.10),
               (1046.50, 0.27, 0.12), (783.99, 0.39, 0.10), (1046.50, 0.49, 0.22)]
    for hz, start, dur in fanfare:
        n_s = int(round(dur * SR))
        w = (0.6 * pulse_wave(hz, dur, 0.25) + 0.4 * triangle_wave(hz, dur))
        w = lowpass(w, 4200.0) * adsr_env(n_s, 0.004, 0.03, 0.7, 0.04)
        place(buf, w, start, 0.85)
    out["stage_clear"] = buf

    # 20: player_die
    t = t_axis(0.36)
    crunch = bandpass(rng.normal(0.0, 1.0, len(t)), 200.0, 1900.0) * np.exp(-t / 0.11)
    drop = sine_sweep(420.0, 72.0, 0.34, exp_curve=True) * np.exp(-t[: int(0.34 * SR)] / 0.14)
    buf = crunch * 0.65
    place(buf, drop, 0.0, 0.9)
    out["player_die"] = buf

    # 21: ui_click
    t = t_axis(0.05)
    out["ui_click"] = sine_sweep(1150.0, 580.0, 0.05) * np.exp(-t / 0.014)

    return out


def midi_to_hz(midi: int) -> float:
    return 440.0 * (2.0 ** ((midi - 69) / 12.0))


def render_sequence(
    step_sec: float,
    lead_notes: list[int | None],
    bass_notes: list[int | None],
    rng: np.random.Generator,
    lead_duty: float = 0.25,
    drums: bool = True,
) -> np.ndarray:
    total_steps = max(len(lead_notes), len(bass_notes))
    total_samples = int(round(total_steps * step_sec * SR))
    buf = np.zeros(total_samples, dtype=np.float64)

    for i, m in enumerate(lead_notes):
        if m is None:
            continue
        dur = step_sec * 0.78
        n_s = int(round(dur * SR))
        w = lowpass(pulse_wave(midi_to_hz(m), dur, lead_duty), 4400.0) * adsr_env(n_s, 0.003, 0.03, 0.65, 0.025)
        place(buf, w, i * step_sec, 0.60)

    for i, m in enumerate(bass_notes):
        if m is None:
            continue
        dur = step_sec * 0.88
        n_s = int(round(dur * SR))
        w = lowpass(triangle_wave(midi_to_hz(m), dur), 1400.0) * adsr_env(n_s, 0.004, 0.04, 0.75, 0.025)
        place(buf, w, i * step_sec, 0.52)

    if drums:
        for i in range(total_steps):
            if i % 4 == 0:
                d = 0.07
                kick = sine_sweep(150.0, 48.0, d) * np.exp(-t_axis(d) / 0.022)
                place(buf, kick, i * step_sec, 0.45)
            elif i % 4 == 2:
                td = t_axis(0.055)
                snare = bandpass(rng.normal(0.0, 1.0, len(td)), 1200.0, 5200.0) * np.exp(-td / 0.016)
                place(buf, snare, i * step_sec, 0.26)
            elif i % 2 == 1:
                td = t_axis(0.025)
                hat = highpass(rng.normal(0.0, 1.0, len(td)), 4200.0) * np.exp(-td / 0.008)
                place(buf, hat, i * step_sec, 0.14)

    return buf


def make_music(rng: np.random.Generator) -> dict[str, np.ndarray]:
    # 1. mine_theme.wav: 100% original bouncy staccato 16-bit arcade melody in C minor / Dorian
    # 16th-note step at 138 BPM = 0.1087s -> 64 steps (~6.96s) repeated x2 (~13.9s)
    lead_phrase = [
        72, 74, 75, 72, 79, None, 77, None,
        75, 74, 72, 74, 75, None, 72, None,
        72, 74, 75, 77, 79, 82, 79, 77,
        75, 74, 72, 70, 72, None, 79, None,
        84, 82, 79, 77, 75, 77, 79, None,
        80, 79, 77, 75, 74, 75, 74, 70,
        72, 75, 79, 75, 77, 75, 74, 72,
        70, 72, 74, 75, 72, None, None, None,
    ]
    bass_phrase = [
        48, None, 60, None, 48, None, 60, None,
        46, None, 58, None, 46, None, 58, None,
        44, None, 56, None, 44, None, 56, None,
        43, None, 55, None, 48, None, 55, None,
        48, None, 60, None, 48, None, 60, None,
        44, None, 56, None, 46, None, 58, None,
        48, None, 55, None, 46, None, 53, None,
        43, None, 55, None, 48, None, 55, None,
    ]
    mine_theme = render_sequence(
        step_sec=60.0 / 138.0 / 4.0,
        lead_notes=lead_phrase * 2,
        bass_notes=bass_phrase * 2,
        rng=rng,
        lead_duty=0.25,
        drums=True,
    )

    # 2. bonus_chase.wav: Rossini's public-domain William Tell Overture Galop (1829) in E major
    # 16th-note step at 164 BPM
    wt_lead = [
        64, 64, 64, None, 64, 64, 64, None,
        64, 68, 71, None, 64, 68, 71, None,
        69, 68, 66, None, 64, 66, 68, None,
        64, None, 59, None, 64, None, None, None,
        64, 64, 64, None, 64, 64, 64, None,
        64, 68, 71, None, 73, 71, 69, 68,
        66, 68, 69, 71, 68, 66, 64, 63,
        64, None, 76, None, 64, None, None, None,
    ]
    wt_bass = [
        40, None, 52, None, 40, None, 52, None,
        40, None, 52, None, 40, None, 52, None,
        45, None, 57, None, 47, None, 59, None,
        40, None, 47, None, 40, None, None, None,
        40, None, 52, None, 40, None, 52, None,
        40, None, 52, None, 45, None, 57, None,
        47, None, 59, None, 47, None, 59, None,
        40, None, 52, None, 40, None, None, None,
    ]
    bonus_chase = render_sequence(
        step_sec=60.0 / 164.0 / 4.0,
        lead_notes=wt_lead * 2,
        bass_notes=wt_bass * 2,
        rng=rng,
        lead_duty=0.50,
        drums=True,
    )

    # 3. death_dirge.wav: Chopin's public-domain Funeral March (1837) opening motif in Bb minor
    # Eighth-note grid at 76 BPM (~3.2s stinger)
    dirge_lead = [
        58, None, 58, None, 58, 58, 58, None,
        61, None, 60, 60, 58, 58, 57, 58,
    ]
    dirge_bass = [
        46, None, 53, None, 46, None, 53, None,
        46, None, 53, None, 46, None, 41, None,
    ]
    death_dirge = render_sequence(
        step_sec=60.0 / 76.0 / 2.0,
        lead_notes=dirge_lead,
        bass_notes=dirge_bass,
        rng=rng,
        lead_duty=0.35,
        drums=False,
    )

    return {
        "mine_theme": mine_theme,
        "bonus_chase": bonus_chase,
        "death_dirge": death_dirge,
    }


def main() -> None:
    rng = np.random.default_rng(1983)
    sfx_map = make_sfx(rng)
    for name, samples in sfx_map.items():
        path = os.path.join(SFX_DIR, f"{name}.wav")
        write_wav(path, samples, SFX_PEAK)
        print(f"SFX {name}.wav: {len(samples) / SR:.2f}s")

    bgm_map = make_music(rng)
    for name, samples in bgm_map.items():
        path = os.path.join(MUSIC_DIR, f"{name}.wav")
        write_wav(path, samples, BGM_PEAK)
        print(f"BGM {name}.wav: {len(samples) / SR:.2f}s")


if __name__ == "__main__":
    main()
