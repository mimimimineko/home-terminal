"""路線記号と駅番号の書体を作る。

鉄道会社の標識の書体は売り物なので入れられない。形の近い、配ってよい書体(SIL Open Font License)を会社ごとに選び、
英大文字と数字だけを抜き出す。どの書体でも文字の高さが字の大きさの 0.7 倍になり、上下の余白が同じになるようにそろえる。
「予約された書体名」を持つものがあるので、名前は変える。

使い方: pip install fonttools brotli
        python3 tools/sign_fonts.py <npm の @fontsource を展開したフォルダ>
        (例: npm pack @fontsource/mukta を展開した package を <フォルダ>/mukta/package に置く)
"""
import glob
import shutil
import string
import sys
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont

ROOT = Path(__file__).resolve().parent.parent
# 出す名前: (もとの書体, 太さ)
FONTS = {
    "sign_hind": ("hind", 700),
    "sign_mukta": ("mukta", 800),
    "sign_spartan": ("league-spartan", 800),
    "sign_jost": ("jost", 700),
    "sign_play": ("play", 700),
    "sign_roboto": ("roboto-condensed", 700),
    "sign_maven": ("maven-pro", 800),
    "sign_barlow": ("barlow", 700),
}
CAP = 0.7

source = Path(sys.argv[1])
for name, (family, weight) in FONTS.items():
    package = source / family / "package"
    font = TTFont(package / "files" / f"{family}-latin-{weight}-normal.woff2")
    font.flavor = None
    options = subset.Options()
    options.hinting = False
    options.layout_features = ["kern"]
    options.name_IDs = [0, 13, 14]
    options.notdef_outline = True
    cutter = subset.Subsetter(options)
    cutter.populate(text=string.ascii_uppercase + string.digits)
    cutter.subset(font)
    glyphs = font.getGlyphSet()
    from fontTools.pens.boundsPen import BoundsPen

    pen = BoundsPen(glyphs)
    glyphs[font.getBestCmap()[ord("H")]].draw(pen)
    height = pen.bounds[3]
    font["head"].unitsPerEm = round(height / CAP)
    # 大文字のまん中が、行のまん中に来るようにする。
    above = round(height * 1.1)
    below = round(height * 0.1)
    hhea, os2 = font["hhea"], font["OS/2"]
    hhea.ascent, hhea.descent, hhea.lineGap = above, -below, 0
    os2.sTypoAscender, os2.sTypoDescender, os2.sTypoLineGap = above, -below, 0
    os2.usWinAscent, os2.usWinDescent = above, below
    title = "Luma " + name.replace("_", " ").title()
    for id, text in ((1, title), (2, "Regular"), (4, title), (6, title.replace(" ", ""))):
        font["name"].setName(text, id, 3, 1, 0x409)
    font.save(ROOT / "app/src/main/res/font" / f"{name}.ttf")
    shutil.copy(package / "LICENSE", ROOT / "third_party/fonts" / f"{family.replace('-', '')}-OFL.txt")
