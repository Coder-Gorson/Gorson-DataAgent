---
title: 第10.2阶段 固定基线核对（T01/T02）
phase: '10.2'
status: review-ready
date: '2026-12-09'
task: docs/06.upstream/phase10.2/Gorson-DataAgent-Phase10.2-Codex-Task-V2.1.md
baseline_upstream: 27e7baa85db868a7364a977031f8f705d5988f1c
baseline_dev: 68494f10e59d6169167e564568b122fc24156079
poc_tag: poc-v1.0
poc_commit: 8093bd6a518f3f96aa6ff77141f3345c7e2a344c
output_dir: evidence/Phase10.2/2026-12-09/
---

# 第10.2阶段 固定基线核对

核验时间：2026-12-09 18:05–18:20（Asia/Shanghai）。执行方式：只读 Git 对象 + 本地原证据；未切换分支、未合并 POC、未修改业务代码/设计原件。

## 1. 固定基线

| 对象 | 声明值 | 实测值 | 结果 |
|---|---|---|---|
| 正式工程 | `D:/workspace/self_study/Gorson-DataAgent` | 同一路径，`git worktree list` 仅此一个工作树 | MATCH |
| 分支 | `dev` | `git branch --show-current` = `dev` | MATCH |
| `origin` | `https://github.com/Coder-Gorson/Gorson-DataAgent` | `git remote -v` = `https://github.com/Coder-Gorson/Gorson-DataAgent.git`（fetch/push） | MATCH（仅 `.git` 后缀差异） |
| `dev` HEAD | `68494f10e59d6169167e564568b122fc24156079` | 同值；提交时间 2026-12-06 09:21:36 +0800，标题“feature(docs): 需求和设计文档提交” | MATCH |
| 上游固定基线 | `27e7baa85db868a7364a977031f8f705d5988f1c` | 未本地 checkout，按任务仅以引用核对；POC 证据与设计文档一致引用该 SHA | MATCH（引用一致） |
| POC 方案提交 | `0c9ee08f65e2e93514e292927b941a2cb5de3545` | 在 `poc-v1.0` 历史中，父提交 | MATCH |
| POC 实现提交 | `4b72626f9de6e806c0dcd732a5f8387b72dafa95` | 在 `poc-v1.0` 历史中 | MATCH |
| POC 归档提交 | `8093bd6a518f3f96aa6ff77141f3345c7e2a344c` | `git rev-parse "poc-v1.0^{commit}"` = 8093bd6a… | MATCH |
| Tag 类型 | Annotated Tag，解析后 commit 必须为 8093bd6a… | `refs/tags/poc-v1.0` = tag 对象 `0fd6ed512f77db4340782cd84032d2a13ff37dac`；`object 8093bd6a…`，`type commit`，tagger `tonggx1 <tonggx1@yusys.com.cn>` | MATCH |
| 远程分支 | 现名为 `poc`，不得以分支 HEAD 替代 Tag | `refs/remotes/origin/poc` = 8093bd6a…（当前与 Tag 指向相同，但核验以固定 Tag 为准） | MATCH（不依赖分支） |

Tag 信息：`git cat-file -p poc-v1.0` 显示 `tag poc-v1.0`、`tagger … 1796792581 +0800`、说明 “Freeze validated financial workflow POC and sanitized S2-S5 evidence”。未移动、删除或重建 Tag。

### 1.1 工作区与暂存区状态

- 本地分支：`dev`、`poc`；本地 tag 仅 `poc-v1.0`（`git tag --list`），无同名轻量标签。
- `git status --porcelain=v1`：63 个 `A `（已暂存，全部位于 `docs/06.upstream/phase10.2/`，共 22,396 行新增）、2 个未跟踪（`docs/参考资料/`、`evidence/`）；无 `M`/`D`/冲突项，业务代码与配置未修改。
- `git worktree list`：仅 `D:/workspace/self_study/Gorson-DataAgent` 一个工作树，`dev@68494f1`。
- 工作树与暂存区指纹：`git status` 哈希 `32f649b7eb475a31cd989a0529c46253fdb46a4552edb83f4bef581489764e3a`、`git ls-files -s` 哈希 `d6c750eb38dc235951cf962b416ea1a647730620f5d45b45b98395344f7b48f6`，任务前后一致（见 `protected-workspace-check.md`）。

