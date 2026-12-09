---
title: 第10.2阶段 正式架构基线核验总结（T01–T08）
phase: '10.2'
status: review-ready
overall_result: CONDITIONAL_PASS
date: '2026-12-09'
task: docs/06.upstream/phase10.2/Gorson-DataAgent-Phase10.2-Codex-Task-V2.1.md
output_dir: evidence/Phase10.2/2026-12-09/
---

# 第10.2阶段 正式架构基线核验总结

## 1. 任务与执行边界

- **目标**：在固定基线上只读核验 POC 结论、设计输入与上游源码，形成第 11 阶段的启动输入，不重复 POC 归总/归档/冻结。
- **基线**：正式工程 `dev@68494f1`；POC 经附注标签 `poc-v1.0`（`8093bd6a`）只读访问；上游基线 `27e7baa8`。
- **边界**：未修改业务代码、数据库、依赖版本、设计原件与验收证据；未执行 `git add/commit/push/merge`；未将 `poc` 合并到 `dev`；未进入第 11 阶段。全部写操作仅限 `evidence/Phase10.2/2026-12-09/`。
- **执行时间**：2026-12-09 18:05–18:33（Asia/Shanghai），任务书指定谷期窗口。

## 2. 总体结论

**CONDITIONAL_PASS**。固定基线、Tag 指向、POC 代码规模、脱敏证据、51 表候选结构与 108 项功能口径均核验成立，未发现阻断第 11 阶段的架构错误；存在 1 项高危、5 项中危设计偏差和 2 项高危上游安全缺口，须在功能实现前以修订建议/技术债条目关闭。

| 任务 | 内容 | 结果 |
|---|---|---|
| T01 | 前置检查与工作区保护 | PASS（受保护范围前后快照逐字节一致） |
| T02 | 冻结版本与证据核验 | PASS（Tag/32+50 文件/补丁哈希/测试证据一致） |
| T03 | 设计输入一致性 | CONDITIONAL_PASS（51 表口径成立；17 项偏差均给出修订建议） |
| T04 | 上游数据库结构盘点 | PASS（13 表/144 列/10 FK；运行时 3 表；安全缺口记录） |
| T05 | 复用矩阵与产品化边界 | CONDITIONAL_PASS（16/37→17/39、108 项复用结论成立） |
| T06 | 技术债与边界矩阵 | CONDITIONAL_PASS（TD-001–016 可追溯，新增 TD-017–019） |
| T07 | 第 11 阶段输入 | PASS（版本/模块/迁移/测试/门禁齐备） |
| T08 | 汇总与提交状态 | PASS（11 份交付物、无 Git 写操作） |

## 3. 关键数字核对

| 口径 | 声明 | 实测 | 结论 |
|---|---|---|---|
| 上游管理表 | 12（设计侧） | 13（`schema.sql`） | 不一致，D-02/P-02（高） |
| 上游列/FK | 未声明 | 144 列 / 10 FK（2 个 CASCADE） | 与 T04 清单一致 |
| 候选表/列/引用/FK | 51 / 未声明 / 138 / 0 | 51 / 521 / 138 / 0 | 三源一致（SQL、JSON、文档） |
| 调整/保留表 | 4 / 47 | 4 / 47 | 一致 |
| V0.1 表数 | 未并列 | 45（另 6 张 V0.2） | D-09/P-09（低） |
| 功能项 | 108（57/38/13） | 108（57/38/13） | 一致 |
| Graph 静态结构 | 16 节点/37 展开边 | 16/6 边+31 条件目标=37 | 一致 |
| POC Graph | 17 节点/39 展开边 | 17/7 边+32=39 | 一致（新增 FINANCIAL_METRIC_NODE） |
| POC 代码文件 | 32（15 改/17 增） | 32（15/17） | 一致 |
| POC 归档 | 50 份（42 MD/8 MMD） | 50/4,138 行 | 一致 |
| 补丁 | 331,441 B / `ae7968…` | 同值 | 一致 |
| 测试 | 1,814 / 0 失败 / 0 错误 / 0 跳过 | 同值（原始证据） | 一致 |

## 4. 主要发现

**设计偏差（D-01..D-17，详见 `design-consistency-review.md`）**
- 高：D-02 上游表 12→13，遗漏 `agent_datasource_tables`，波及 DB 文档、S3 复用矩阵、POC 冻结任务与 README。
- 中：D-01 ER 图引用名不存在（实际 `ER-00..07.dot`）；D-04 4 张调整表 `created_at` 非末列且无迁移说明；D-06 草稿/快照成员表 PK 与 UK 语义冲突；D-07 `fin_task` 可空 UK 在 MySQL 下失效；D-08 `fin_config_version` 种子与声明范围不符。
- 低：0 外键限定语、冗余 UK、45/51 表口径、README 索引、ADR 过时陈述、日志措辞、构建环境、文件名、validation 字段名、16/37 与 17/39 差异说明等 11 项。

