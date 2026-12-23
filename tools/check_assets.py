#!/usr/bin/env python3
"""Offline regression checks for the original mesh/texture and translated format arguments."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path
import re
import struct

base = Path(__file__).resolve().parents[1] / "src/main/resources/assets/amazingtrophies"
originals = {
    "models/trophy_pedestal.obj": "567c1cc6e1bdb662129313bb4b0840b44cdb95c09a5a00e3a631c27503e630c9",
    "textures/blocks/trophy_pedestal.png": "612827355247a846e268b2d3a3131456edca523e72ddf7c41df365a941594b89",
}
for path, expected in originals.items():
    actual = sha256((base/path).read_bytes()).hexdigest()
    if expected != actual:
        raise SystemExit(f"upstream mismatch: {path}: {actual}")
obj = (base/"models/trophy_pedestal.obj").read_text()
counts = Counter(line.split()[0] for line in obj.splitlines() if line.strip())
size = struct.unpack(">II", (base/"textures/blocks/trophy_pedestal.png").read_bytes()[16:24])
print(f"Upstream SHA-256: 2/2. OBJ: {counts['v']} vertices, {counts['f']} faces. PNG: {size[0]} × {size[1]}.")
languages = {name: json.loads((base/f"lang/{name}.json").read_text(encoding="utf-8")) for name in ("en_us","pt_br","zh_cn")}
reference = languages["en_us"]
for lang, entries in languages.items():
    if entries.keys() != reference.keys():
        raise SystemExit(f"unexpected language keys: {lang}")
    for k, value in entries.items():
        for regex in (r"%[0-9]+\$(?:t[A-Za-z]|[A-Za-z])",r"§[0-9a-f]"):
            if sorted(re.findall(regex,value)) != sorted(re.findall(regex,reference[k])):
                raise SystemExit(f"lost or extra format token: {lang}:{k}")
print(f"Locale keys, formatting and date/name arguments: {len(reference)} × {len(languages)}.")