## 2. 提交差异核对（T02）

`git log -4 --oneline poc-v1.0`：

```text
8093bd6 docs(poc): archive sanitized S2-S5 verification evidence
4b72626 feat(poc): integrate validated financial workflow implementation
0c9ee08 feat(poc): validate financial node integration with DataAgent workflow
68494f1 feature(docs): 需求和设计文档提交
```

| 区间 | 文件数 | 修改 | 新增 | 删除 | 结论 |
|---|---|---|---|---|---|
| `0c9ee08..4b72626` | 32 | 15 | 17 | 0 | 与任务文档“32个代码文件，15修改17新增”逐项一致 |
| `4b72626..poc-v1.0` | 50 | 0 | 50 | 0 | 42 MD + 8 MMD，全部位于 `evidence/`；`data-agent-management` 代码零变更 |
| `4b72626..poc-v1.0` 新增行 | — | — | 4138 | — | 与“4138行新增”一致 |

32 个代码文件（`git diff --name-status` 原始输出）：15 修改 = `DataAgentConfiguration.java`、`Constant.java`、`ExecutionStep.java`、`GraphServiceImpl.java`、`NodeIoRegistry.java`、`PlanExecutorNode.java`、`PlannerNode.java`、`ReportGeneratorNode.java`、`application.yml`、`prompts/planner.txt`、`PromptConstantTest.java`、`GraphServiceImplTest.java`、`PlanExecutorNodeTest.java`、`ReportGeneratorNodeTest.java`、`PlannerNodeTest.java`；17 新增 = `dto/financial/FinancialMetricRequest.java`、`FinancialMetricResult.java`、`properties/FinancialPocProperties.java`、`service/financial/FinancialMetricService.java`、`util/FinancialResultAdapter.java`、`workflow/node/FinancialMetricNode.java`、`FinancialMetricServiceTest.java`、`GraphResumeConcurrencyTest.java`、`FinancialResultAdapterTest.java`、`FinancialCheckpointIntegrationTest.java`、`FinancialGraphIntegrationTest.java`、`FinancialGraphTestSupport.java`、`FinancialMixedPlanIntegrationTest.java`、`ReportFinancialRevalidationTest.java`、`FinancialMetricNodeTest.java`、`test/resources/financial/expected.json`、`transactions.csv`。

50 个归档文件：S2 1 个（`S2-baseline.md`）；S3 19 个（11 MD + 8 MMD：`executor-classes/flow`、`financial-extension`、`graph-topology`、`java-packages`、`maven-modules`、`planner-classes`、`sse-report-sequence`）；S4 8 个；S4.9 12 个；S5 10 个。文件清单与 `/workspace` 本地 `evidence/` 一致，但本地另有 119 个未归档原始文件（日志、JSON、截图、patch、安全审查），本次未要求再次公开。

## 3. 补丁与脱敏完整性

