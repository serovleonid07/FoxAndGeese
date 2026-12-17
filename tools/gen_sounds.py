#!/usr/bin/env python3
"""Генератор звуков для игры «Лиса и гуси» (без внешних файлов: всё синтезируется).

Запуск (нужен numpy):  python gen_sounds.py [папка]
По умолчанию пишет в ../src/sources/sounds/other (amb_* — в соседней папке ambient). Каждый звук: wav, 22050 Гц, моно, 16 бит.
Хочется другой звук: правим функцию ниже и запускаем скрипт ещё раз.
"""
import os
import sys
import wave

import numpy as np

SR = 22050
RNG = np.random.default_rng(7)


def t_axis(dur):
    return np.linspace(0, dur, int(SR * dur), endpoint=False)


def silence(dur):
    return np.zeros(int(SR * dur))


def env(t, attack, decay):
    """Быстрое нарастание и экспоненциальный спад."""
    a = np.clip(t / max(attack, 1e-4), 0, 1)
    return a * np.exp(-t / decay)


def bell(freq, dur, decay=0.25, partials=((1, 1.0), (2.76, 0.45), (5.4, 0.22), (8.93, 0.1))):
    """Колокольчик: несколько негармонических обертонов, у верхних спад быстрее."""
    t = t_axis(dur)
    out = np.zeros_like(t)
    for ratio, amp in partials:
        out += amp * np.sin(2 * np.pi * freq * ratio * t) * env(t, 0.003, decay / (1 + 0.6 * (ratio - 1)))
    return out


def glide(f0, f1, dur, decay=None):
    """Тон с плавным изменением частоты."""
    t = t_axis(dur)
    freq = f0 + (f1 - f0) * (t / dur)
    phase = 2 * np.pi * np.cumsum(freq) / SR
    e = env(t, 0.004, decay if decay else dur / 3)
    return np.sin(phase) * e


def noise(dur):
    return RNG.standard_normal(int(SR * dur))


def bandpass(x, lo, hi):
    """Полосовой фильтр через FFT (достаточно для коротких звуков)."""
    spec = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1 / SR)
    mask = (freqs >= lo) & (freqs <= hi)
    smooth = np.convolve(mask.astype(float), np.ones(25) / 25, mode='same')
    return np.fft.irfft(spec * smooth, n=len(x))


def mix(*parts):
    """Складывает звуки, у каждого можно задать задержку: (звук, задержка в секундах)."""
    length = 0
    items = []
    for p in parts:
        sound, delay = (p, 0.0) if not isinstance(p, tuple) else p
        start = int(SR * delay)
        items.append((sound, start))
        length = max(length, start + len(sound))
    out = np.zeros(length)
    for sound, start in items:
        out[start:start + len(sound)] += sound
    return out


def fade_edges(x, ms=8):
    n = int(SR * ms / 1000)
    x = x.copy()
    x[:n] *= np.linspace(0, 1, n)
    x[-n:] *= np.linspace(1, 0, n)
    return x


# ---------------------------------------------------------------- сами звуки

def apple_pick():
    t = t_axis(0.22)
    click = bandpass(noise(0.22), 1500, 5000) * env(t, 0.001, 0.012) * 0.6
    return glide(560, 300, 0.22, 0.07) + click


def apple_thud():
    t = t_axis(0.28)
    body = glide(150, 55, 0.28, 0.09)
    soft = bandpass(noise(0.28), 120, 700) * env(t, 0.002, 0.04) * 0.5
    return body + soft


def pop(base):
    t = t_axis(0.16)
    click = bandpass(noise(0.16), 2000, 6000) * env(t, 0.001, 0.008) * 0.35
    return glide(base, base * 2.3, 0.16, 0.05) + click


def flower():
    return mix(bell(1318, 0.45, 0.16), (bell(1976, 0.4, 0.12), 0.05)) * 0.8


