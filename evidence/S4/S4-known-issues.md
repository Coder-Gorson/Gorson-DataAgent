---
title: "S4 已知问题与未验证事项"
stage: S4
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S4 已知问题与未验证事项

## 1. 未验证事项（NOT_RUN / PARTIAL）

| # | 事项 | 状态 | 影响 | 计划 |
| --- | --- | --- | --- | --- |
| 1 | 真实模型端到端（真实 Planner 生成金融计划、真实 Report 生成报告） | NOT_RUN | S4 受控集成使用 Mock LLM，不能等同真实模型 PASS | S5 执行 |
| 2 | 真实浏览器/前端 SSE 渲染、threadId、事件终态截图 | NOT_RUN | 仅验证服务端 SSE 事件结构与 done 映射（S2 有历史证据） | S5 执行 |
| 3 | 真实 `poc_transaction` 数据源链路（DatabaseUtil → 真实 Accessor → MySQL） | PARTIAL | 集成测试使用 Mock Accessor 返回 fixture；真实 DB 取数路径未在 S4 端到端跑通 | S5 在 POC 环境（Agent 5 / 数据源 3）执行 |
| 4 | 客户端取消/断流下的 checkpoint 清理与并发 | NOT_RUN | 有代码路径与单测，但无实网断流演练 | S5 或后续补测 |
| 5 | 多实例后端部署下的并发恢复 | NOT_RUN | 并发拒绝为进程内集合，跨实例无协调 | POC 单实例范围外；若部署多实例需另行设计 |
| 6 | 数据快照/自动回滚 | NOT_RUN（按 POC 约束不做） | 数据变化时终止并要求重新发起 | 正式阶段另行设计 |
| 7 | Checkpoint 审计化 | 不做 | Checkpoint 不等同金融审计记录 | 正式阶段另行设计 |

## 2. 实现层已知问题

| # | 问题 | 说明 | 缓解/影响 |
| --- | --- | --- | --- |
| 1 | MysqlSaver `saved_at` 秒级精度导致 checkpoint 排序并列不确定 | 上游缺陷；复现为人工审核恢复偶发从错误节点重放 | 已在 `GraphServiceImpl.handleHumanFeedback` 恢复时显式固定唯一暂停 checkpoint id（最小修复，无法唯一确定时退回默认）；仅覆盖人工审核恢复路径，其他恢复路径未改 |
| 2 | 金融报告首字延迟 | 报告需整体缓冲并校验后才流式输出 | 已接受（S4.6 允许）；普通报告仍为原流式 |
| 3 | 金融报告依赖 `{{metric:...}}` 引用协议 | 模型若不按协议引用将被拒绝并失败 | 属预期严格性；受控集成使用固定草稿验证 |
| 4 | 金融能力默认关闭 | 需服务端显式配置 `FINANCIAL_POC_ENABLED=true`（或配置文件）且授权 Agent/数据源 | S5 启动 POC 后端时需配置；生产 Java 不硬编码 |
| 5 | `application.yml` 内置 POC 授权值（Agent 5 / 数据源 3 / 表 / 期间 / 口径 / fixture） | 属服务端配置，不是硬编码 Java；部署到其他环境需替换 | 已在配置文件中，可覆盖；评审可见 |
| 6 | 金融指标 fixture 为受控测试数据 | 生产代码不读 fixture；单测从 `expected.json` 断言 | 真实数据需 S5 用 Agent5/数据源3 验证 |
| 7 | 集成测试依赖本机 MySQL（`s4_checkpoint` 库、`S4_CHECKPOINT_DB_*` 环境变量） | 不在默认 `mvn verify` 内（failsafe `-Pintegration` 执行） | 提供 `logs/` 与执行命令；S5 换环境需准备等价库 |
| 8 | `PromptConstantTest` 模板变量契约清单被更新 | planner 模板新增变量后的必然适配 | 断言强度未降；已在变更清单披露 |
| 9 | 普通 Agent / SQL-only 模式不得执行金融节点 | 由 Executor 校验 + 工具白名单 + Planner 契约三重限制 | S4 已测：能力关闭时金融计划被拒绝 |
| 10 | 金融计划暂不允许混入 Python、每计划仅一个金融步骤 | 按 S4 范围限制 | 由 `validateFinancialPlan` 拒绝并回 Planner 修复 |

## 3. 上游缺陷（按用户要求暂不主动修复）

| # | 缺陷 | S4 处理 |
| --- | --- | --- |
| 1 | 人工审核超限 END 不匹配 | 未修复；S4 未触发该路径阻断 |
| 2 | Python fallback 未显式复位 | 未修复；金融计划禁止 Python，不影响本次 POC 主链 |
| 3 | 原有 SQL 输出混入 Prompt 示例 | 未修复；非金融路径回归测试通过 |
| 4 | MysqlSaver 秒级 `saved_at` 排序歧义 | **阻断 S4.7 验证**，已记录复现证据并做最小修复（见 [S4-checkpoint-verification.md](S4-checkpoint-verification.md) §5），未扩大重构 |

## 4. 风险与 S5 前置条件

- S5 必须使用真实 POC 环境（Agent 5、数据源 3、`poc_transaction`、fixture POC-202601-v1）重新执行端到端验收，不能复用 S4 受控结论代替。
- S5 首页问题需观察真实模型对 `financial_metrics` 协议的遵循度与报告 `{{metric:...}}` 引用质量；失败时应修复 Prompt/协议而非放宽 Java 校验。
- S5 需准备 MySQL（checkpoint 库）与既有中间件；确认 `FINANCIAL_POC_ENABLED` 与授权配置。
- 若 S5 发现多实例部署需求，需要新增跨实例互斥（当前仅进程内拒绝）。

## 5. 结论

以上问题均不构成 S4 受控验收失败；S4 交付可进入技术评审。真实模型与浏览器端到端验收按计划留待 S5，不自动进入。