| 项 | 预期 | 实测 | 结果 |
|---|---|---|---|
| 补丁路径 | `evidence/S5/patches/s5-full.patch` | 存在（本地，未入库） | MATCH |
| 补丁大小 | 331441 字节 | 331441 | MATCH |
| 补丁 SHA256 | `ae7968233f551b4b3a8f8705a9b2ba226befa1600fa75185471228a3042bf1ea` | 同值 | MATCH |
| 50 个归档文件字节级比对 | 全部等于 Tag 内 blob | `git show poc-v1.0:<path>` 原始字节 SHA256 与 `file-review-manifest.json` 的 `sha256_after` 逐一比对：50/50 MATCH，0 MISMATCH | PASS |
| 脱敏清单 | 50/50、607 处路径脱敏 | `target_files=50, reviewed_files=50, pass=50, changed=24, unchanged=26`；`redaction_manifest` 607 条，去重后 586 个 (file,line) | PASS（口径差异见下） |
| 脱敏规则 | 路径替换为占位符 | PATH_FORMAL_ROOT 565、PATH_POC_ROOT 19、PATH_MAVEN_LOCAL_REPO 12、PATH_MAVEN_SETTINGS 11；替换为 `${PROJECT_ROOT}`、`${MAVEN_LOCAL_REPOSITORY}`、`${MAVEN_SETTINGS_FILE}` | PASS |
| 变更行口径 | 审查报告 592 行；脱敏清单去重 586 行 | 差值 6 行来自同一位置重复命中/渲染口径 | 非阻断审计差异 |

说明：`file-review-manifest.json` 与 `redaction-manifest.json` 位于本地独立 POC 工程 `D:/workspace/self_study/Gorson-DataAgent-poc/evidence/security-review/`，本次未重新运行独立 secret scanner，也未复核其解析/渲染逻辑；仅以“用户已反馈远程指纹核验通过”加本次本地哈希比对记录。该审查报告不视为安全保证。

## 4. 测试证据

| 证据 | 内容 | 状态 |
|---|---|---|
| `evidence/S5/S5-test-results.md` | S5 最终 `mvn clean verify`：1814 tests，0 failures，0 errors，0 skipped；基线 1712 → S4 1771 → S4.9 1814 | 原始证据可读，PASS |
| 集成后构建 | 用户提供 `BUILD SUCCESS` | 用户确认，非独立重跑 |
| 原版 SQL 同题日志 | S5 用例 7 报告称通过，但 `s5-reg-sql.log` 未随包提供 | 缺失，POC-10 按 ADR-10 保守记 PARTIAL（证据完整性） |
| 覆盖率 | JaCoCo 门禁通过；未在本阶段重算 | 沿用 POC 报告，未复核 |

本阶段未重新运行 POC 构建或测试（任务禁止在正式工程 checkout POC/运行其代码）；“1814 通过”与“集成 BUILD SUCCESS”分开记录，不宣称两次测试数量相同。

## 5. 证据缺口与未验证项

| 编号 | 缺口 | 影响 | 处置 |
|---|---|---|---|
| GAP-01 | S5 同题 SQL 原始日志缺失 | POC-10 证据完整性 PARTIAL | 列入 TD-012 退出条件；不据此否定技术可行性 |
| GAP-02 | 安全审查清单/脱敏清单未独立复算（解析器、渲染、secret scanner） | 审计口径 592 vs 586 未完全解释 | 保留为审计差异；见 TD-015 |
| GAP-03 | `spring-ai-alibaba-graph-core:1.1.2.2` JAR 不在本机 `~/.m2`，`.git` 对象中无其源码 | GRAPH_THREAD/GRAPH_CHECKPOINT DDL 只能依赖 POC 字节码证据 | 记录来源为 POC `evidence/S3/*-bytecode.txt`；标 NOT_VERIFIED（本地 JAR） |
| GAP-04 | `SPRING_AI_CHAT_MEMORY` 表 DDL 无本地来源 | 第三张运行时表未纳入候选清单 | 见 `upstream-schema-inventory.md`；标 NOT_VERIFIED |
| GAP-05 | 旧续跑任务 `schedule-4bbeecf0-b64d-4b8b-9297-d166a7746632` 无管理入口 | 无法确认是否仍 active | 按任务文档标 NOT_VERIFIED；实际未观察到其写入 |

## 6. T02 结论

**PASS**（含非阻断证据缺口）：固定 Tag 指向、32/50 文件数量、字节级哈希、补丁哈希、归档不改代码均成立；POC 原始证据与集成构建结论已区分；缺口已登记，不影响第11阶段输入的形成。
