"""随手账 · 体素美学应用图标生成器

单一几何源 → 同时输出：
  * SVG（完整 / 前景 / 背景 / 单色 / 商店裁切）
  * Android 自适应图标 VectorDrawable（背景 / 前景 / 单色主题图标）
所有坐标基于 Android 自适应图标的 108×108 画布，安全区为中心直径 66 的圆。

视觉语言直接取自 0.2.7「方案 A · 连续曲线体素」样例前端：
  暖纸底 + 16px 方格纸网格、#1D2530 粗墨线描边、实心挤出底座、
  海岸蓝主色 #00687A / #ABEDFF、收入绿 / 支出橙体素块、连续曲线（超椭圆）圆角。
"""
from __future__ import annotations

import math
import os
from pathlib import Path

OUT = Path(__file__).resolve().parent
S = 108.0

# ---------- 体素设计令牌（coastal light） ----------
INK = "#1D2530"
PAPER = "#F4F3EC"
GRID = "#1C2230"
TEAL_TOP = "#ABEDFF"     # chip
TEAL_LEFT = "#00687A"    # primary
TEAL_RIGHT = "#004E5C"   # onChip（更深一阶，作为背光面）
TEAL_DEEP = "#003944"    # primaryExt（挤出）
ORANGE = ("#FDBA74", "#F97316", "#EA580C")
GREEN = ("#34D399", "#10B981", "#059669")
WHITE = "#FFFFFF"

K = math.cos(math.radians(30))


def cube(cx: float, cy: float, s: float) -> dict[str, tuple[float, float]]:
    k = K * s
    return {
        "T": (cx, cy - s), "L1": (cx - k, cy - s / 2), "R1": (cx + k, cy - s / 2),
        "C": (cx, cy), "L2": (cx - k, cy + s / 2), "R2": (cx + k, cy + s / 2),
        "B": (cx, cy + s),
    }


def lerp(a, b, t):
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)


def add(a, b):
    return (a[0] + b[0], a[1] + b[1])


def sub(a, b):
    return (a[0] - b[0], a[1] - b[1])


def mul(a, t):
    return (a[0] * t, a[1] * t)


def norm(a):
    l = math.hypot(*a)
    return (a[0] / l, a[1] / l)


def f(v: float) -> str:
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return s if s not in ("-0", "") else "0"


def poly_d(pts) -> str:
    return "M" + " L".join(f"{f(x)},{f(y)}" for x, y in pts) + " Z"


def line_d(a, b) -> str:
    return f"M{f(a[0])},{f(a[1])} L{f(b[0])},{f(b[1])}"


class Layer:
    """有序图元列表；每个图元 = 一条 path，可填充 / 描边。"""

    def __init__(self):
        self.items: list[dict] = []

    def fill(self, d, color, alpha=1.0, mono=None):
        self.items.append(dict(d=d, fill=color, fa=alpha, mono=mono))

    def stroke(self, d, color, width, alpha=1.0, mono=None):
        self.items.append(dict(d=d, stroke=color, sw=width, sa=alpha, mono=mono))

    def both(self, d, fillc, strokec, width, mono=None):
        self.items.append(dict(d=d, fill=fillc, fa=1.0, stroke=strokec, sw=width, sa=1.0, mono=mono))


# ---------- ¥ 字形（单位方格内，由粗笔画四边形组成） ----------
def seg(p0, p1, w):
    d = norm(sub(p1, p0))
    n = (-d[1] * w / 2, d[0] * w / 2)
    return [add(p0, n), add(p1, n), sub(p1, n), sub(p0, n)]


def yen_glyph(w=0.15):
    j = (0.5, 0.52)
    shapes = [
        seg((0.17, 0.08), j, w),
        seg((0.83, 0.08), j, w),
        seg((0.5, 0.46), (0.5, 0.94), w),
        seg((0.24, 0.6), (0.76, 0.6), w * 0.9),
        seg((0.24, 0.78), (0.76, 0.78), w * 0.9),
    ]
    return shapes


def map_top_face(c, u, v, inset=0.13):
    """把字形坐标 (u 向右, v 向下) 投影到立方体顶面。
    字形右 → T→R1 边方向，字形下 → T→L1 方向（沿右前棱阅读）。"""
    T, R1, L1 = c["T"], c["R1"], c["L1"]
    uu = inset + (1 - 2 * inset) * u
    vv = inset + (1 - 2 * inset) * v
    return add(T, add(mul(sub(R1, T), uu), mul(sub(L1, T), vv)))


