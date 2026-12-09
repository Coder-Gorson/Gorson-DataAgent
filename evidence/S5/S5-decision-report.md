---
title: S5 验收与决策报告
stage: S5
status: completed
date: 2026-12-07
baseline_sha: 27e7baa85db868a7364a977031f8f705d5988f1c
experiment_workspace: D:/workspace/self_study/Gorson-DataAgent-poc
---

# S5 验收与决策报告

## 1. 状态定义

- **PASS**：本阶段实际执行并通过（真实模型 / 浏览器 / 数据库 / 全量构建证据）；
- **PASS_CONTROLLED**：仅受控测试（Mock 模型 / 受控 fixture）通过；
- **PARTIAL**：部分子项通过，其余未验证或存在限制；
- **FAIL**：实际执行但不符合标准；
- **NOT_RUN**：未执行。

证据目录：`evidence/S3/`、`evidence/S4/`、`evidence/S4.9/`、`evidence/S5/`。本报告不重复粘贴大体量证据，仅引用文件。

## 2. POC-01 ~ POC-12 验收状态

| ID | 优先级 | 验收点 | 状态 | 证据 / 说明 |
| --- | --- | --- | --- | --- |
| POC-01 | P0 | 固定提交、原版编译启动（SHA、构建退出码 0、测试报告、前后端启动地址） | PASS | 基线 `27e7baa85db868a7364a977031f8f705d5988f1c`；POC 工程 `mvn clean verify` 1814 tests 通过（`evidence/S5/S5-test-results.md`）；后端 8065 / 前端 3000 实际启动（`S5-environment.md`） |
| POC-02 | P0 | 原版 SQL（原 UI 发起真实 SQL 问答、SQL 节点执行、库与 UI 总额一致） | PASS | S2/S3 已通过；S5 用例 7 原链路复验 `logs/s5-reg-sql.log`、`S5-regression.md` |
| POC-03 | P0 | 原 Planner 扩展（真实模型计划产生金融步骤、无平行 Planner、字段受校验） | PASS | 用例 1/2/3 真实模型计划 JSON：`real-model-plans/*-plan.json`；无独立 Planner（代码复用 `PlannerNode`） |
| POC-04 | P0 | 原 Graph 注册（原装配节点/边与执行轨迹、新节点可命中、无独立 Graph） | PASS | 用例 1/3 真实执行轨迹（SSE 节点序列），`S5-real-model-plans.md`；受控集成 `FinancialGraphIntegrationTest` 3/3 |
| POC-05 | P0 | 原 PlanExecutor 扩展（合法类型路由推进、未知类型/参数拒绝、SQL 分支合法） | PASS | 用例 1/2/3 路由与 `step_N` 推进；`PlanExecutorNodeTest`、`FinancialMetricNodeTest`、混合计划测试 |
| POC-06 | P0 | Java 指标服务（六项金额与 fixture 真值一致、BigDecimal、变异和负例） | PASS | `FinancialMetricServiceTest` 40 用例；用例 1 结果集六项 1500000/400000/1000000/400000/600000/500000 |
| POC-07 | P0 | Graph State 回写（结构化 step_N、推进一次、SQL 结果不被覆盖、失败不伪成功） | PASS | `FinancialMixedPlanIntegrationTest` 4/4；用例 3 step_1/step_2 同时存在且 Report 汇总；失败路径单测 |
| POC-08 | P0 | 原 ReportGenerator（真实调用、核心指标与结构化结果一致、事实校验） | PASS | 用例 1/3/8 报告正文与 Java 确定性指标表；`S5-report-verification.md`；CR-01 校验逻辑 |
| POC-09 | P0 | 原 SSE/UI（原前端真实渲染、事件终态、同 threadId、截图与日志） | PASS（自动化浏览器） | 用例 8：`frontend-e2e/attempt2-final.png`、`attempt2-page-text.txt`、`network-requests.json`，thread `4add74f7-…` |
| POC-10 | P0 | 原 SQL 回归（同问题同结果、普通 Agent 不可执行新类型、构建与回归通过） | PASS | 用例 7 普通 SQL 链路；能力关闭/SQL-only 用例 6 拒绝金融节点；1814 全量回归 |
| POC-11 | P1 | SQL/金融混合（同一原 Graph 两类步骤实际执行、分别保存、报告正确汇总） | PASS | 用例 3（真实模型）与 `FinancialMixedPlanIntegrationTest`（受控） |
| POC-12 | P1 | 人工反馈与多轮（原反馈流程恢复、后续轮次不串上下文、记录 checkpoint 限制） | PARTIAL | 用例 4/5 人工反馈暂停恢复 PASS；多轮上下文不串用未单独验证（限制记录于 `S5-known-issues.md`） |