**安全缺口（TD-017/018，详见 `reuse-and-technical-debt-matrix.md`）**
- TD-017：仅 `GET /api/stream/search` 要求认证，其余管理接口 `anyExchange().permitAll()`；API Key 开关关闭时旁路认证；重置 API Key 接口回显明文。
- TD-018：`datasource.password` 与 `model_config.api_key/proxy_password` 明文存储；`application.yml` 默认库口令；存量密钥明文比较。

**证据缺口（G-01..G-04）**
- S5 同题 SQL 原始日志缺失（POC-10 记 PARTIAL）；人工多轮/中途介入未完整验证；本地 119 个 POC 原始证据未入库；`graph-core` JAR 与 `SPRING_AI_CHAT_MEMORY` DDL 无本地来源（NOT_VERIFIED）。

**NOT_VERIFIED 汇总**：远端 `origin` 连通性（沙箱禁网）；上次定时任务 `schedule-4bbeecf0…` 状态（`schedule_not_found`）；`graph-core` JAR 内 DDL 原文；`SPRING_AI_CHAT_MEMORY` 完整 DDL；依赖许可证清单（未生成 SBOM）。以上均不阻断本阶段结论。

## 5. 交付物

`evidence/Phase10.2/2026-12-09/` 下 11 份：

1. `baseline-freeze.md` — 固定基线、Tag、提交差异、补丁与证据缺口。
2. `patch-verification.json` — 32/50 文件、补丁哈希、50/50 内容比对、测试证据。
3. `upstream-schema-inventory.md` — 13 表/144 列/10 FK、运行时表、实体-Mapper 映射、安全面。
4. `design-consistency-review.md` — 8 份设计输入与任务书一致性、D-01..D-17。
5. `reuse-and-technical-debt-matrix.md` — 图/功能/SQL 复用、TD-001..TD-019。
6. `design-revision-proposals.md` — P-01..P-19 修订建议（含优先级与落点）。
7. `phase11-inputs.md` — 版本、模块、迁移、测试验收、开放决策、启动门禁。
8. `protected-workspace-check.md` — 前后快照哈希与逐类核对。
9. `commit-status.md` — 冻结与 Git 状态、无写操作证据。
10. `verification-result.json` — 机读核验结果（整体 CONDITIONAL_PASS）。
11. `phase10.2-summary.md` — 本文件。

## 6. 评审建议

1. **先处理高危设计偏差**：勘误 D-02（12→13 表），同步 S3 复用矩阵、POC 冻结任务与 README。
2. **评审 4 张调整表**：D-04/D-06/D-07/D-08 对应 P-04/P-06/P-07/P-08，建议在第 11 阶段首迭代合并实施（TD-019）。
3. **功能开发前关闭 P0 安全项**：TD-017/018（P-17/P-18），包括默认拒绝、去除旁路、密钥不回显、凭证加密。
4. **启动门禁**：TD-001..006、015、016 关闭或批准例外；补齐 G-01/G-02 或改用第 11 阶段用例替代。
5. **保持基线只读**：`poc-v1.0` 作为回归对照，不合并、不修改；第 11 阶段从 `dev@68494f1` 另起分支。

## 7. 复现方式（只读）

- 基线/Tag：`git rev-parse HEAD`、`git cat-file -p poc-v1.0`、`git diff --name-status 0c9ee08 4b72626`、`git diff --stat 4b72626 'poc-v1.0^{commit}'`。
- 证据哈希：`Get-FileHash` 或 `sha256sum` 对 `evidence/S5/patches/s5-full.patch` 与 50 个归档文件；比对源为 POC 工作区 `evidence/security-review/file-review-manifest.json`。
- 结构：`sql/01-schema-candidate.sql`、`schema-model.json`、`sql/03-logical-reference-audit.sql`；上游 `data-agent-management/src/main/resources/sql/schema.sql`。
- 保护快照：清单与元数据保存在 `%TEMP%\dsh-phase102\`（会话临时目录），不随仓库提交。

## 8. 状态

- 评审状态：**review-ready**，等待人工评审。
- 下一步：由评审人确认修订建议与门禁；未启动第 11 阶段，未提交/推送任何变更。