# ---------- 构图 ----------
def intersect(p, dp, q, dq):
    """直线 p + t·dp 与 q + r·dq 的交点。"""
    den = dp[0] * dq[1] - dp[1] * dq[0]
    t = ((q[0] - p[0]) * dq[1] - (q[1] - p[1]) * dq[0]) / den
    return add(p, mul(dp, t))


def face_map(o, ex, ey):
    """面坐标 (u, v) ∈ [0,1]² → 屏幕坐标；o 为原点，ex/ey 为两条边终点。"""
    return lambda u, v: add(o, add(mul(sub(ex, o), u), mul(sub(ey, o), v)))


def draw_cube(fg: Layer, c, cols, sw_out, sw_in, spec=True, spec_off=1.3):
    T, L1, R1, C, L2, R2, B = (c[k] for k in ("T", "L1", "R1", "C", "L2", "R2", "B"))
    fg.fill(poly_d([L1, C, B, L2]), cols[1], mono=0.62)
    fg.fill(poly_d([C, R1, R2, B]), cols[2], mono=0.42)
    fg.fill(poly_d([T, R1, C, L1]), cols[0], mono=0.22)
    if spec:
        n = norm(sub(C, T))
        fg.stroke(line_d(add(lerp(L1, T, 0.2), mul(n, spec_off)), add(lerp(L1, T, 0.8), mul(n, spec_off))),
                  WHITE, 1.0, 0.85, mono=0.0)
    return T, L1, R1, C, L2, R2, B


def outline_cube(fg: Layer, pts, sw_out, sw_in):
    T, L1, R1, C, L2, R2, B = pts
    fg.stroke(line_d(L1, C) + " " + line_d(C, R1) + " " + line_d(C, B), INK, sw_in, mono=1.0)
    fg.stroke(poly_d([T, R1, R2, B, L2, L1]), INK, sw_out, mono=1.0)


