"""在打开岁予首页的设备上验证控件。依赖 adb、Pillow 和 numpy。"""
import argparse
import io
import json
import re
import subprocess
import xml.etree.ElementTree as ET
from datetime import datetime
from pathlib import Path

import numpy as np
from PIL import Image

PACKAGE = 'com.suiyu.debug'
MIN_RATIO = 4.5
MODES = {'跟随系统': 'AUTO', '浅色': 'LIGHT', '深色': 'DARK'}


def luminance(rgb):
    v = np.asarray(rgb, dtype=float) / 255
    linear = np.where(v <= 0.04045, v / 12.92, ((v + 0.055) / 1.055) ** 2.4)
    return linear @ [0.2126, 0.7152, 0.0722]


def measure(image, bounds):
    # 文字节点只覆盖字形和留白，加号只保留中心，避免玻璃外沿高光。
    x, y, right, bottom = bounds
    pixels = image[y:bottom, x:right].reshape(-1, 3)
    if len(pixels) < 100:
        raise ValueError(f'取样区域过小 {bounds}')
    bg = np.median(pixels, axis=0).round().astype(int)
    brightness = luminance(pixels)
    base = luminance(bg)
    # 按与局部底色的亮度差取最明显的 2% 笔画，取其中位色，排除抗锯齿边缘。
    core = np.argsort(abs(brightness - base))[-max(10, len(pixels) // 50):]
    fg = np.median(pixels[core], axis=0).round().astype(int)
    ink = luminance(fg)
    ratio = (max(ink, base) + 0.05) / (min(ink, base) + 0.05)
    return dict(bounds=bounds, foreground=fg.tolist(), background=bg.tolist(),
                contrast=round(float(ratio), 3), passed=bool(ratio >= MIN_RATIO))


class Device:
    def __init__(self, serial):
        self.serial = serial

    def adb(self, *args):
        return subprocess.check_output(['adb', '-s', self.serial, *args], timeout=60)

    def hierarchy(self):
        # 页面过渡时系统有时只返回 idle 超时消息。仅重取界面，不重复点击。
        end = b'</hierarchy>'
        for _ in range(3):
            raw = self.adb('exec-out', 'uiautomator', 'dump', '/dev/tty')
            if end in raw:
                return ET.fromstring(raw[:raw.index(end) + len(end)])
        raise RuntimeError('未收到完整界面树，请检查模拟器是否正在显示系统弹窗')

    def nodes(self):
        root = self.hierarchy()
        tags, texts = {}, {}
        for node in root.iter('node'):
            if node.get('package') != PACKAGE:
                continue
            rect = list(map(int, re.findall(r'\d+', node.get('bounds'))))
            if node.get('resource-id'):
                tags[node.get('resource-id')] = rect
            if node.get('text'):
                texts[node.get('text')] = rect
        # 只在模式分段栏内匹配，排除强调色等设置中的同名标签。
        bar = root.find(".//node[@resource-id='theme.mode']")
        if bar is not None and bar.get('package') == PACKAGE:
            for child in bar.iter('node'):
                label = child.get('text')
                if label in MODES:
                    rect = list(map(int, re.findall(r'\d+', child.get('bounds'))))
                    tags[MODES[label]] = texts[label] = rect
        if not tags:
            raise RuntimeError('请确认岁予调试版首页在前台且没有系统弹窗')
        return tags, texts

    def selected_mode(self):
        root = self.hierarchy()
        bar = root.find(".//node[@resource-id='theme.mode']")
        if bar is not None and bar.get('package') == PACKAGE:
            if bar.get('state-description') in MODES:
                return MODES[bar.get('state-description')]
            for node in bar.iter('node'):
                if 'true' in (node.get('selected'), node.get('checked')):
                    for label in node.iter('node'):
                        if label.get('text') in MODES:
                            return MODES[label.get('text')]
        raise RuntimeError('无法确认原始主题，未更改偏好')

    def tap(self, tag):
        tags, _ = self.nodes()
        x, y, right, bottom = tags[tag]
        self.adb('shell', 'input', 'tap', str((x + right) // 2), str((y + bottom) // 2))

    def capture(self, mode, out, page, names):
        tags, texts = self.nodes()
        raw = self.adb('exec-out', 'screencap', '-p')
        # 多显示器上的 screencap 会在二进制数据前输出警告。
        header = b'\x89PNG\r\n\x1a\n'
        if raw.startswith(b'[Warning] Multiple displays') and header in raw:
            raw = raw[raw.index(header):]
        if not raw.startswith(header):
            raise ValueError('截图未返回 PNG')
        with Image.open(io.BytesIO(raw)) as screenshot:
            screenshot.verify()
        image = np.asarray(Image.open(io.BytesIO(raw)).convert('RGB'))
        if (luminance(image[image.shape[0] // 2, 8]) > 0.5) != (mode == 'LIGHT'):
            raise RuntimeError('截图与期望明暗模式不一致，无法采信')
        checks = {key: texts[key] for key in names}
        if page == 'home':
            if texts['今天'][1] < tags['dock'][1]:
                raise RuntimeError('未找到底部导航文字')
            for tag, label in [('settings', '设置'), ('add', '＋')]:
                x, y, right, bottom = tags[tag]
                pad = (right - x) // 4
                checks[label] = [x + pad, y + pad, right - pad, bottom - pad]
        result = {key: measure(image, rect) for key, rect in checks.items()}
        (out / f'{mode}-{page}.png').write_bytes(raw)
        return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('serial')
    device = Device(parser.parse_args().serial)
    out = Path(__file__).resolve().parents[1] / 'build' / 'contrast' / datetime.now().strftime('%Y%m%d-%H%M%S')
    out.mkdir(parents=True)
    print(out, flush=True)
    results = {}
    device.tap('settings')
    device.tap('appearance')
    original = device.selected_mode()
    try:
        for mode in ['LIGHT', 'DARK']:
            device.tap(mode)
            samples = device.capture(mode, out, 'appearance', ['跟随系统', '浅色', '深色'])
            device.tap('back')
            device.tap('widgets')
            samples.update(device.capture(mode, out, 'widgets', ['组合', '2×2', '4×1', '4×2', '添加到桌面']))
            device.tap('back')
            device.tap('back')
            samples.update(device.capture(mode, out, 'home', ['今天', '日历']))
            results[mode] = samples
            for key, sample in samples.items():
                print(mode, key, sample['contrast'], flush=True)
            device.tap('settings')
            device.tap('appearance')
    finally:
        tags, _ = device.nodes()
        if 'settings' in tags:
            device.tap('settings')
        elif 'size0' in tags:
            device.tap('back')
        if 'appearance' in device.nodes()[0]:
            device.tap('appearance')
        device.tap(original)
        device.tap('back')
        device.tap('back')
    report = dict(serial=device.serial, sdk=device.adb('shell', 'getprop', 'ro.build.version.sdk').decode().strip(),
                  threshold=MIN_RATIO, samples=results)
    (out / 'contrast.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
    if not all(item['passed'] for mode in results.values() for item in mode.values()):
        raise SystemExit('部分控件未达到对比度目标')


if __name__ == '__main__':
    main()