def spore():
    t = t_axis(0.7)
    puff = bandpass(noise(0.7), 500, 2600)
    return puff * np.clip(t / 0.04, 0, 1) * np.exp(-t / 0.2) * 0.8


def leaves():
    t = t_axis(0.9)
    rustle = bandpass(noise(0.9), 2500, 7500)
    crackle = (RNG.random(len(t)) > 0.985).astype(float) * RNG.random(len(t))
    crackle = np.convolve(crackle, np.exp(-np.arange(200) / 25.0), mode='same')
    swell = np.sin(np.pi * np.clip(t / 0.9, 0, 1)) ** 1.3
    return (rustle * 0.7 + bandpass(noise(0.9), 3000, 9000) * crackle * 2.0) * swell


def flutter():
    parts = []
    for i in range(7):
        f = 1900 + 500 * np.sin(i * 1.7)
        parts.append((glide(f, f * 1.25, 0.04, 0.015), i * 0.045))
    return mix(*parts) * 0.8


def chime():
    t = t_axis(0.7)
    vib = 1 + 0.004 * np.sin(2 * np.pi * 6 * t)
    return bell(1760, 0.7, 0.22) * vib


def moon():
    t = t_axis(2.4)
    base = 196
    out = np.zeros_like(t)
    for ratio, amp, dec in [(1, 1.0, 1.0), (1.5, 0.5, 0.8), (2.0, 0.55, 0.7), (2.76, 0.35, 0.5), (4.1, 0.2, 0.35)]:
        out += amp * np.sin(2 * np.pi * base * ratio * t) * env(t, 0.01, dec)
    wobble = 0.65 + 0.35 * np.sin(2 * np.pi * 5.2 * t) * np.exp(-t / 1.2)
    return out * wobble


def star_fall():
    t = t_axis(1.3)
    whoosh = glide(3400, 700, 1.0, 0.45) * 0.5
    air = bandpass(noise(1.3), 3000, 8000) * env(t, 0.02, 0.35) * 0.25
    sparkles = [(bell(float(f), 0.35, 0.1), 0.05 + 0.13 * i) for i, f in enumerate([5200, 4400, 3900, 3300, 2900, 2500])]
    return mix(np.pad(whoosh, (0, len(t) - len(whoosh))), air, *sparkles)


def magic():
    notes = [1046.5, 1318.5, 1568.0, 2093.0, 2637.0, 3136.0]
    parts = [(bell(f, 0.9, 0.22), 0.12 * i) for i, f in enumerate(notes)]
    return mix(*parts) * 0.7


def snow():
    t = t_axis(0.6)
    return bandpass(noise(0.6), 1800, 6500) * np.clip(t / 0.05, 0, 1) * np.exp(-t / 0.16) * 0.8


def snowman_done():
    notes = [523.3, 659.3, 784.0, 1046.5]
    parts = [(bell(f, 0.5, 0.18), 0.11 * i) for i, f in enumerate(notes)]
    parts.append((bell(1318.5, 0.7, 0.25), 0.44))
    return mix(*parts)


def hello():
    return mix(glide(620, 780, 0.1, 0.05), (glide(780, 980, 0.14, 0.07), 0.11)) * 0.9


def honk():
    """Гусиное «га-га»: два коротких хриплых тона."""
    def one(f0, f1, dur):
        t = t_axis(dur)
        freq = f0 + (f1 - f0) * (t / dur)
        ph = 2 * np.pi * np.cumsum(freq) / SR
        tone = np.sin(ph) + 0.6 * np.sin(2 * ph) + 0.4 * np.sin(3 * ph) + 0.25 * np.sign(np.sin(ph * 0.5))
        buzz = 0.6 + 0.4 * np.sin(2 * np.pi * 70 * t)
        return tone * buzz * env(t, 0.01, dur / 2.2)
    return mix(one(520, 400, 0.17), (one(600, 430, 0.22), 0.2)) * 0.8