def build():
    bg = Layer()
    fg = Layer()

    # 背景：暖纸 + 方格纸网格（与 App 16px 网格同比例：108 / 12 = 9）
    bg.fill(poly_d([(0, 0), (S, 0), (S, S), (0, S)]), PAPER)
    grid = []
    step = 9
    for i in range(1, 12):
        p = i * step
        grid.append(line_d((p, 0), (p, S)))
        grid.append(line_d((0, p), (S, p)))
    bg.stroke(" ".join(grid), GRID, 0.45, 0.075)

    # ===== 主体：海岸蓝「体素账本盒」 =====
    s = 20.5
    main = cube(54.0, 63.0, s)
    T, L1, R1, C, L2, R2, B = (main[k] for k in ("T", "L1", "R1", "C", "L2", "R2", "B"))

    # 地面硬投影（UI 实心挤出底座语言）
    off = (3.6, 2.6)
    fg.fill(poly_d([add(p, off) for p in (L2, C, R2, B)]), INK, 0.2, mono=0.0)

    draw_cube(fg, main, (TEAL_TOP, TEAL_LEFT, TEAL_RIGHT), 2.3, 1.9, spec=True, spec_off=1.8)

    # 右侧面：三层体素砖（账页叠放）
    layers, hls = [], []
    for t in (1 / 3, 2 / 3):
        layers.append(line_d(lerp(C, B, t), lerp(R1, R2, t)))
    for t in (0.0, 1 / 3, 2 / 3):
        a, b = add(lerp(C, B, t), (0, 1.35)), add(lerp(R1, R2, t), (0, 1.35))
        hls.append(line_d(lerp(a, b, 0.14), lerp(a, b, 0.88)))
    fg.stroke(" ".join(hls), WHITE, 1.0, 0.22, mono=0.0)
    fg.stroke(" ".join(layers), INK, 1.3, mono=1.0)

    # 左侧面：浮雕 ¥（竖直笔画保持竖直，小尺寸下更易读）
    left = face_map(L1, C, L2)   # u: L1→C，v: L1→L2
    inset_u, inset_v = 0.17, 0.13
    glyph = yen_glyph(0.2)
    proj = [[left(inset_u + (1 - 2 * inset_u) * u, inset_v + (1 - 2 * inset_v) * v) for (u, v) in shp]
            for shp in glyph]
    depth = mul(norm(sub(C, L1)), 1.25)   # 沿面向右下的厚度
    depth = add(depth, (0, 0.45))
    fg.fill(" ".join(poly_d([add(p, depth) for p in shp]) for shp in proj), INK, mono=1.0)
    fg.fill(" ".join(poly_d(shp) for shp in proj), TEAL_TOP, mono=1.0)
    # 左侧面顶部内高光
    a, b = add(L1, (0, 1.35)), add(C, (0, 1.35))
    fg.stroke(line_d(lerp(a, b, 0.12), lerp(a, b, 0.86)), WHITE, 1.0, 0.38, mono=0.0)

    # 顶面：体素插槽（方块即将落入）
    top = face_map(T, R1, L1)    # u: T→R1，v: T→L1
    h0, h1 = 0.3, 0.7
    HT, HR, HC, HL = top(h0, h0), top(h1, h0), top(h1, h1), top(h0, h1)
    hd = s * 0.2
    fg.fill(poly_d([HT, HR, HC, HL]), TEAL_DEEP, mono=1.0)
    down = (0, hd)
    # 内后左壁（朝右前 → 用暗面色）
    bl = intersect(add(HT, down), sub(HL, HT), HL, sub(HC, HL))
    fg.fill(poly_d([HL, HT, add(HT, down), bl]), TEAL_RIGHT, mono=0.62)
    # 内后右壁（朝左前 → 用亮面色）
    br = intersect(add(HT, down), sub(HR, HT), HR, sub(HC, HR))
    fg.fill(poly_d([HT, HR, br, add(HT, down)]), TEAL_LEFT, mono=0.42)
    fg.stroke(line_d(HT, add(HT, down)), INK, 1.2, mono=1.0)
    fg.stroke(poly_d([HT, HR, HC, HL]), INK, 1.7, mono=1.0)

    outline_cube(fg, (T, L1, R1, C, L2, R2, B), 2.3, 1.9)

    # ===== 「随手记一笔」：正在落入插槽的橙色体素 =====
    ss = 7.4
    small = cube(54.0, 29.5, ss)
    # 落点阴影：投在插槽上
    sh = [top(0.5 + (u - 0.5) * 0.92, 0.5 + (v - 0.5) * 0.92) for (u, v) in ((h0, h0), (h1, h0), (h1, h1), (h0, h1))]
    fg.fill(poly_d(sh), "#000000", 0.28, mono=0.0)
    pts = draw_cube(fg, small, ORANGE, 2.0, 1.6, spec=True, spec_off=1.25)
    outline_cube(fg, pts, 2.0, 1.6)

    # 速度线
    k = K * ss
    ticks = [
        line_d((54 - k - 3.4, 22.8), (54 - k - 3.4, 28.6)),
        line_d((54 + k + 3.4, 22.8), (54 + k + 3.4, 28.6)),
    ]
    fg.stroke(" ".join(ticks), INK, 1.6, mono=1.0)

    return bg, fg


# ---------- 输出 ----------
def svg_items(layer: Layer, mono_color: str | None = None) -> str:
    out = []
    for it in layer.items:
        if mono_color is not None:
            m = it.get("mono")
            if m is None or m == 0:
                continue
        attrs = [f'd="{it["d"]}"']
        if "fill" in it:
            if mono_color is not None:
                attrs.append(f'fill="{mono_color}" fill-opacity="{it["mono"]}"')
            else:
                attrs.append(f'fill="{it["fill"]}"')
                if it["fa"] < 1:
                    attrs.append(f'fill-opacity="{it["fa"]}"')
        else:
            attrs.append('fill="none"')
        if "stroke" in it:
            col = mono_color if mono_color is not None else it["stroke"]
            attrs.append(f'stroke="{col}" stroke-width="{it["sw"]}" stroke-linejoin="round" stroke-linecap="round"')
            sa = it["mono"] if mono_color is not None else it["sa"]
            if sa < 1:
                attrs.append(f'stroke-opacity="{sa}"')
        out.append("  <path " + " ".join(attrs) + "/>")
    return "\n".join(out)


def svg_doc(body: str, viewbox="0 0 108 108", size=1024, clip_squircle=False) -> str:
    vb = [float(x) for x in viewbox.split()]
    defs = ""
    open_g, close_g = "", ""
    if clip_squircle:
        d = squircle_d(vb[0], vb[1], vb[2], vb[3], vb[2] * 0.235)
        defs = f'<defs><clipPath id="sq"><path d="{d}"/></clipPath></defs>'
        open_g, close_g = '<g clip-path="url(#sq)">', "</g>"
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="{viewbox}">\n'
        f"{defs}{open_g}\n{body}\n{close_g}</svg>\n"
    )


