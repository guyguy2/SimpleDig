#!/usr/bin/env python3
"""
Deterministic 22050 Hz 16-bit mono PCM WAV synthesizer for Simple Dig.
Cute 1980s Digger-inspired chiptune SFX and BGM:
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


def pulse_sweep(
    f_start: float,
    f_end: float,
    dur_sec: float,
    duty: float = 0.25,
    steps: int = 0,
    exp_curve: bool = True,
) -> np.ndarray:
    t = t_axis(dur_sec)
    u = t / max(dur_sec, 1e-6)
    if steps > 1:
        u = np.floor(u * steps) / float(steps - 1)
        u = np.clip(u, 0.0, 1.0)
    freq = f_start * ((f_end / f_start) ** u) if exp_curve else (f_start + (f_end - f_start) * u)
    phase = np.cumsum(freq / SR) % 1.0
    return np.where(phase < duty, 1.0, -1.0)


def chip_noise(dur_sec: float, step_div: int = 8, rng: np.random.Generator | None = None) -> np.ndarray:
    n = int(round(dur_sec * SR))
    if n <= 0:
        return np.zeros(0, dtype=np.float64)
    if rng is None:
        rng = np.random.default_rng(1983)
    div = max(1, int(step_div))
    m = (n + div - 1) // div
    raw = np.where(rng.random(m) >= 0.5, 1.0, -1.0)
    return np.repeat(raw, div)[:n]


def triangle_wave(freq: float, dur_sec: float) -> np.ndarray:
    t = t_axis(dur_sec)
    return 2.0 * np.abs(2.0 * ((t * freq) % 1.0) - 1.0) - 1.0


def adsr_env(
    n: int,
    attack_s: float = 0.003,
    decay_s: float = 0.04,
    sustain: float = 0.5,
    release_s: float = 0.025,
) -> np.ndarray:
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
    fade = min(48, len(x) // 4)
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
    """Cute crisp 25% pulse chime with a 14ms +12-semitone sparkle grace-chirp."""
    dur = 0.135
    t = t_axis(dur)
    grace_n = min(len(t), int(round(0.014 * SR)))
    freq_arr = np.full(len(t), freq_hz, dtype=np.float64)
    freq_arr[:grace_n] = freq_hz * 2.0  # +12 semitone grace chirp
    phase = np.cumsum(freq_arr / SR) % 1.0
    pulse = np.where(phase < 0.25, 1.0, -1.0)
    tri = 2.0 * np.abs(2.0 * phase - 1.0) - 1.0
    wave_mix = 0.78 * pulse + 0.22 * tri
    env = np.exp(-t / 0.036) * adsr_env(len(t), 0.002, 0.025, 0.55, 0.025)
    return lowpass(wave_mix, 5600.0) * env


def make_sfx(rng: np.random.Generator) -> dict[str, np.ndarray]:
    out: dict[str, np.ndarray] = {}

    # 1..8: Ascending C5..C6 major scale cute 8-bit emerald chimes
    c_major = [523.25, 587.33, 659.25, 698.46, 783.99, 880.00, 987.77, 1046.50]
    for i, hz in enumerate(c_major, start=1):
        out[f"emerald_{i}"] = make_emerald_note(hz)

    # 9: octave_bonus — fast sparkling 8-bit major-9th arpeggio fanfare
    buf = np.zeros(int(0.42 * SR), dtype=np.float64)
    arp = [523.25, 659.25, 783.99, 987.77, 1046.50, 1318.51, 1567.98]
    for idx, hz in enumerate(arp):
        dur = 0.075 if idx < len(arp) - 1 else 0.14
        w = lowpass(pulse_wave(hz, dur, 0.25), 5800.0) * adsr_env(int(round(dur * SR)), 0.002, 0.02, 0.6, 0.025)
        place(buf, w, idx * 0.038, 0.90)
    out["octave_bonus"] = buf

    # 10: gold_pickup — classic 80s double-beep coin pickup (B5 -> E6)
    buf = np.zeros(int(0.28 * SR), dtype=np.float64)
    n1 = lowpass(pulse_wave(987.77, 0.068, 0.25), 5500.0) * adsr_env(int(round(0.068 * SR)), 0.002, 0.015, 0.7, 0.018)
    n2 = (
        0.78 * lowpass(pulse_wave(1318.51, 0.18, 0.25), 6000.0)
        + 0.22 * triangle_wave(2637.02, 0.18)
    ) * np.exp(-t_axis(0.18) / 0.055)
    place(buf, n1, 0.0, 0.88)
    place(buf, n2, 0.064, 0.95)
    out["gold_pickup"] = buf

    # 11: bag_wobble — cute 80s nervous two-tone alternating square warble (330 <-> 262 Hz)
    dur_w = 0.13
    t_w = t_axis(dur_w)
    step_hz = np.where((np.floor(t_w / 0.022).astype(int) % 2) == 0, 330.0, 262.0)
    phase_w = np.cumsum(step_hz / SR) % 1.0
    wob = np.where(phase_w < 0.25, 1.0, -1.0)
    out["bag_wobble"] = lowpass(wob, 2600.0) * adsr_env(len(t_w), 0.003, 0.03, 0.7, 0.03)

    # 12: bag_fall — iconic Digger-style fast stepped descending retro whistle-trill
    t_f = t_axis(0.26)
    f_fall = pulse_sweep(1080.0, 220.0, 0.26, duty=0.35, steps=14, exp_curve=True)
    out["bag_fall"] = lowpass(f_fall, 4200.0) * adsr_env(len(t_f), 0.004, 0.04, 0.75, 0.045)

    # 13: bag_break — crisp 8-bit chip_noise crunch + low square thump + 3 rapid coin blips
    t_b = t_axis(0.28)
    thud = lowpass(pulse_sweep(190.0, 58.0, 0.11, duty=0.50, steps=7), 1200.0) * np.exp(-t_axis(0.11) / 0.038)
    crunch = bandpass(chip_noise(0.16, step_div=6, rng=rng), 600.0, 4400.0) * np.exp(-t_axis(0.16) / 0.045)
    buf = np.zeros_like(t_b)
    place(buf, thud, 0.0, 0.95)
    place(buf, crunch, 0.008, 0.82)
    for idx, hz in enumerate([1318.5, 1760.0, 2093.0]):
        blip = lowpass(pulse_wave(hz, 0.065, 0.25), 5800.0) * np.exp(-t_axis(0.065) / 0.022)
        place(buf, blip, 0.04 + idx * 0.042, 0.68)
    out["bag_break"] = buf

    # 14: fire_shoot — punchy 80s arcade PEW! (1320 -> 240 Hz fast 25% pulse sweep)
    t_s = t_axis(0.145)
    pew = pulse_sweep(1320.0, 240.0, 0.145, duty=0.25, steps=0, exp_curve=True)
    out["fire_shoot"] = lowpass(pew, 4800.0) * np.exp(-t_s / 0.048) * adsr_env(len(t_s), 0.002, 0.03, 0.6, 0.02)

    # 15: fire_explode — retro 8-bit stepped noise pop + descending low square boom
    t_e = t_axis(0.20)
    boom = lowpass(pulse_sweep(260.0, 62.0, 0.16, duty=0.50, steps=8), 1600.0) * np.exp(-t_axis(0.16) / 0.048)
    pop = bandpass(chip_noise(0.19, step_div=10, rng=rng), 380.0, 3400.0) * np.exp(-t_axis(0.19) / 0.055)
    buf = np.zeros_like(t_e)
    place(buf, pop, 0.0, 0.85)
    place(buf, boom, 0.0, 0.72)
    out["fire_explode"] = buf

    # 16: enemy_kill — cute retro arcade bwoop-pop! (stepped square glide 880 -> 190 Hz + tiny pop)
    t_k = t_axis(0.24)
    bwoop = lowpass(pulse_sweep(880.0, 190.0, 0.22, duty=0.35, steps=11, exp_curve=True), 3800.0) * np.exp(-t_axis(0.22) / 0.075)
    pop_k = lowpass(pulse_sweep(520.0, 1180.0, 0.055, duty=0.25, steps=4), 4800.0) * np.exp(-t_axis(0.055) / 0.022)
    buf = np.zeros_like(t_k)
    place(buf, bwoop, 0.0, 0.90)
    place(buf, pop_k, 0.15, 0.65)
    out["enemy_kill"] = buf

    # 17: enemy_eat_bonus — playful rising bubbly waka-BLOOP!
    dur_eb = 0.24
    t_eb = t_axis(dur_eb)
    u_eb = t_eb / dur_eb
    step_u = np.floor(u_eb * 12.0) / 11.0
    vibrato = 1.0 + 0.06 * np.sin(2.0 * np.pi * 28.0 * t_eb)
    f_eb = 260.0 * ((1240.0 / 260.0) ** np.clip(step_u, 0.0, 1.0)) * vibrato
    ph_eb = np.cumsum(f_eb / SR) % 1.0
    bloop = np.where(ph_eb < 0.25, 1.0, -1.0)
    out["enemy_eat_bonus"] = lowpass(bloop, 5200.0) * adsr_env(len(t_eb), 0.003, 0.04, 0.8, 0.04)

    # 18: bonus_pickup — joyful rapid rising 8-bit power-up arpeggio trill (C5..C7)
    buf = np.zeros(int(0.42 * SR), dtype=np.float64)
    up_notes = [523.25, 659.25, 783.99, 1046.50, 1318.51, 1567.98, 2093.00]
    for idx, hz in enumerate(up_notes):
        dur = 0.065 if idx < len(up_notes) - 1 else 0.13
        n_s = int(round(dur * SR))
        note = 0.72 * pulse_wave(hz, dur, 0.25) + 0.28 * triangle_wave(hz, dur)
        note = lowpass(note, 5600.0) * adsr_env(n_s, 0.002, 0.015, 0.65, 0.022)
        place(buf, note, idx * 0.042, 0.88)
    out["bonus_pickup"] = buf

    # 19: stage_clear — upbeat 1980s chiptune victory jingle
    buf = np.zeros(int(0.72 * SR), dtype=np.float64)
    lead_fanfare = [
        (523.25, 0.00, 0.085),
        (659.25, 0.085, 0.085),
        (783.99, 0.17, 0.085),
        (1046.50, 0.255, 0.11),
        (783.99, 0.37, 0.085),
        (1046.50, 0.46, 0.24),
    ]
    bass_fanfare = [
        (261.63, 0.00, 0.16),
        (329.63, 0.17, 0.16),
        (392.00, 0.34, 0.11),
        (261.63, 0.46, 0.24),
    ]
    for hz, start, dur in lead_fanfare:
        n_s = int(round(dur * SR))
        w = lowpass(pulse_wave(hz, dur, 0.25), 5200.0) * adsr_env(n_s, 0.003, 0.025, 0.72, 0.03)
        place(buf, w, start, 0.82)
    for hz, start, dur in bass_fanfare:
        n_s = int(round(dur * SR))
        w = lowpass(triangle_wave(hz, dur), 1800.0) * adsr_env(n_s, 0.004, 0.03, 0.75, 0.03)
        place(buf, w, start, 0.52)
    out["stage_clear"] = buf

    # 20: player_die — classic retro descending square-wave wah-wah-zzzt! + 8-bit crunch
    t_d = t_axis(0.36)
    wah = lowpass(pulse_sweep(520.0, 74.0, 0.34, duty=0.45, steps=16, exp_curve=True), 2600.0) * np.exp(-t_axis(0.34) / 0.15)
    crunch_d = bandpass(chip_noise(0.24, step_div=12, rng=rng), 220.0, 2200.0) * np.exp(-t_axis(0.24) / 0.08)
    buf = np.zeros_like(t_d)
    place(buf, wah, 0.0, 0.90)
    place(buf, crunch_d, 0.0, 0.58)
    out["player_die"] = buf

    # 21: ui_click — cute crisp 80s menu blip (988 -> 1318 Hz short 45ms pulse chirp)
    t_u = t_axis(0.045)
    blip = pulse_sweep(988.0, 1318.0, 0.045, duty=0.25, steps=3)
    out["ui_click"] = lowpass(blip, 5200.0) * adsr_env(len(t_u), 0.002, 0.015, 0.55, 0.014)

    return out


def midi_to_hz(midi: int) -> float:
    return 440.0 * (2.0 ** ((midi - 69) / 12.0))


def render_sequence(
    step_sec: float,
    lead_notes: list[int | None],
    bass_notes: list[int | None],
    rng: np.random.Generator,
    lead_duty: float = 0.25,
    lead_gate: float = 0.62,
    drums: bool = True,
) -> np.ndarray:
    total_steps = max(len(lead_notes), len(bass_notes))
    total_samples = int(round(total_steps * step_sec * SR))
    buf = np.zeros(total_samples, dtype=np.float64)

    for i, m in enumerate(lead_notes):
        if m is None:
            continue
        dur = step_sec * lead_gate
        n_s = int(round(dur * SR))
        w = lowpass(pulse_wave(midi_to_hz(m), dur, lead_duty), 4800.0) * adsr_env(n_s, 0.002, 0.025, 0.62, 0.02)
        place(buf, w, i * step_sec, 0.62)

    for i, m in enumerate(bass_notes):
        if m is None:
            continue
        dur = step_sec * 0.82
        n_s = int(round(dur * SR))
        w = lowpass(triangle_wave(midi_to_hz(m), dur), 1500.0) * adsr_env(n_s, 0.003, 0.035, 0.72, 0.022)
        place(buf, w, i * step_sec, 0.52)

    if drums:
        for i in range(total_steps):
            if i % 4 == 0:
                d = 0.06
                kick = lowpass(pulse_sweep(165.0, 52.0, d, duty=0.50, steps=6), 900.0) * np.exp(-t_axis(d) / 0.020)
                place(buf, kick, i * step_sec, 0.42)
            elif i % 4 == 2:
                d = 0.05
                snare = bandpass(chip_noise(d, step_div=6, rng=rng), 1100.0, 5000.0) * np.exp(-t_axis(d) / 0.015)
                place(buf, snare, i * step_sec, 0.25)
            elif i % 2 == 1:
                d = 0.022
                hat = highpass(chip_noise(d, step_div=3, rng=rng), 4200.0) * np.exp(-t_axis(d) / 0.007)
                place(buf, hat, i * step_sec, 0.14)

    return buf


def render_timed_melody(
    unit_sec: float,
    lead_events: list[tuple[int | None, float]],
    bass_events: list[tuple[int | None, float]],
    lead_duty: float = 0.50,
    lead_gap_sec: float = 0.055,
    bass_gap_sec: float = 0.075,
) -> np.ndarray:
    """Render variable-duration lead and bass events using the chiptune synth timbre."""
    total_units = max(
        sum(u for _, u in lead_events),
        sum(u for _, u in bass_events),
    )
    total_samples = int(round(total_units * unit_sec * SR))
    buf = np.zeros(total_samples, dtype=np.float64)

    cursor = 0.0
    for m, units in lead_events:
        span = units * unit_sec
        if m is not None:
            dur = max(unit_sec * 0.72, span - lead_gap_sec)
            n_s = int(round(dur * SR))
            w = lowpass(pulse_wave(midi_to_hz(m), dur, lead_duty), 4800.0) * adsr_env(
                n_s, 0.002, 0.025, 0.62, 0.02
            )
            place(buf, w, cursor, 0.62)
        cursor += span

    cursor = 0.0
    for m, units in bass_events:
        span = units * unit_sec
        if m is not None:
            dur = max(unit_sec * 0.72, span - bass_gap_sec)
            n_s = int(round(dur * SR))
            w = lowpass(triangle_wave(midi_to_hz(m), dur), 1500.0) * adsr_env(
                n_s, 0.003, 0.035, 0.72, 0.022
            )
            place(buf, w, cursor, 0.52)
        cursor += span

    return buf


def make_music(rng: np.random.Generator) -> dict[str, np.ndarray]:
    # 1. mine_theme.wav: 100% original cute, upbeat, bouncy C-major 1980s staccato synth-pop arcade tune
    # 16th-note step at 144 BPM (~0.104s/step), 64 steps x 2 (~13.3s loop)
    lead_phrase = [
        72, 76, 79, 76, 84, None, 79, None,
        77, 76, 74, 72, 74, 79, 76, None,
        72, 76, 79, 81, 79, 76, 74, 72,
        74, 77, 76, 74, 72, None, 67, None,
        76, 79, 84, 79, 81, 84, 79, None,
        77, 81, 84, 81, 79, 76, 74, None,
        72, 74, 76, 79, 81, 79, 76, 74,
        72, 79, 76, 74, 72, None, None, None,
    ]
    bass_phrase = [
        48, None, 60, None, 48, None, 60, None,
        41, None, 53, None, 43, None, 55, None,
        48, None, 60, None, 45, None, 57, None,
        41, None, 53, None, 43, None, 55, None,
        48, None, 60, None, 45, None, 57, None,
        41, None, 53, None, 43, None, 55, None,
        48, None, 55, None, 41, None, 55, None,
        43, None, 55, None, 48, None, 55, None,
    ]
    mine_theme = render_sequence(
        step_sec=60.0 / 144.0 / 4.0,
        lead_notes=lead_phrase * 2,
        bass_notes=bass_phrase * 2,
        rng=rng,
        lead_duty=0.25,
        lead_gate=0.58,
        drums=True,
    )

    # 2. bonus_chase.wav: Rossini's public-domain William Tell Overture Galop (1829) in E major
    # Punchier, brighter 80s square-wave arcade tempo at 168 BPM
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
        step_sec=60.0 / 168.0 / 4.0,
        lead_notes=wt_lead * 2,
        bass_notes=wt_bass * 2,
        rng=rng,
        lead_duty=0.50,
        lead_gate=0.68,
        drums=True,
    )

    # 3. death_dirge.wav: Chopin's public-domain Funeral March (1837) in C minor
    # Same 80s square-wave lead + triangle bass timbre, exact original RIP tune at 84 BPM
    dirge_lead = [
        (None, 1),   # brief pause so player_die crunch lands cleanly
        (60, 6),     # C4  - beat 1 (quarter)
        (60, 4),     # C4  - beat 2 (long)
        (60, 2),     # C4  - beat 2 (short)
        (60, 6),     # C4  - beat 3 (quarter)
        (63, 4),     # Eb4 - beat 4 (long)
        (62, 2),     # D4  - beat 4 (short)
        (62, 4),     # D4  - beat 5 (long)
        (60, 2),     # C4  - beat 5 (short)
        (60, 4),     # C4  - beat 6 (long)
        (59, 2),     # B3  - beat 6 (short)
        (60, 10),    # C4  - beats 7-8 (held tonic resolution)
    ]
    dirge_bass = [
        (None, 1),
        (48, 6),     # C3 - beat 1
        (55, 6),     # G3 - beat 2
        (48, 6),     # C3 - beat 3
        (55, 6),     # G3 - beat 4
        (48, 6),     # C3 - beat 5
        (43, 6),     # G2 - beat 6 (dominant under B3)
        (48, 10),    # C3 - beats 7-8 resolution
    ]
    death_dirge = render_timed_melody(
        unit_sec=60.0 / 84.0 / 6.0,
        lead_events=dirge_lead,
        bass_events=dirge_bass,
        lead_duty=0.50,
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
