---
title: 第10.2.1阶段 Codex 修订核验任务 V1.0
type: verification-task
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-09'
version: '1.0'
phase: 10.2.1
tags:
- DataAgent
- 金融科技
- 架构设计
---

# 第10.2.1阶段 Codex 修订核验任务 V1.0

## 1. 任务与边界

在正式 `Gorson-DataAgent` 的 dev 工作区只读核验 `docs/06.upstream/phase10.2.1/`。原 `phase10.2/`、`evidence/Phase10.2/2026-12-09/`、原始本地证据和 POC tag 均不可修改。旧任务 `Gorson-DataAgent-Phase10.2-Codex-Task-V2.1.md` 已完成，不重复执行T01–T08。预期 dev 基线 `68494f10e59d6169167e564568b122fc24156079`；POC tag `poc-v1.0^{commit}` 解引用 `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`。记录实际状态，偏离预期则停止报告，不自动切换/修复或清理暂存区。

## 2. 核验清单

| 编号 | 核验任务 | 通过标准 |
|---|---|---|
| R01 | 前置与保护 | 记录HEAD、index hash、跟踪/未跟踪保护文件指纹；确认仅允许新增指定核验报告 |
| R02 | 上游静态统计 | 从固定SHA解析schema.sql：13表145列10 FK；agent_datasource_tables 5列1 FK，10个DELETE CASCADE（其中1个还含UPDATE CASCADE）；确认预设问题表。不能按错误的CREATE TABLE大小写计数漏表 |
| R03 | 全量候选一致性 | 51表/521列/138本地引用/0物理FK；V0.1 45、V0.2 6；schema-model.json及3原SQL与V2.0逐字节一致；字段、键、CHECK与数据库字典一致 |
| R04 | 45表候选核查 | 只读SQL的引用范围为45表；剔除V0.2关联；另有两个entity空值检查；不执行DDL或SQL |
| R05 | 设计裁决 | 逐项核对P01–P19；单D/S单T、可空Graph绑定、配置映射、AC07/S5独立、安全默认拒绝和密钥生命周期；不擅改原约束 |
| R06 | 交付一致性 | 每份MD/HTML标题、导航、相对链接、SVG/DOT、JSON、版本信息一致；原ER链接实际可访问；有工具则解析YAML/图纸，缺工具记录NOT_VERIFIED |
| R07 | 门禁与风险 | 19项债务有阶段/验收条件；不要求第11启动前编码关闭所有P0；未验证项如实保留；扫描拟公开新文档，不输出秘密值 |
| R08 | 保护与总结 | 前后HEAD、index及保护文件一致；只产生指定核验目录；不进入第11阶段 |

## 3. 输出

仅新增 `evidence/Phase10.2.1/` 下 `revision-verification.md`、`verification-result.json`、`protected-workspace-check.md`。逐项给出 PASS / CONDITIONAL_PASS / FAIL / NOT_VERIFIED、实际命令与依据；不将语法检查当作数据库运行验收。发现差异时给建议，不修改设计原件。报告可能包含本地信息，未经脱敏不公开。

## 4. 禁止操作

禁止 git add/commit/push/merge、修改源码/依赖/SQL/设计文件、运行候选DDL、接入真实数据、自动进入第11阶段。完成后停止，等待用户评审。