def squircle_d(x, y, w, h, r, s=0.74):
    """与 App 内 Compose SquircleShape(cornerRadius, smoothing) 相同的连续曲线圆角。"""
    half = min(w, h) / 2
    p = min(r * (1 + 0.34 * s), half)
    c = p * (0.44 - 0.27 * s)
    X, Y = x, y
    return (
        f"M{f(X + p)},{f(Y)} L{f(X + w - p)},{f(Y)} C{f(X + w - c)},{f(Y)} {f(X + w)},{f(Y + c)} {f(X + w)},{f(Y + p)} "
        f"L{f(X + w)},{f(Y + h - p)} C{f(X + w)},{f(Y + h - c)} {f(X + w - c)},{f(Y + h)} {f(X + w - p)},{f(Y + h)} "
        f"L{f(X + p)},{f(Y + h)} C{f(X + c)},{f(Y + h)} {f(X)},{f(Y + h - c)} {f(X)},{f(Y + h - p)} "
        f"L{f(X)},{f(Y + p)} C{f(X)},{f(Y + c)} {f(X + c)},{f(Y)} {f(X + p)},{f(Y)} Z"
    )


def vd_doc(layer: Layer, mono=False) -> str:
    out = [
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- 由 design/app-icon/generate_icon.py 生成，请勿手改 -->",
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    android:width="108dp"',
        '    android:height="108dp"',
        '    android:viewportWidth="108"',
        '    android:viewportHeight="108">',
    ]
    for it in layer.items:
        m = it.get("mono")
        if mono and (m is None or m == 0):
            continue
        a = [f'android:pathData="{it["d"]}"']
        if "fill" in it:
            a.append(f'android:fillColor="{"#FFFFFFFF" if mono else it["fill"]}"')
            fa = m if mono else it["fa"]
            if fa < 1:
                a.append(f'android:fillAlpha="{fa}"')
        if "stroke" in it:
            a.append(f'android:strokeColor="{"#FFFFFFFF" if mono else it["stroke"]}"')
            a.append(f'android:strokeWidth="{it["sw"]}"')
            a.append('android:strokeLineJoin="round"')
            a.append('android:strokeLineCap="round"')
            sa = m if mono else it["sa"]
            if sa < 1:
                a.append(f'android:strokeAlpha="{sa}"')
        out.append("    <path\n        " + "\n        ".join(a) + " />")
    out.append("</vector>")
    return "\n".join(out) + "\n"


ADAPTIVE = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
"""


def main():
    bg, fg = build()
    svg = OUT / "svg"
    svg.mkdir(exist_ok=True)
    full = svg_items(bg) + "\n" + svg_items(fg)
    (svg / "icon_full_108.svg").write_text(svg_doc(full), encoding="utf-8")
    (svg / "icon_foreground.svg").write_text(svg_doc(svg_items(fg)), encoding="utf-8")
    (svg / "icon_background.svg").write_text(svg_doc(svg_items(bg)), encoding="utf-8")
    # 商店 / 展示用：裁出中心 80×80 可见区
    (svg / "icon_store_square.svg").write_text(svg_doc(full, viewbox="14 14 80 80"), encoding="utf-8")
    (svg / "icon_squircle.svg").write_text(svg_doc(full, viewbox="14 14 80 80", clip_squircle=True), encoding="utf-8")
    mono_body = svg_items(fg, mono_color="#1D2530")
    (svg / "icon_monochrome.svg").write_text(svg_doc(mono_body), encoding="utf-8")

    res = OUT / "android-res"
    (res / "drawable").mkdir(parents=True, exist_ok=True)
    (res / "mipmap-anydpi-v26").mkdir(parents=True, exist_ok=True)
    (res / "drawable" / "ic_launcher_background.xml").write_text(vd_doc(bg), encoding="utf-8")
    (res / "drawable" / "ic_launcher_foreground.xml").write_text(vd_doc(fg), encoding="utf-8")
    (res / "drawable" / "ic_launcher_monochrome.xml").write_text(vd_doc(fg, mono=True), encoding="utf-8")
    (res / "mipmap-anydpi-v26" / "ic_launcher.xml").write_text(ADAPTIVE, encoding="utf-8")
    (res / "mipmap-anydpi-v26" / "ic_launcher_round.xml").write_text(ADAPTIVE, encoding="utf-8")
    print("ok", OUT)


if __name__ == "__main__":
    main()