def yip():
    """Лисье «тяв»: короткий высокий вскрик."""
    a = glide(900, 1500, 0.09, 0.05) + 0.4 * glide(1800, 3000, 0.09, 0.05)
    b = glide(1400, 800, 0.15, 0.07)
    return mix(a, (b, 0.1)) * 0.8


def achievement():
    parts = [(bell(f, 0.6, 0.2), 0.1 * i) for i, f in enumerate([784.0, 1046.5, 1318.5])]
    chord = mix(bell(1568.0, 1.0, 0.3), bell(1046.5, 1.0, 0.3), bell(1318.5, 1.0, 0.3))
    parts.append((chord, 0.3))
    return mix(*parts)


def thunder():
    t = t_axis(3.2)
    rumble = bandpass(noise(3.2), 30, 220)
    swell = np.clip(t / 0.25, 0, 1) * np.exp(-t / 1.1)
    crack = bandpass(noise(3.2), 600, 3500) * env(t, 0.002, 0.07) * 0.5
    roll = 0.6 + 0.4 * np.sin(2 * np.pi * 3.1 * t) * np.exp(-t / 1.5)
    return rumble * swell * roll * 4 + crack


def splash():
    t = t_axis(0.5)
    body = bandpass(noise(0.5), 700, 4200) * env(t, 0.004, 0.09)
    plop = glide(480, 160, 0.5, 0.07) * 0.7
    drops = [(bell(float(f), 0.2, 0.05, ((1, 1.0),)), 0.06 + 0.07 * i) for i, f in enumerate([1500, 1900, 1300])]
    return mix(body * 0.8, plop, *drops)



# ---------------------------------------------------------------- фоновые петли (бесшовные)

def add_wrap(out, sound, start_s):
    """Добавляет звук в петлю; хвост, вышедший за конец, переносится в начало."""
    n = len(out)
    start = int(SR * start_s) % n
    idx = (start + np.arange(len(sound))) % n
    np.add.at(out, idx, sound)


def periodic_mod(dur, cycles, depth, phase=0.0):
    """Медленная модуляция громкости, целое число периодов на петлю (чтобы шов не слышался)."""
    t = t_axis(dur)
    return 1 - depth + depth * (0.5 + 0.5 * np.sin(2 * np.pi * cycles * t / dur + phase))


def chirp(f0, f1, dur, vib=0.0):
    t = t_axis(dur)
    freq = f0 + (f1 - f0) * (t / dur)
    freq = freq * (1 + vib * np.sin(2 * np.pi * 38 * t))
    phase = 2 * np.pi * np.cumsum(freq) / SR
    e = np.sin(np.pi * np.clip(t / dur, 0, 1)) ** 1.5
    return np.sin(phase) * e


def amb_day():
    dur = 12.0
    out = np.zeros(int(SR * dur))
    out += bandpass(noise(dur), 200, 1000) * periodic_mod(dur, 3, 0.7) * 0.05      # лёгкий ветерок
    rng = np.random.default_rng(21)
    for k in range(9):
        t0 = k * dur / 9 + rng.random() * 0.6
        species = k % 3
        notes = int(rng.integers(3, 7))
        pos = t0
        base = [3300, 4300, 2700][species]
        for n in range(notes):
            f0 = base * (0.85 + 0.4 * rng.random())
            f1 = f0 * (1.15 + 0.4 * rng.random()) if species != 2 else f0 * 0.8
            d = 0.06 + 0.08 * rng.random() if species != 2 else 0.14
            add_wrap(out, chirp(f0, f1, d, vib=0.02 * species) * (0.5 + 0.5 * rng.random()), pos)
            pos += d + 0.05 + 0.06 * rng.random()
    return out


