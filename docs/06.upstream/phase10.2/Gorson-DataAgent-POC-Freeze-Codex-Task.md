---
title: Gorson-DataAgent POC 固化与本地核验任务
type: implementation-task
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-08'
version: '1.0'
phase: '10.2'
tags:
- DataAgent
- 金融科技
- 架构设计
---

# Gorson-DataAgent POC 固化与本地核验任务 V1.0

## 执行范围

本任务仅做 POC 成果固化与只读基线核验，不开发正式功能、不执行第11阶段选型、不改正式 dev。用户可在 Codex 中逐项执行。当前没有授权推送或合并；本地里程碑提交仅在用户明确允许后执行。

正式工程：`D:/workspace/self_study/Gorson-DataAgent`。实验工程：`D:/workspace/self_study/Gorson-DataAgent-poc`。固定上游：`27e7baa85db868a7364a977031f8f705d5988f1c`。实验分支 `poc/financial-node-integration`。

## 1. 保护与停止自动续跑

核对实验工程路径、Git HEAD、分支及状态，保存正式dev的HEAD、暂存清单、未跟踪参考资料哈希；不要打印参考资料内容或密码。检查报告中的本地续跑任务 `schedule-4bbeecf0-b64d-4b8b-9297-d166a7746632` 是否仍存在及active；仅在用户授权且任务身份确认后关闭。避免已验收源码被自动修改。保留旧证据，不清理target或容器。

## 2. 校验补丁

检查 `evidence/S5/patches/s5-full.patch` 字节数331441、SHA256 `ae7968233f551b4b3a8f8705a9b2ba226befa1600fa75185471228a3042bf1ea`、32个路径（17新增15修改），使用 Git diff 和 untracked 清单核对当前实验工程。当前补丁应能 `git apply --reverse --check`；在单独临时干净固定SHA工作区执行正向 `git apply --check`（不修改正式工程），如有差异先报告原因，禁止覆盖。检查所有新增文件均在补丁内，禁将构建产物和凭证纳入版本控制。保存测试、patch、sha、清单至持久目录。

## 3. 凭证及配置检查

检查本地 `application.yml`、启动脚本、证据及 patch 中是否包含有效密码、token、模型密钥、机器私有配置；输出仅脱敏路径和问题类型，不输出密钥值。若有凭证泄漏风险，停止提交并报告，不能静默改变已验收代码。POC固定fixture/本机配置保留实验范围，正式产品不可照搬。

## 4. 本地里程碑（需要用户明确批准）

只有步骤1–3通过且用户授权后，按核对过的路径显式暂存32个文件，核对 staged 差异和无密钥，再执行：

```bash
git commit -m "feat(poc): validate financial node integration with DataAgent workflow"
git rev-parse HEAD
git status --short
```

不使用 `git add .`，不强推、不merge、不cherry-pick到dev、不上传密钥或本机证据。提交后记录完整 SHA、tree hash、parent SHA 和差异清单。可选建立本地tag需另行确认；若未批准提交，明确保持UNCOMMITTED，并保留patch可复现证据。

## 5. 第11阶段前只读核验

基于固定源码 `data-agent-management/src/main/resources/sql/schema.sql`、Mapper/Entity/Service及原MysqlSaver，核对上游12管理表、运行表、主键类型、消息/会话创建与删除生命周期、外键/级联关系、上游认证和权限入口。读取S3原reuse-matrix，逐项核查V2候选绑定字段；不要修改源码或数据库。核对 actual POM/锁文件和许可证路径；版本选择留第11阶段。原S5同题SQL日志缺失的情况记录为证据缺口，不伪造文件。若权限不够，报告未验证项。

## 6. 交付

写入 `evidence/Phase10.2/`：baseline-freeze.md、patch-verification.json、upstream-schema-inventory.md、protected-workspace-check.md、commit-status.md。不要保存明文密码。列出是否已固化、实际SHA、任何阻塞以及第11阶段输入。正式工作区原代码及原暂存区不得改变。完成后停止，等待评审。
