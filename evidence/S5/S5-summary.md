---
title: S5 端到端与回归总结
stage: S5
status: completed
date: 2026-12-07
baseline_sha: 27e7baa85db868a7364a977031f8f705d5988f1c
experiment_workspace: D:/workspace/self_study/Gorson-DataAgent-poc
---

# S5 端到端与回归总结

## 1. 范围与结论

S5 在 S4.9 全部整改通过后执行，目标是使用**真实模型、真实后端、真实 MySQL、真实前端浏览器**完成金融节点最小化扩展的端到端验收与回归。

结论摘要：

- 真实模型 Planner 能够生成金融计划（`FINANCIAL_METRIC_NODE` + `REPORT_GENERATOR_NODE`），字段受服务端严格校验；
- 六项金融指标（M001/M002/M011/M012/M013/M028）与 fixture 真值一致，金额由 Java `BigDecimal` 计算并以十进制字符串回写 `step_N` 结果；
- SQL 与金融节点可在**同一原 Graph** 中混合执行（SQL→金融→Report、金融→SQL→Report）；
- 原 ReportGenerator、SSE、原前端 Nuxt UI 均被复用；金融报告金额由 Java 从已验证指标结果确定性渲染，未发现未绑定金额或占位符残留；
- 人工审核暂停/恢复、双重恢复拒绝、变异数据重算、能力关闭拒绝、普通 SQL 回归均通过；
- 全量 Maven `clean verify`：**1814 tests / 0 Failures / 0 Errors / 0 Skipped**，Checkstyle 0、Spotless clean、JaCoCo 门禁通过；
- POC-01～POC-10 全部 PASS，POC-11 PASS，POC-12 PARTIAL（人工反馈 PASS，多轮上下文串用限制记录）。

## 2. 执行环境

详见 [S5-environment.md](S5-environment.md)。核心：

| 项 | 值 |
| --- | --- |
| 后端 | POC jar（`data-agent-management`），`http://127.0.0.1:8065`，金融能力 `FINANCIAL_POC_ENABLED=true` |
| 前端 | `data-agent-frontend-nuxt` Nuxt dev，`http://127.0.0.1:3000`，API 代理指向 8065 |
| 数据库 | MySQL 容器 `mysql8`；`dataagent_poc_mgmt`（管理库，含 Graph/会话/模型配置）、`dataagent_poc_demo`（POC 业务库） |
| 模型 | SiliconFlow `deepseek-ai/DeepSeek-V3.2`（CHAT）、`BAAI/bge-m3`（EMBEDDING），Key 未落盘 |
| 浏览器 | Edge 158 headless + CDP（自动化脚本 `target/s4-logs/s5-browser-e2e.mjs`） |
| 构建 | WSL2 Ubuntu + JDK 21.0.13.1 + Maven 3.9.15（`settings-gorson.xml`，本地仓库 D:/maven_repository_gorson） |

## 3. S4.9 整改闭环

S5 开始前 S4.9 六项整改全部关闭，证据见 `evidence/S4.9/`：

- CR-01 报告金额语义绑定（结构化校验 + 确定性渲染）；
- CR-02 Checkpoint 恢复确定性（唯一暂停点解析、明确拒绝、并发守卫）；
- CR-03 数据源身份绑定（服务端 allowlist + 实际 Accessor 连接四元组校验）；
- CR-05 指标协议与数据边界（单/双/六指标组合、零证据语义、严格日期与行数上限）；
- S4.9-06 混合计划受控集成测试与回归。

S5 相对 S4.9 的代码增量仅一处：`FinancialResultAdapter` 归属校验中移除对**指标编码 token** 的冲突误报（真实报告“M011/M012 推导 M013”场景），详见 [S5-final-change-manifest.md](S5-final-change-manifest.md)。

## 4. 真实模型 / 浏览器验收结果（用例 1–8）

| 用例 | 内容 | 结果 | 关键证据 |
| --- | --- | --- | --- |
| 1 | 真实 Planner 六指标 → Report | PASS | `real-model-plans/case1-six-metrics-*` |
| 2 | 单指标 M013（推导 M011/M012） | PASS（R1 因适配器误报 FAIL，R2 修复后 PASS） | `real-model-plans/case2-*` |
| 3 | SQL→金融→Report 混合计划 | PASS | `real-model-plans/case3-mixed-plan-*` |
| 4 | 人工审核暂停/恢复 + 二次恢复拒绝 | PASS | `checkpoint-verification/case4-*` |
| 5 | 变异数据后恢复重算（不采用陈旧结果） | PASS | `checkpoint-verification/case5-*` |
| 6 | 权限失败路径（能力关闭 / SQL-only 模式） | PASS | `logs/s5-perm-*.log` |
| 7 | 普通 SQL 回归（原 Agent 链路） | PASS | `logs/s5-reg-sql.log` |
| 8 | 前端浏览器真实渲染（同一 threadId、SSE、截图） | PASS | `frontend-e2e/attempt2-final.png` 等 |

用例细节与 SSE/计划 JSON 见 [S5-real-model-plans.md](S5-real-model-plans.md) 与 [S5-checkpoint-verification.md](S5-checkpoint-verification.md)。

## 5. 自动化回归

见 [S5-test-results.md](S5-test-results.md)。最终 `mvn clean verify`（POC 工程，带真实 MySQL Checkpoint 集成测试环境变量）通过，测试总数 1814（S2 基线 1712，S4 1771，S4.9 1814），无删除/跳过/降低门禁。

## 6. 证据索引

- 环境：[S5-environment.md](S5-environment.md)
- 真实模型计划/结果/报告：[S5-real-model-plans.md](S5-real-model-plans.md)，`real-model-plans/`
- 报告金额校验：[S5-report-verification.md](S5-report-verification.md)
- Checkpoint：[S5-checkpoint-verification.md](S5-checkpoint-verification.md)，`checkpoint-verification/`
- 回归：[S5-regression.md](S5-regression.md)
- 测试结果：[S5-test-results.md](S5-test-results.md)
- 变更清单：[S5-final-change-manifest.md](S5-final-change-manifest.md)
- 已知问题：[S5-known-issues.md](S5-known-issues.md)
- 原始日志：`logs/`（后端、SSE、前端、E2E 运行日志，已脱敏）

## 7. 已知限制

见 [S5-known-issues.md](S5-known-issues.md)，主要包括：

- 真实模型非确定性（Feasibility 偶发提前 END），需重试，已保留失败轮证据；
- Schema 向量库为内存实现，后端重启后需重新执行数据源 init；
- 前端 Nuxt dev 模式首次访问较慢；S5 浏览器验收为 headless 自动化，不等同人工验收；
- 上游缺陷（人工审核超限 END 不匹配、Python fallback 未复位等）按 S4 决策不在本阶段修复，仅记录；
- Checkpoint 并发仅验证同 Thread 拒绝策略，未实现分布式锁/跨实例协调。

## 8. 结论

本阶段验证表明：在**不重写 DataAgent 核心 Runtime / Planner / ReportGenerator、不创建独立金融 Graph/前端**的前提下，金融专业节点可以以最小化方式接入原智能分析链路，金额确定性与报告可控性可被测试和证据链证明。POC-01～POC-10 全部 PASS，满足进入下一阶段（正式开发方案评审）的条件，但 POC 不等于生产就绪，正式开发前需关闭已知问题中列出的必解项。
