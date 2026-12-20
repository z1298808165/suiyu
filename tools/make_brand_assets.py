"""从母稿 logo 生成岁予品牌图标资源。

用法：python tools/make_brand_assets.py <母稿.png>
- 应用图标背景统一为品牌暖珊瑚粉 #F27F83，前景线条为奶油白 #FFF9F5
- 生成 docs/icon/suiyu-1024.png / suiyu-512.png，应用内 app_logo、自适应图标前景/背景/单色层
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
if len(sys.argv) != 2:
    raise SystemExit("用法：python tools/make_brand_assets.py <母稿.png>")
SRC = Path(sys.argv[1])
if not SRC.is_file():
    raise SystemExit(f"找不到母稿文件：{SRC}")
CORAL = (0xF2, 0x7F, 0x83)
CREAM = (0xFF, 0xF9, 0xF5)
L = Image.Resampling.LANCZOS


def solid(alpha, rgb):
    out = np.zeros((*alpha.shape, 4), np.float32)
    out[:, :, 0] = rgb[0]
    out[:, :, 1] = rgb[1]
    out[:, :, 2] = rgb[2]
    out[:, :, 3] = np.clip(alpha, 0, 1) * 255
    return Image.fromarray(np.rint(out).astype(np.uint8), 'RGBA')


def resize_rgba(im, size):
    """分通道缩放 RGBA，避免透明边缘在非预乘缩放时产生杂色。"""
    r, g, b, a = im.split()
    return Image.merge('RGBA', tuple(ch.resize(size, L) for ch in (r, g, b, a)))


def glyph_alpha(src):
    """白线在珊瑚粉底上的覆盖度；只取圆角方块内部，去掉外侧白底与粉色阴影。"""
    a = np.asarray(src).astype(np.float32)
    h, w, _ = a.shape
    yy, xx = np.mgrid[:h, :w]
    inside = (xx > 140) & (xx < w - 140) & (yy > 140) & (yy < h - 140)
    # 底粉 G=103，白线 G≈249；阴影像素低于底色，自然为 0。
    alpha = np.clip((a[:, :, 1] - 120.0) / (238.0 - 120.0), 0, 1) * inside
    alpha[alpha < 0.06] = 0
    return alpha.astype(np.float32)


def main():
    src = Image.open(SRC).convert('RGB')
    assert src.size == (1254, 1254), src.size
    alpha = glyph_alpha(src)
    glyph = solid(alpha, CREAM)

    res = ROOT / 'app/src/main/res/drawable-nodpi'
    docs = ROOT / 'docs/icon'
    docs.mkdir(parents=True, exist_ok=True)

    # 1) 文档图标：透明底 + 圆角珊瑚粉方块 + 奶油白线条（匹配母稿轮廓，背景色统一为 #F27F83，四角保持透明）
    S = 4
    big = Image.new('RGBA', (src.width * S, src.height * S), (*CORAL, 0))
    tile_layer = Image.new('RGBA', big.size, (0, 0, 0, 0))
    ImageDraw.Draw(tile_layer).rounded_rectangle(
        (38 * S, 41 * S, 1215 * S, 1214 * S), radius=265 * S, fill=(*CORAL, 255))
    big.alpha_composite(tile_layer)
    big.alpha_composite(glyph.resize(big.size, L))
    master = resize_rgba(big, (1254, 1254))
    master1024 = resize_rgba(master, (1024, 1024))
    master1024.save(docs / 'suiyu-1024.png', optimize=True)
    resize_rgba(master1024, (512, 512)).save(docs / 'suiyu-512.png', optimize=True)

    # 2) 应用内方形 logo（AppLogo 运行时裁剪 26dp 圆角，因此画布四角也铺满品牌珊瑚粉）
    crop = (38, 38, 1216, 1216)  # 以方块中心裁 1178 正方形
    square = Image.new('RGBA', (1178, 1178), (*CORAL, 255))
    square.alpha_composite(glyph.crop(crop))
    square.convert('RGB').resize((512, 512), L).save(res / 'app_logo.webp', lossless=True, method=6)

    # 3) 自适应图标背景：纯暖珊瑚粉
    Image.new('RGB', (216, 216), CORAL).save(res / 'launcher_background.webp', lossless=True, method=6)

    # 4) 自适应图标前景 / 单色层：72dp 可见区内左右留白约 13.4dp（108 视口内最大半径 25.0），
    #    保证图形不顶满安全区、在圆形/圆角遮罩下都显得舒展。
    cx, cy = 629.0, 619.5
    yy, xx = np.where(alpha > 0.02)
    max_r = float(np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2).max())
    unit_per_px = 25.0 / max_r
    out_px = 486
    hi = out_px * 4
    scale_px = unit_per_px * out_px / 108.0  # 源像素 -> 输出像素
    inv = 1.0 / (scale_px * 4.0)  # 高分辨率画布像素 -> 源像素
    a = inv
    c = cx - 54.0 / unit_per_px
    e = cy - 54.0 / unit_per_px
    # PIL AFFINE: (a, b, c, d, e, f) 将输出坐标映射回输入坐标
    fg_hi = glyph.transform((hi, hi), Image.Transform.AFFINE, (a, 0, c, 0, a, e), resample=Image.Resampling.BICUBIC)
    fg = fg_hi.resize((out_px, out_px), L)
    fg.save(res / 'launcher_foreground.webp', lossless=True, method=6)
    fg.save(res / 'launcher_art.webp', lossless=True, method=6)

    # 5) 蒙版走查：圆形 / 圆角方形 / 应用内圆角
    bg = Image.open(res / 'launcher_background.webp').resize((486, 486), L).convert('RGBA')
    layer = bg.copy()
    layer.alpha_composite(fg)
    art = layer.crop((81, 81, 405, 405))  # 72dp 可见区
    canvas = Image.new('RGB', (1100, 390), '#27232d')
    for i, (radius, im) in enumerate([(162, art), (76, art), (88, Image.open(res / 'app_logo.webp'))]):
        mask = Image.new('L', (1296, 1296))
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, 1295, 1295), radius * 4, fill=255)
        canvas.paste(im.resize((324, 324), L), (21 + i * 366, 33), mask.resize((324, 324), L))
    canvas.save(docs / 'suiyu-mask-check.png')

    for p in [docs / 'suiyu-1024.png', docs / 'suiyu-512.png', res / 'app_logo.webp',
              res / 'launcher_background.webp', res / 'launcher_foreground.webp', res / 'launcher_art.webp']:
        im = Image.open(p)
        print(p.relative_to(ROOT), im.size, im.mode, p.stat().st_size)


if __name__ == '__main__':
    main()
