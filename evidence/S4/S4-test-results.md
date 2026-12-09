---
title: "S4 测试与回归结果"
stage: S4
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S4 测试与回归结果

## 1. 测试环境与命令

- 环境：WSL2 Ubuntu，JDK `/usr/lib/jvm/java-21-openjdk-amd64`，Maven 3.9.15，settings `settings-gorson.xml`，本地仓库 `/mnt/d/maven_repository_gorson`。
- 全量命令（工作目录 `target/s4-worktree`）：

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
mvn -s /mnt/d/apache-maven-3.9.15/conf/settings-gorson.xml \
    -Dmaven.repo.local=/mnt/d/maven_repository_gorson clean verify
```

- 集成测试命令（failsafe profile，真实 MySQL `s4_checkpoint`，凭据经 `S4_CHECKPOINT_DB_URL/USER/PASSWORD` 环境变量注入）：

```bash
mvn -pl data-agent-management ... test-compile failsafe:integration-test failsafe:verify \
    -Pintegration -Dit.test="FinancialCheckpointIntegrationTest,ReportFinancialRevalidationTest"
```

## 2. 全量 `mvn clean verify` 结果（VERIFIED）

最终一次全量构建（日志 `logs/s4-full-verify-summary.txt`，原始日志 `target/s4-logs/s4-full-verify.log`）：

| 项目 | 结果 |
| --- | --- |
| 构建 | **BUILD SUCCESS** |
| surefire 测试 | **Tests run: 1771, Failures: 0, Errors: 0, Skipped: 0** |
| 既有测试（基线 1712） | 全部通过：1771 − 59（S4 新增 surefire）= 1712，与 S2 历史基线数量一致，无删除、无跳过 |
| checkstyle | 两个模块均 "You have 0 Checkstyle violations." |
| spotless | "Spotless.Java is keeping 26 files clean - 0 were changed to be clean, 26 were already clean"（构建未重写文件） |
| JaCoCo | report 生成成功，check 输出 "All coverage checks have been met."（门禁未降低） |
| 耗时 | Total time 06:38 min，Finished at 2026-12-07T15:54:55+08:00 |

中途一次构建在 `PromptConstantTest` 出现 1 个 Error（planner 模板新增变量未登记），修复模板变量契约后全量重跑通过；该失败与修复已记录，未通过跳过/删除测试规避。

## 3. S4 新增测试清单（63 项，全部通过）

### 3.1 surefire（59 项）

| 测试类 | 数量 | 关键覆盖 |
| --- | --- | --- |
| `FinancialMetricServiceTest` | 24 | 六指标与 expected.json 一致；金额变化（T002 200000→250000 ⇒ M001=1550000.00、M011=1050000.00、M013=650000.00）；输入乱序不改结果；重复交易编号拒绝；非法金额拒绝；空结果 EMPTY_INPUT；未知现金流分类拒绝；未授权账户行被排除；仅范围外行 ⇒ EMPTY_INPUT；M013 单独请求；经营净现金流为负；未知/重复/空指标请求拒绝；授权关闭/未授权 Agent/范围不一致拒绝 |
| `FinancialResultAdapterTest` | 14 | ResultSetBO 兼容（全字符串单元格）；step JSON 往返；缺列/空数据拒绝；指标集合与金额校验；M013 一致性；报告必需指标；引用替换；未知引用/缺必需引用/未绑定货币值拒绝；证据表确定性渲染；可变副本；evidence JSON 校验 |
| `FinancialMetricNodeTest` | 8 | 成功写 step_N + 推进 PLAN_CURRENT_STEP + Flux 信封；planHash 传递；能力关闭/未授权 Agent/缺 AgentId/非金融步骤/缺参数拒绝；计算失败不推进步骤 |
| `FinancialGraphIntegrationTest` | 3 | 原 Graph 拓扑 17 节点 / 39 展开边核验；金融计划经原 Planner→Executor→金融节点→Report 生成受校验报告；能力关闭时金融计划被拒绝且不执行金融节点 |
| `ReportFinancialRevalidationTest` | 8 | 报告前重校验：planHash 陈旧拒绝、inputHash 陈旧拒绝、金额被篡改拒绝、能力关闭拒绝、未知引用/缺必需引用/未绑定货币值拒绝；新鲜结果通过 |
| `GraphResumeConcurrencyTest` | 2 | 同 run 并发人工审核恢复被明确拒绝；上一恢复结束后的顺序恢复被接受 |

### 3.2 failsafe 集成测试（4 项）

`FinancialCheckpointIntegrationTest`（真实 MySQL + 真实 MysqlSaver，日志 `logs/checkpoint-it8.log`）：

| 用例 | 结果 |
| --- | --- |
| `stateRoundTripSurvivesRestartWithExactDecimalStrings`：写入后新建 saver 模拟重启读取，金额保持 `1000000.00` 等十进制字符串 | PASS |
| `graphPausesForHumanReviewAndResumesAfterRestart`：真实图执行中断于 `HUMAN_FEEDBACK_NODE`，重启后批准恢复，最终报告金额等于已验证指标 | PASS |
| `repeatedCheckpointWritesKeepTheLatestStepIndex`：重复写 checkpoint 后步骤索引推进正确 | PASS |
| `releaseHidesTheRunButKeepsHistoryRows`：release 后读取不可见，历史行保留 | PASS |

本次运行合计 `Tests run: 12, Failures: 0, Errors: 0`（4 checkpoint + 8 报告重校验），BUILD SUCCESS。

### 3.3 稳定性（VERIFIED）

对唯一曾不稳定的 `FinancialCheckpointIntegrationTest#graphPausesForHumanReviewAndResumesAfterRestart` 连续运行 3 次，`STABILITY_1/2/3_EXIT=0`，每次 `Tests run: 1, Failures: 0`（日志 `logs/checkpoint-stability-1/2/3.log`）。

## 4. S4.8 实施顺序与完成情况

| 顺序 | 内容 | 状态 |
| --- | --- | --- |
| 1 | 纯计算单元测试 | DONE（24 项通过） |
| 2 | DTO 与金融授权测试 | DONE（含授权/范围拒绝） |
| 3 | Planner 与 Executor 单元测试 | DONE（既有 8+18 项 + 新增金融校验） |
| 4 | FinancialMetricNode 状态测试 | DONE（8 项通过） |
| 5 | ResultSetBO 兼容性测试 | DONE（适配器 14 项） |
| 6 | 报告引用校验测试 | DONE（14 项适配器 + 8 项重校验） |
| 7 | 受控模型原 Graph 集成测试 | DONE（3 项通过，MockLlm 受控模型 + 真实图/节点） |
| 8 | MysqlSaver 恢复测试 | DONE（4 项通过，真实 MySQL） |
| 9 | 普通 Agent 回归测试 | DONE（既有测试全过，详见 [S4-regression.md](S4-regression.md)） |
| 10 | 完整 Maven verify | DONE（BUILD SUCCESS） |

## 5. 不确定性事实（不得夸大结论）

- 受控集成测试的模型为 `MockLlmService`（按提示词标记返回固定 Planner/Report 输出），**不等同真实模型端到端 PASS**；真实模型与浏览器验收属于 S5。
- 集成测试的数据源访问经 Mock Accessor 返回 POC fixture（`transactions.csv`），未连接正式 `poc_transaction` 生产库；Server 端授权配置（Agent 5/数据源 3）按 `application.yml` 装配。
- 未执行 JaCoCo 覆盖率数值提升目标；仅确认原有门禁继续通过。
- 未运行 `live-model` profile 的 LiveIT。
