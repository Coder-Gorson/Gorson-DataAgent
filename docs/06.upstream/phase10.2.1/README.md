---
title: 第10.2.1阶段 V2.1 正式架构基线交付索引
type: index
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-09'
version: '2.1'
phase: 10.2.1
tags:
- DataAgent
- 金融科技
- 架构设计
---

# 第10.2.1阶段 V2.1 正式架构基线交付索引

## 1. 交付状态

第10.2 T01–T08 已完成并有条件通过，POC已固化为 `poc-v1.0`。本包按评审裁决修订正式架构，作为第11阶段待批准的输入；不是生产代码或迁移。采用同进程深度二开，108项功能（57/38/13）不变。上游13表145列10 FK；金融51表521列138本地逻辑引用、0物理FK（V0.1 45表、V0.2 6表）。保留19项技术债，物理模型不改。

## 2. 文档入口

| 文档 | HTML |
|---|---|
| [Gorson-DataAgent-ADR-10-POC-Baseline-V1.1](Gorson-DataAgent-ADR-10-POC-Baseline-V1.1.md) | [离线HTML](Gorson-DataAgent-ADR-10-POC-Baseline-V1.1.html) |
| [Gorson-DataAgent-Data-Flow-Design-V2.1](Gorson-DataAgent-Data-Flow-Design-V2.1.md) | [离线HTML](Gorson-DataAgent-Data-Flow-Design-V2.1.html) |
| [Gorson-DataAgent-Database-Design-V2.1](Gorson-DataAgent-Database-Design-V2.1.md) | [离线HTML](Gorson-DataAgent-Database-Design-V2.1.html) |
| [Gorson-DataAgent-Domain-Model-V2.1](Gorson-DataAgent-Domain-Model-V2.1.md) | [离线HTML](Gorson-DataAgent-Domain-Model-V2.1.html) |
| [Gorson-DataAgent-Phase10.2.1-Codex-Verification-Task-V1.0](Gorson-DataAgent-Phase10.2.1-Codex-Verification-Task-V1.0.md) | [离线HTML](Gorson-DataAgent-Phase10.2.1-Codex-Verification-Task-V1.0.html) |
| [Gorson-DataAgent-Phase10.2.1-Revision-Review-V2.1](Gorson-DataAgent-Phase10.2.1-Revision-Review-V2.1.md) | [离线HTML](Gorson-DataAgent-Phase10.2.1-Revision-Review-V2.1.html) |
| [Gorson-DataAgent-Phase11-Inputs-V2.1](Gorson-DataAgent-Phase11-Inputs-V2.1.md) | [离线HTML](Gorson-DataAgent-Phase11-Inputs-V2.1.html) |
| [Gorson-DataAgent-System-Architecture-V2.1](Gorson-DataAgent-System-Architecture-V2.1.md) | [离线HTML](Gorson-DataAgent-System-Architecture-V2.1.html) |
| [Gorson-DataAgent-Technical-Debt-Register-V2.1](Gorson-DataAgent-Technical-Debt-Register-V2.1.md) | [离线HTML](Gorson-DataAgent-Technical-Debt-Register-V2.1.html) |
| [Gorson-DataAgent-Upstream-Integration-Baseline-V2.1](Gorson-DataAgent-Upstream-Integration-Baseline-V2.1.md) | [离线HTML](Gorson-DataAgent-Upstream-Integration-Baseline-V2.1.html) |
| [Gorson-DataAgent-Version-Task-Design-V2.1](Gorson-DataAgent-Version-Task-Design-V2.1.md) | [离线HTML](Gorson-DataAgent-Version-Task-Design-V2.1.html) |

## 3. 模型、SQL和图纸

- [schema-model.json](schema-model.json)：完整51表候选，与V2.0字节一致。
- [01-schema-candidate.sql](sql/01-schema-candidate.sql)、[02-dictionary-catalog-demo.sql](sql/02-dictionary-catalog-demo.sql)、[03-logical-reference-audit.sql](sql/03-logical-reference-audit.sql)：原候选DDL、演示种子与全量只读对账均原样保留。
- [04-v01-logical-reference-audit-candidate.sql](sql/04-v01-logical-reference-audit-candidate.sql)：45表候选核查，未执行。
- diagrams/：原19对DOT/SVG，加2对安全边界图；HTML内嵌SVG，离线可读、A4打印。
- [validation.json](validation.json)：静态检查、数量和限制。

## 4. 安装与使用

将ZIP解压至正式工程根目录，新增 `docs/06.upstream/phase10.2.1/`。不覆盖旧 `phase10.2/` 文件，不修改 POC 分支。历史执行任务 `docs/06.upstream/phase10.2/Gorson-DataAgent-Phase10.2-Codex-Task-V2.1.md` 已完成；其前一版冻结任务亦仅留存，不再次执行。

先审阅本包裁决、ADR、总体架构及技术债登记册，然后让Codex执行本包修订核验任务；通过并经用户批准后启动第11阶段。原11份核验报告继续保留本地，不直接公开。暂不提交设计文档、不执行候选SQL。
