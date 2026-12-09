---
title: S5 测试结果
stage: S5
status: completed
date: 2026-12-07
baseline_sha: 27e7baa85db868a7364a977031f8f705d5988f1c
experiment_workspace: D:/workspace/self_study/Gorson-DataAgent-poc
---

# S5 测试结果

## 1. 自动化测试（Maven verify，POC 工程）

### 1.1 全量回归

| 项 | 结果 |
| --- | --- |
| 执行命令 | `mvn clean verify -pl data-agent-management`（WSL2，JDK21，Maven 3.9.15，离线本地仓库） |
| 环境变量 | `S4_CHECKPOINT_DB_URL/USERNAME/PASSWORD`（真实 MySQL，启用 Checkpoint 集成测试） |
| 执行时间 | 2026-12-07 22:07 启动，22:35 完成（BUILD SUCCESS，`VERIFY_EXIT=0`） |
| 测试结果 | **Tests run: 1814, Failures: 0, Errors: 0, Skipped: 0** |
| Checkstyle | 0 violations |
| Spotless | 28 files clean / 0 changed |
| JaCoCo | All coverage checks have been met |
| 日志 | `evidence/S5/logs/s5-final-verify.log`（构建尾部） |

### 1.2 本轮相关测试类

| 测试类 | 用例数 | 说明 |
| --- | --- | --- |
| FinancialMetricServiceTest | 40 | 指标公式、授权、数据源身份、边界/异常 |
| FinancialResultAdapterTest | 26 | 报告金额校验与确定性渲染 |
| FinancialMetricNodeTest | 8 | 节点状态写入/失败不推进 |
| GraphServiceImplTest | 27 | CR-02 暂停点解析与恢复安全 |
| GraphResumeConcurrencyTest | 2 | 同 Thread 并发恢复拒绝 |
| FinancialGraphIntegrationTest | 3 | 受控模型 Graph 集成 |
| FinancialCheckpointIntegrationTest | 4 | 真实 MySQL Checkpoint 恢复（无 env 时跳过） |
| FinancialMixedPlanIntegrationTest | 4 | 混合计划 step_1/step_2 隔离与 SQL 失败不伪成功 |
| ReportFinancialRevalidationTest | 8 | 报告生成前计划/授权/输入指纹复验 |

## 2. 真实模型端到端（API/后端，用例 1–7）

证据目录：`evidence/S5/real-model-plans/`、`evidence/S5/checkpoint-verification/`、`evidence/S5/logs/`。

| 用例 | 结果 | 关键证据 |
| --- | --- | --- |
| 1 六指标计划 | PASS | `case1-six-metrics-plan.json` / `-resultset.json` / `-report.txt` |
| 2 单指标 M013 | PASS（R2；R1 因适配器误报失败已修复） | `case2-single-metric-*`、失败轮 `case2-single-metric-failed-*` |
| 3 SQL→金融→Report 混合 | PASS | `case3-mixed-plan-*` |
| 4 人工审核暂停与恢复 | PASS | `checkpoint-verification/case4-*` |
| 5 变异数据后恢复重算 | PASS | `checkpoint-verification/case5-*` |
| 6 权限失败路径（能力关闭 / SQL-only） | PASS | `logs/s5-perm-*.log` |
| 7 普通 SQL 回归 | PASS | `logs/s5-reg-sql.log` |

## 3. 浏览器端到端（用例 8，真实前端 + 真实模型）

| 项 | 值 |
| --- | --- |
| 前端 | Nuxt dev server `http://127.0.0.1:3000`（真实 UI，真实 SSE 渲染） |
| 后端 | `http://127.0.0.1:8065`（POC jar，金融能力启用） |
| 浏览器 | Edge 158 headless（CDP 9223），新版 profile |
| 会话/线程 | session `0fe21a10-8510-4fbf-b6c0-a9a671c63ea1`，thread `4add74f7-e0b1-4b92-b76c-e47576e93c89` |
| 时间 | 流开始 22:15:26，完成 22:17:01（约 95s，含模型思考与报告缓冲） |
| 结果 | PASS：页面渲染完整报告正文 + Java 确定性指标表（六项指标、证据编号） |
| 证据 | `evidence/S5/frontend-e2e/attempt2-final.png`（截图）、`attempt2-page-text.txt`（页面文本）、`network-requests.json`（请求/SSE 触发记录）、`query.txt` |
| 失败轮记录 | attempt1 因 Feasibility 判为非数据分析提前 END（第 1 轮）；attempt2 成功。历史尝试 run4/run5 失败原因分别为 Schema 向量未初始化、窗口过短，均已修复并保留日志 |

### 3.1 页面文本核对（摘要）

- 报告正文金额：M001 1500000.00、M002 400000.00、M011 1000000.00、M012 400000.00、M013 600000.00、M028 500000.00，均为 `{{metric}}` 绑定渲染，无 `{{metric:` 残留。
- 确定性表格表头：`指标编码 / 指标名称 / 金额 / 币种 / 期间 / 口径 / fixture / 证据交易编号`，六行数据与 API 用例一致。
- 页面节点进度：意图识别 → 证据召回 → 查询增强 → Schema 召回 → 表关系分析 → 可行性评估 → 计划/执行/报告（前端时间线渲染）。

## 4. 说明

- 真实模型存在非确定性（Feasibility 偶发 END、SSE 思考期较长），用例判定以成功轮为准并在失败轮记录证据（ENV-02/ENV-03）。
- 浏览器验收为自动化 headless，不等同 S6 人工验收；S5 结论不替代正式验收。
