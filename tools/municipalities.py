"""市区町村の一覧(app/src/main/res/raw/municipalities.tsv)を作る。

元データ: Geolonia 住所データ(CC BY 4.0)
https://github.com/geolonia/japanese-addresses の data/latest.csv
使い方: python3 tools/municipalities.py latest.csv
"""
import csv
import pathlib
import re
import statistics
import sys

OUT = pathlib.Path(__file__).parent.parent / "app/src/main/res/raw/municipalities.tsv"


def hiragana(kana):
    return "".join(chr(ord(c) - 0x60) if "ァ" <= c <= "ヶ" else c for c in kana).replace(" ", "")


places = {}
with open(sys.argv[1], encoding="utf-8") as f:
    for row in csv.DictReader(f):
        if not row["緯度"] or not row["経度"]:
            continue
        pref, city, kana = row["都道府県名"], row["市区町村名"], hiragana(row["市区町村名カナ"])
        point = (float(row["緯度"]), float(row["経度"]))
        code = row["市区町村コード"]
        places.setdefault((code, pref, city, kana), []).append(point)
        # 政令指定都市は、区を付けない名前でも探せるようにする。
        ward = re.fullmatch(r"(.+市)(.+区)", city)
        if ward:
            whole = re.match(r"(.+?し)(?=.+く$)", kana)
            places.setdefault((code[:3] + "00", pref, ward[1], whole[1] if whole else ""), []).append(point)

lines = []
for (code, pref, city, kana), points in sorted(places.items()):
    # 離れた飛び地に引っ張られないよう、平均ではなく中央の値を使う。
    lat = statistics.median(p[0] for p in points)
    lon = statistics.median(p[1] for p in points)
    lines.append(f"{pref}\t{city}\t{kana}\t{lat:.4f}\t{lon:.4f}")
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
print(len(lines))
