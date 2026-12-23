"""Ніка TTS Lite, версія 18: стиснені (int8) голоси Piper для слабких телефонів.

Бере голоси «Ніка» з релізу voices репозиторію оновлень і готові голоси Piper з huggingface, стискає ваги до int8
(quantize_dynamic), перевіряє кожен (звук є, схожий на звичайний, швидкість) і кладе в папку out.
Голос, який після стискання звучить не так, у out не потрапляє — телефон тоді візьме звичайний.
"""
import json
import os
import sys
import time
import urllib.request

import numpy as np
import onnxruntime as ort
from onnxruntime.quantization import QuantType, quantize_dynamic

OWNER = os.environ.get("OWNER", "volodymyrsh0412-bot")
UPD = f"https://github.com/{OWNER}/NikaTTSLite-updates/releases/download/voices/"
HF = "https://huggingface.co/rhasspy/piper-voices/resolve/main/"

VOICES = [
    ("nika-uk", None), ("nika-ru", None), ("nika-en", None), ("nika-multi", None),
    ("uk_UA-lada-x_low", "uk/uk_UA/lada/x_low/uk_UA-lada-x_low"),
    ("uk_UA-lada-medium", "uk/uk_UA/lada/medium/uk_UA-lada-medium"),
    ("uk_UA-ukrainian_tts-medium", "uk/uk_UA/ukrainian_tts/medium/uk_UA-ukrainian_tts-medium"),
    ("ru_RU-irina-medium", "ru/ru_RU/irina/medium/ru_RU-irina-medium"),
    ("ru_RU-natasha-medium", "ru/ru_RU/natasha/medium/ru_RU-natasha-medium"),
    ("ru_RU-denis-medium", "ru/ru_RU/denis/medium/ru_RU-denis-medium"),
    ("ru_RU-dmitri-medium", "ru/ru_RU/dmitri/medium/ru_RU-dmitri-medium"),
    ("ru_RU-ruslan-medium", "ru/ru_RU/ruslan/medium/ru_RU-ruslan-medium"),
    ("en_US-amy-low", "en/en_US/amy/low/en_US-amy-low"),
    ("en_US-kathleen-low", "en/en_US/kathleen/low/en_US-kathleen-low"),
    ("en_US-danny-low", "en/en_US/danny/low/en_US-danny-low"),
]


def get(url, dest):
    if os.path.exists(dest):
        return True
    try:
        urllib.request.urlretrieve(url, dest + ".part")
        os.replace(dest + ".part", dest)
        return True
    except Exception as e:
        print(f"  немає {url}: {e}")
        return False


def run(path, ids, sid):
    so = ort.SessionOptions()
    so.intra_op_num_threads = 2
    s = ort.InferenceSession(path, so, providers=["CPUExecutionProvider"])
    names = [i.name for i in s.get_inputs()]
    feed = {
        "input": np.array([ids], dtype=np.int64),
        "input_lengths": np.array([len(ids)], dtype=np.int64),
        "scales": np.array([0.0, 1.0, 0.0], dtype=np.float32),  # без шуму, щоб порівняти
    }
    if "sid" in names:
        feed["sid"] = np.array([sid], dtype=np.int64)
    s.run(None, feed)  # прогрів
    t0 = time.time()
    for _ in range(3):
        y = s.run(None, feed)[0]
    return y.reshape(-1), (time.time() - t0) / 3


def main(work, out):
    os.makedirs(work, exist_ok=True)
    os.makedirs(out, exist_ok=True)
    rep = []
    for name, src in VOICES:
        print(f"== {name}")
        m = os.path.join(work, name + ".onnx")
        c = os.path.join(work, name + ".onnx.json")
        base = (HF + src) if src else (UPD + name)
        if not (get(base + ".onnx.json", c) and get(base + ".onnx", m)):
            rep.append(f"{name}: немає файла, пропущено")
            continue
        q = os.path.join(work, name + "-int8.onnx")
        try:
            quantize_dynamic(m, q, weight_type=QuantType.QUInt8)
        except Exception as e:
            rep.append(f"{name}: не стиснувся ({e})")
            continue
        cfg = json.load(open(c, encoding="utf-8"))
        idmap = cfg.get("phoneme_id_map", {})
        vals = sorted({(v[0] if isinstance(v, list) else v) for v in idmap.values()})
        vals = [v for v in vals if v > 3] or [5]
        rng = np.random.default_rng(1)
        ids = [1, 0]
        for v in rng.choice(vals, 60):
            ids += [int(v), 0]
        ids.append(2)
        try:
            y0, t0 = run(m, ids, 0)
            y1, t1 = run(q, ids, 0)
        except Exception as e:
            rep.append(f"{name}: стиснений не запускається ({e})")
            continue
        n = min(len(y0), len(y1))
        ok = n > 1000 and np.isfinite(y1).all()
        corr = float(np.corrcoef(y0[:n], y1[:n])[0, 1]) if ok else 0.0
        rms = float(np.sqrt(np.mean(y1[:n] ** 2)) / max(1e-6, np.sqrt(np.mean(y0[:n] ** 2)))) if ok else 0.0
        mb0, mb1 = os.path.getsize(m) / 1048576, os.path.getsize(q) / 1048576
        good = ok and corr > 0.6 and 0.5 < rms < 2.0
        line = (f"{name}: {mb0:.0f} МБ -> {mb1:.0f} МБ, час {t0 * 1000:.0f} -> {t1 * 1000:.0f} мс "
                f"(у {t0 / max(t1, 1e-6):.2f} раза), схожість {corr:.2f}, гучність {rms:.2f}, "
                + ("ГОДИТЬСЯ" if good else "НЕ ГОДИТЬСЯ, не викладаю"))
        print(line)
        rep.append(line)
        if good:
            os.replace(q, os.path.join(out, name + "-int8.onnx"))
    open(os.path.join(out, "report.txt"), "w", encoding="utf-8").write("\n".join(rep) + "\n")
    print("\n".join(rep))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
