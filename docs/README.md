# 文档索引

　　面向贡献者与维护者的文档。用户视角的功能说明与构建步骤在根目录 [README.md](../README.md)。

| 文档 | 讲什么 | 什么时候读 |
| --- | --- | --- |
| [ARCHITECTURE.md](ARCHITECTURE.md) | 实际工程结构：四模块分层、数据流、存储格式、提醒 / 桌面 / 备份实现 | 第一次读代码前 |
| [architecture.html](architecture.html) | 产品与架构设计评审稿（2026-12-17）：目标范围、交互草案、验收口径 | 想了解设计取舍时 |
| [CONTRIBUTING.md](../CONTRIBUTING.md) | 环境准备、常用命令、改动范围、提交前自检 | 准备提改动时 |
| [CHANGELOG.md](../CHANGELOG.md) | 版本变更记录 | 发版 / 查历史时 |

## 阅读顺序

1. [ARCHITECTURE.md](ARCHITECTURE.md) —— 先知道东西现在放在哪一层、数据怎么流
2. [architecture.html](architecture.html) —— 再看产品目标与取舍；其中尚未落地的部分见 ARCHITECTURE.md 的「与设计评审稿的差异」
3. [CONTRIBUTING.md](../CONTRIBUTING.md) —— 跑起来、改起来、自检

## 其它

- 协议：[LICENSE](../LICENSE)（声明与第三方组件清单）、[COPYING](../COPYING)（GPL-3.0 正文）
- 品牌资源：[icon/suiyu-1024.png](icon/suiyu-1024.png)、[icon/suiyu-512.png](icon/suiyu-512.png)、[icon/suiyu-mask-check.png](icon/suiyu-mask-check.png)（由 `tools/make_brand_assets.py` 生成）
- 工具：[tools/](../tools) 下的品牌图生成与对比度走查脚本
