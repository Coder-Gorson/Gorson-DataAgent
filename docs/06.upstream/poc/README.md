---
title: 第10.1阶段 · POC 交付说明
type: poc-index
topic: 企业智能流水分析平台
status: 待执行
created: '2026-12-06'
version: '1.0'
tags:
- DataAgent
- POC
- Graph
- Financial
---

# 第10.1阶段 · POC 交付说明

## 使用方式

将 ZIP 解压至 Gorson-DataAgent 工程根目录（包含 docs/06-upstream/poc/），或保留在文档仓库并告知 Codex 绝对路径。该包不覆盖第08–10阶段文档及任何源码。第10-02 中独立金融 Graph 的候选方向暂停执行，以本次 POC 方案为准。先打开 Codex 任务文档，仅执行 S1 并反馈结果。

| 文档 | 用途 |
|---|---|
| [POC 实施方案](Gorson-DataAgent-POC-Plan-V1.0.md) | 验证假设、目标、边界、阶段门禁 |
| [Codex 分阶段任务](Gorson-DataAgent-POC-Codex-Tasks.md) | 每次只执行一个阶段 |
| [POC 验收标准](Gorson-DataAgent-POC-Acceptance.md) | POC-01–12、TC01–13、证据要求 |
| [POC 结果模板](Gorson-DataAgent-POC-Result.md) | 未执行的记录表 |
| `fixtures/transactions.csv` | 五笔模拟交易，同源数据 |
| `fixtures/01-poc-transactions.sql` | 专用 demo 库初始化候选脚本，需授权执行 |
| `fixtures/expected.json` | 独立预期结果，仅供测试断言 |
| `diagrams/` | 2张候选图纸及 DOT 源文件 |

所有正式文档提供 HTML 离线阅读版本。POC 图是目标设计，不是从本地代码逆向得到的实际拓扑。第11阶段在 P0 实测通过及架构修订评审前暂缓。无真实金融数据，无密钥，无自动执行脚本。
