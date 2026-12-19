#!/usr/bin/env python3
"""从 CHANGELOG.md 提取指定版本的发布说明。

用法：python tools/release_notes.py v0.1.0 > release-notes.md
"""

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
HEADING = re.compile(r"^## \[(?P<version>[^\]]+)\] - (?P<date>\d{4}-\d{2}-\d{2})$")


def main() -> int:
    if len(sys.argv) != 2:
        print("用法：python tools/release_notes.py <vX.Y.Z>", file=sys.stderr)
        return 2
    tag = sys.argv[1].strip()
    version = tag[1:] if tag.startswith("v") else tag
    if not re.fullmatch(r"\d+\.\d+\.\d+", version):
        print(f"版本号格式应为 vX.Y.Z，当前为：{tag}", file=sys.stderr)
        return 1

    lines = (ROOT / "CHANGELOG.md").read_text(encoding="utf-8").splitlines()
    start = None
    for index, line in enumerate(lines):
        match = HEADING.match(line)
        if match and match.group("version") == version:
            start = index + 1
            break
    if start is None:
        print(
            f"CHANGELOG.md 中没有找到 {version} 的章节（应为 ## [{version}] - YYYY-MM-DD）",
            file=sys.stderr,
        )
        return 1

    body = []
    for line in lines[start:]:
        if re.match(r"^##\s", line) or re.match(r"^\[[^\]]+\]:\s*\S+", line):
            break
        body.append(line)
    notes = "\n".join(body).strip()
    if not notes:
        print(f"CHANGELOG.md 中 {version} 的章节内容为空", file=sys.stderr)
        return 1
    sys.stdout.buffer.write((notes + "\n").encode("utf-8"))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
