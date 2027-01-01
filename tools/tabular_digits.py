"""数字の幅をそろえる。

Zen シリーズの書体は、数字ごとに幅が違う(「1」は細い)。そのまま時計に使うと、時刻が変わるたびに
文字の位置や大きさが揺れるので、0 から 9 をいちばん広い数字の幅にそろえ、字の形は中央に置き直す。
もう一度実行しても結果は変わらない。

  pip install fonttools
  python3 tools/tabular_digits.py app/src/main/res/font/zen_*.ttf
"""
import sys

from fontTools.ttLib import TTFont


def even(path: str) -> None:
    font = TTFont(path, recalcTimestamp=False)
    glyf, hmtx, cmap = font["glyf"], font["hmtx"], font.getBestCmap()
    names = [cmap[ord(d)] for d in "0123456789"]
    width = max(hmtx[n][0] for n in names)
    for name in names:
        advance = hmtx[name][0]
        if advance == width:
            continue
        shift, glyph = (width - advance) // 2, glyf[name]
        if glyph.isComposite():
            raise SystemExit(f"{path}: {name} は部品でできているので、この方法では動かせません")
        for other in font.getGlyphOrder():
            g = glyf[other]
            for part in g.components if g.isComposite() else []:
                # この数字を部品に使っている字は、見た目が変わらないように戻しておく。
                if part.glyphName == name:
                    part.x -= shift
        glyph.coordinates.translate((shift, 0))
        glyph.recalcBounds(glyf)
        hmtx[name] = (width, glyph.xMin)
    font.save(path)
    print(path, width)


for file in sys.argv[1:]:
    even(file)