POC-01～POC-10（P0 门禁）全部 PASS；POC-11 PASS；POC-12 PARTIAL（P1，记录限制）。

## 3. 十个最终问题

1. **是否真正复用 DataAgent 原有智能分析能力？**
   PASS。金融计划走原 Graph（同一 `CompiledGraph`）、原 `PlannerNode`、原 `PlanExecutorNode`、原 `ReportGeneratorNode`；仅新增一个节点并增量扩展 DTO/路由/报告金融分支，无平行 Planner/Agent Runtime。
2. **是否成功接入金融专业节点？**
   PASS。`FINANCIAL_METRIC_NODE` 已在原 `DataAgentConfiguration` 注册并可被原路由命中；两项指标求值、结果适配、报告渲染在真实链路中完成。
3. **真实模型能否正确规划？**
   PASS（存在非确定性）。六指标、单指标、混合计划均由真实 `deepseek-ai/DeepSeek-V3.2` 生成并通过服务端校验；偶发 Feasibility 判“非数据分析”提前 END，已记录 ENV-02 并以重试成功轮为准。
4. **SQL 与金融节点能否混合运行？**
   PASS。用例 3 真实执行 SQL→金融→Report；受控集成覆盖 SQL→金融→Report、金融→SQL→Report、SQL 失败不伪成功、两类 step 不覆盖。
5. **原有报告和前端能否复用？**
   PASS。原 `ReportGeneratorNode` 主调用链与 SSE 保留；原 Nuxt 前端在用例 8 中真实渲染完整报告与确定性指标表，无独立金融前端。
6. **金融金额能否保持确定性？**
   PASS。金额全部由 Java `BigDecimal` 计算并以十进制字符串写入 `step_N`；报告金额由 `FinancialResultAdapter` 从已验证结果填充并执行占位符/金额/事实校验；真实证据中未出现未绑定金额或错误指标引用。
7. **Checkpoint 是否满足单实例 POC 范围？**
   PASS（单实例、明确拒绝策略）。原 `MysqlSaver` 复用；恢复唯一暂停点解析、缺失/歧义/已完成/已释放明确拒绝、同 Thread 并发恢复拒绝、输入/计划指纹复验；未实现分布式协调，正式多实例需另行设计。
8. **原版功能是否发生回归？**
   未发现回归。2026-12-07 最终 `mvn clean verify`：1814 tests / 0 / 0 / 0（基线 1712，S4 1771，S4.9 1814）；普通 SQL 用例 7 真实通过；Checkstyle/Spotless/JaCoCo 门禁通过。
9. **DataAgent 是否适合作为正式产品底座？**
   建议 GO（进入正式方案评审）。POC 证明“确定性计算节点 + 受控报告 + 原链路复用”的二次开发路线可行，核心复用链可追溯、普通 Agent 无回归；但 POC 不等于生产就绪。
10. **正式开发前还有哪些必须解决的问题？**
    见 `S5-known-issues.md`，必解项包括：真实模型非确定性对体验的影响与兜底；Schema 向量初始化/持久化；金融报告模板与引用协议的正式化（多指标组合、报告长度）；授权与凭证的服务端集中管理；Checkpoint 并发/过期/审计语义（POC 的明确拒绝策略需产品化）；多轮上下文隔离验证；上游缺陷（人工审核超限 END、Python fallback、SQL 示例混入 Prompt）；性能与前端交互；金融数据快照/审计要求。

## 4. 门禁与决策

| 门禁 | 要求 | 结果 |
| --- | --- | --- |
| P0 用例 | POC-01～POC-10 全部 PASS | 通过（10/10 PASS） |
| 核心复用链 | 原 Graph/Planner/Executor/ReportGenerator/SSE/前端可追溯 | 通过（代码 + 真实执行证据） |
| 普通 Agent 回归 | 无回归、无删除/跳过测试 | 通过（1814/0/0/0，基线 1712） |
| P1 | 记录限制 | POC-12 PARTIAL，限制已记录 |
| 阶段边界 | 不进入第 11 阶段、不改正式架构文档、不提交/推送 | 遵守 |

**决策建议：GO（进入正式开发方案评审）。** 建议下一阶段以本 POC 的复用链与证据链为基线，优先关闭“十个最终问题”第 10 项中的必解项，并补齐真实 S6 人工验收/多轮场景，再冻结正式架构。