def amb_evening():
    dur = 12.0
    out = np.zeros(int(SR * dur))
    out += bandpass(noise(dur), 150, 700) * periodic_mod(dur, 2, 0.8, 1.0) * 0.04
    t = t_axis(dur)
    for freq, group, pulses, level in [(4600, 0.4, 3, 0.22), (4200, 0.3, 4, 0.16), (5000, 0.5, 2, 0.1)]:
        n_groups = int(round(dur / group))
        for g in range(n_groups):
            for p in range(pulses):
                start = g * group + p * 0.035
                pt = t_axis(0.03)
                pulse = np.sin(2 * np.pi * freq * pt) * np.sin(np.pi * np.clip(pt / 0.03, 0, 1)) ** 1.2
                add_wrap(out, pulse * level, start)
    # сова: два низких «ху-ху»
    for start in (3.1, 3.75):
        d = 0.38
        ot = t_axis(d)
        hoo = np.sin(2 * np.pi * np.cumsum(430 - 60 * ot / d) / SR) * np.sin(np.pi * np.clip(ot / d, 0, 1)) ** 2
        add_wrap(out, hoo * 0.18, start)
    return out


def amb_winter():
    dur = 8.0
    t = t_axis(dur)
    gust = periodic_mod(dur, 2, 0.85) * periodic_mod(dur, 3, 0.4, 2.0)
    wind = bandpass(noise(dur), 60, 450) * gust * 0.7
    whistle = bandpass(noise(dur), 700, 1300) * periodic_mod(dur, 3, 0.9, 0.7) ** 2 * 0.18
    snow = bandpass(noise(dur), 2500, 6000) * 0.02
    return wind + whistle + snow


def amb_rain():
    dur = 8.0
    t = t_axis(dur)
    hiss = bandpass(noise(dur), 1800, 9500) * 0.35
    body = bandpass(noise(dur), 250, 1400) * 0.4
    out = (hiss + body) * periodic_mod(dur, 2, 0.12)
    rng = np.random.default_rng(5)
    for _ in range(220):
        d = 0.012
        pt = t_axis(d)
        tick = bandpass(noise(d), 1500, 6000) * np.exp(-pt / 0.003) * (0.2 + 0.5 * rng.random())
        add_wrap(out, tick, rng.random() * dur)
    return out


AMBIENT = {'amb_day': amb_day, 'amb_evening': amb_evening, 'amb_winter': amb_winter, 'amb_rain': amb_rain}

SOUNDS = {
    'apple_pick': apple_pick, 'apple_thud': apple_thud, 'flower': flower, 'spore': spore, 'leaves': leaves,
    'flutter': flutter, 'chime': chime, 'moon': moon, 'star_fall': star_fall, 'magic': magic, 'snow': snow,
    'snowman_done': snowman_done, 'thunder': thunder, 'splash': splash, 'hello': hello, 'honk': honk, 'yip': yip, 'achievement': achievement,
}
SOUNDS.update(AMBIENT)
for i, base in enumerate([260, 300, 340, 390, 440], start=1):
    SOUNDS['pop%d' % i] = (lambda b=base: pop(b))


def save(path, x):
    if not os.path.basename(path).startswith('amb_'):
        x = fade_edges(x)      # у петель края не трогаем, иначе на стыке слышен провал
    peak = np.max(np.abs(x)) or 1.0
    x = x / peak * 0.7
    data = (x * 32767).astype('<i2')
    with wave.open(path, 'wb') as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(SR)
        f.writeframes(data.tobytes())


if __name__ == '__main__':
    out_dir = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                                                '..', 'src', 'sources', 'sounds', 'other')
    os.makedirs(out_dir, exist_ok=True)
    total = 0
    for name, fn in SOUNDS.items():
        folder = os.path.join(out_dir, '..', 'ambient') if name.startswith('amb_') and len(sys.argv) < 2 else out_dir
        os.makedirs(folder, exist_ok=True)
        path = os.path.join(folder, name + '.wav')
        save(path, fn())
        total += os.path.getsize(path)
        print('%-14s %6.2f s  %5d KB' % (name, os.path.getsize(path) / (SR * 2), os.path.getsize(path) // 1024))
    print('total: %d KB' % (total // 1024))
