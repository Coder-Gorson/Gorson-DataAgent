# 第10.2阶段 复用边界与技术欠债矩阵（T05 / T06）

- 日期：2026-12-09
- 基线：`dev` @ `68494f10e59d6169167e564568b122fc24156079`；POC `poc-v1.0` @ `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`
- 依据：S3 复用矩阵（`evidence/S3/S3-reuse-matrix.md`）、S3 拓扑与源码分析、S4/S4.9/S5 证据、ADR-10 第 4 节、Functional-Specification V1.0 §2、`poc-v1.0` 源码。
- 结论：POC 是**同进程、单实例、只读样本**的可行性验证；可产品化的是“金融节点 + 计划/执行/报告扩展 + 33 个契约对象”这一最小切片，不是整套 51 表与 108 项功能。16 项既有技术债全部保留原优先级；新增 3 项（TD-017–TD-019）来自本次证据核验，不降低任何原优先级。

## 1. 上游能力复用矩阵

### 1.1 Graph 节点级复用（16 个上游节点 + 1 个 POC 新节点）

| # | 节点 | S3 复用判断 | POC 实际改动 | 产品化结论 |
|---:|---|---|---|---|
| 1 | INTENT_RECOGNITION | 复用 | 无 | 原样复用；依赖上游意图分类提示词 |
| 2 | EVIDENCE_RECALL | 复用 | 无 | 原样复用；条件边直接 END 的分支需在 TD-003 中约束 |
| 3 | QUERY_ENHANCE | 复用 | 无 | 原样复用 |
| 4 | SCHEMA_RECALL | 复用 | 无 | 复用但向量库为进程内 `SimpleVectorStore`（TD-008） |
| 5 | TABLE_RELATION | 复用 | 无 | 原样复用；含失败重试条件边 |
| 6 | FEASIBILITY_ASSESSMENT | 复用 | 无 | 复用；非确定性需 30 问评估（TD-007） |
| 7 | SQL_GENERATE | 复用 | 无 | 复用；提示词含示例数据、`PromptConstantTest` 同步问题（TD-012） |
| 8 | PLANNER | **扩展** | `PlannerNode.java`、`prompts/planner.txt` | 扩展计划 JSON 以容纳 `type=financial` 步骤；需版本化计划契约 |
| 9 | PLAN_EXECUTOR | **扩展** | `PlanExecutorNode.java` | 增加金融节点分派与计划校验（仅指标/期间/范围/币种/fixture 字段，单金融步骤，禁 Python，报告必须末步） |
| 10 | SQL_EXECUTE | 复用 | 无 | 复用；数据面授权未做（TD-005） |
| 11 | PYTHON_GENERATE | 复用 | 无 | 金融路径不启用；上游 fallback 缺陷（TD-012） |
| 12 | PYTHON_EXECUTE | 复用 | 无 | 同上；沙箱镜像为 POC 镜像 |
| 13 | PYTHON_ANALYZE | 复用 | 无 | 同上 |
| 14 | REPORT_GENERATOR | **扩展** | `ReportGeneratorNode.java` | 增加金融段与 BigDecimal 格式化；SSE 40s 静默、无停止按钮（TD-011） |
| 15 | SEMANTIC_CONSISTENCY | 复用 | 无 | 原样复用 |
| 16 | HUMAN_FEEDBACK | 复用 | 无 | 复用；`human_next` 与 END 不一致为上游缺陷（TD-009/TD-012） |
| 17 | FINANCIAL_METRIC_NODE | **新增** | `FinancialMetricNode.java`（POC 新增） | 唯一新增节点；可产品化，但需按 TD-002/003/004/005 改造 |

拓扑：上游 16 节点 / 37 展开边；POC 17 节点 / 39 展开边（`addNode` 16→17、`addEdge` 6→7、条件目标 31→32）。POC 未新建 Graph、未新增 Maven 模块。

### 1.2 基础设施与横切能力

| 能力 | 上游实现 | POC 使用方式 | 复用结论 |
|---|---|---|---|
| 会话/消息 | `chat_session`、`chat_message`（JDBC ChatMemory） | 原样使用；新增 `fin_conversation`/`fin_message` 仅做绑定引用 | 复用，但存在双写一致性与删除级联（2 个 `ON DELETE CASCADE`）需 TD-016 核对 |
| Graph checkpoint | `graph-core` `MysqlSaver`（`GRAPH_THREAD`/`GRAPH_CHECKPOINT`） | 原样使用；单实例 | 复用；多实例/租约/恢复未验证（TD-006） |
| 数据源与语义模型 | `datasource`、`semantic_model`、`logical_relation` | POC 只读账号 + 预置语义 | 复用；SQL 数据面隔离未做（TD-005） |
| 鉴权 | Spring Security WebFlux + API Key | POC 沿用上游登录 | **不可直接产品化**：`GET /api/stream/search` 之外 `permitAll`，`api_key_enabled != 1` 时绕过校验，`AgentController` 回显 apiKey（TD-017） |
| 前端 | Nuxt 4 工作台 | 原 UI + 金融面板 | 复用交互；生产构建/部署未验证（TD-013） |
| 模型接入 | Spring AI Alibaba + DeepSeek/BGE | 2 个 embedding、1 个 chat 路由 | 复用；密钥/代理为明文配置（TD-018） |
| 证据/审计 | 上游执行记录 + 日志 | POC 证据文件（非产品能力） | 不复用；正式审计需新设计 |

## 2. POC 增量与可产品化切片

- 代码增量：32 个文件（17 新增 + 15 修改），不含 `pom.xml`、数据库迁移、Docker 或前端构建配置；`0c9ee08→4b72626` 的 diff 与 S3 变更清单逐项一致。
- 新增（17）：`FinancialMetricRequest/Result`、`FinancialPocProperties`、`FinancialMetricService`、`FinancialResultAdapter`、`FinancialMetricNode`、12 个测试类 + `financial/expected.json`、`financial/transactions.csv`（测试资源 2 个，计入 17）。
- 修改（15）：`DataAgentConfiguration`（注册节点与边）、`Constant`、`ExecutionStep`（计划步骤 DTO）、`GraphServiceImpl`、`NodeIoRegistry`、`PlanExecutorNode`、`PlannerNode`、`ReportGeneratorNode`、`application.yml`、`prompts/planner.txt`、5 个既有测试类。
- 可产品化：金融节点与结果适配器、计划步骤契约、报告金融段、指标服务（在补齐租户/版本/授权/大数据量后）。
- 仅实验：`financial-poc.enabled=false` 默认关闭；POC 只读账号 `s2_dataagent_ro`；固定 fixture `POC-202601-v1`；`SimpleVectorStore`；headless Edge E2E；单实例 checkpoint；未提交的 POC 分支状态。

## 3. 108 项功能与版本边界

Functional-Specification V1.0 §2（`:63-74`）与 Version-Task:169 一致：108 项 = V0.1 57 + V0.2 38 + V0.3 13。

| 域 | 名称 | V0.1 | V0.2 | V0.3 | 合计 | POC 证据覆盖（域级判断） |
|---|---|---:|---:|---:|---:|---|
| F01 | 用户与权限 | 7 | 1 | 1 | 9 | 仅登录/原会话；多租户与 RBAC 未验证 |
| F02 | 项目与账户管理 | 6 | 1 | 1 | 8 | 未覆盖（fixture 预置） |
| F03 | 流水文件管理 | 6 | 2 | 0 | 8 | 未覆盖（无上传流程） |
| F04 | 流水解析与标准化 | 7 | 2 | 1 | 10 | 未覆盖（fixture 已结构化） |
| F05 | 数据质量核验 | 6 | 2 | 1 | 9 | 未覆盖（DQ 未进入 POC 主链） |
| F06 | 交易分类与人工复核 | 6 | 2 | 1 | 9 | 部分：单轮审批恢复（POC-12 PARTIAL） |
| F07 | 金融指标与分析看板 | 5 | 4 | 1 | 10 | 覆盖 6 指标（M001/M002/M003/M011/M013/M028）、BigDecimal、结果集 |
| F08 | 交易对手与资金关系 | 0 | 6 | 2 | 8 | 未覆盖（V0.2） |
| F09 | 风险线索分析 | 0 | 5 | 1 | 6 | 未覆盖（V0.2） |
| F10 | DataAgent 智能分析 | 5 | 5 | 2 | 12 | 覆盖核心链路：445 事件、SQL→金融→Report 混合计划 |
| F11 | 报告与证据溯源 | 4 | 4 | 1 | 9 | 部分：报告与金融段；证据溯源未闭环（POC-08 限定） |
| F12 | 系统配置与 AI 治理 | 5 | 4 | 1 | 10 | 部分：Agent/模型/提示词配置存在；治理与配额未验证 |

> “覆盖”仅指 S5 证据可追溯的演示范围，不等于功能验收。逐条 F-id 的覆盖结论应在第 11 阶段按 Functional-Specification 清单建立跟踪表；本阶段不复核 108 条细节。

**复用边界判断**：V0.1 的 57 项中，POC 证明的是“指标问答 + 固定明细查询”主链（F07/F10/F11 的部分），并未证明 F01–F05 的租户、上传、解析、DQ 能力；因此 V0.1 不能以 POC 直接宣称可交付。V0.2 的 38 项（对手、风险、审批、30 指标）与 V0.3 的 13 项（OCR、模板等）完全不在 POC 范围。

## 4. 技术欠债矩阵

### 4.1 既有 TD（ADR-10 §4，原样保留）

| TD | 问题 | 原优先级 | 责任阶段 | POC 现状/证据 | 本阶段核验 | 第 11 阶段门禁 |
|---|---|---|---|---|---|---|
| TD-001 | 多租户/项目/原端点授权 | P0 | 15/16 | 单租户；`fin_*` 有 tenant/project，Graph/ChatMemory 无 | 与源码一致（运行表无租户列） | 跨机构/项目/A/会话/thread/SSE/撤权负例全拒绝 |
| TD-002 | D/S/A 及 R/C 固定版本 | P0 | 12/13 | POC 无版本指针；`fin_task.conversation_id`/`checkpoint_ref` 为雏形 | 与 4 调整表一致 | AC07 旧 A 保留、迟到提交、换版测试 |
| TD-003 | 报告事实约束 | P0 | 14 | 报告金融段来自结果集，但未做结构化引用校验 | 与 POC-08“限定 PASS”一致 | 错误归属/金额/方向/比较期均拒绝 |
| TD-004 | 大规模流水取数 | P0 | 13/16 | 5 行 fixture，无 10 万笔/10 并发 | 未验证（POC 范围外） | DB 侧过滤/分页，10 万笔实测 |
| TD-005 | SQL 授权数据面 | P0（V0.2 前） | 15/16 | `s2_dataagent_ro` 只读账号，无投影/AST/资源门禁 | 未验证 | 独立投影、最小账号、越权负例 |
| TD-006 | 分布式任务与恢复 | P0（多实例前） | 13/14/16 | 单实例 checkpoint；重启可恢复但未做多实例 | 与 POC-12 PARTIAL 一致 | 租约/fencing/epoch、旧 worker、取消 |
| TD-007 | Feasibility 非确定性 | P1 | 14 | 真实 plan 存在失败/重试 | 与 POC-03 一致 | 30 问评估含失败轮与拒识 |
| TD-008 | Schema 向量持久化 | P1 | 11/14 | `SimpleVectorStore` 进程内，重启丢向量；需重跑 init | 与 ENV-01 一致 | 持久化/重建 + 授权过滤 |
| TD-009 | 多轮人工审核与上下文 | P1 | 14 | 仅单轮审批恢复 | 与 POC-12 一致 | 多轮、旧 epoch、换 A 不串上下文 |
| TD-010 | Agent 耗时与 Token | P1 | 14/16 | 单次约 95s，非 SLA | 未量化 | P95/Token 记录与门槛 |
| TD-011 | 长静默/取消/前端体验 | P1 | 15/16 | 40s 静默、无停止按钮、SSE 缓冲（ENV-03） | 与 S5 known-issues 一致 | 心跳、取消、断流重连 |
| TD-012 | 上游缺陷与同题回归 | P1 | 13/16 | `human_next` END 不一致、Python fallback 未重置、Prompt 示例、PromptConstantTest 同步；S5 同题 SQL 日志缺失 | 与 UP-01..04、POC-10 一致 | 原题回归 + 原始日志 |
| TD-013 | 前端生产构建/部署 | P1 | 11/16 | 仅 Nuxt dev + headless Edge | 与 POC-09 限定一致 | frozen lockfile、生产构建、TLS/SSE |
| TD-014 | 测试进程资源释放 | P2 | 13/16 | Surefire 退出告警存在 | 未复核 | 无泄漏、稳定退出 |
| TD-015 | 许可证/依赖/凭证保护 | P0 | 11/16 | POC 配置文件含本机 DB 默认口令；`datasource.password` 明文；LICENSE/NOTICE 未审 | 新增明文凭证证据（见 TD-018） | 完整许可证清单、凭证不入 Git/加密 |
| TD-016 | 上游表与跨库引用核对 | P0 | 11/13 | 上游 13 表、10 FK、2 级联已核验；候选 DDL 未执行 | **本阶段完成静态核对**（12/13 缺陷见 D-02） | 空库执行候选 DDL + 对账，不改上游 FK |

### 4.2 新增 TD（本阶段发现，不替代/不降级原 TD）

| TD | 问题 | 优先级 | 责任阶段 | 证据 | 可执行退出条件 |
|---|---|---|---|---|---|
| TD-017 | 上游入口鉴权旁路与密钥回显 | **P0** | 15 | `WebFluxSecurityConfiguration.java:65-68`：仅 `GET /api/stream/search` 要求认证，`anyExchange().permitAll()`；`AgentApiKeyReactiveAuthenticationManager.java:53-55`：`apiKeyEnabled != 1` 时直接返回 authenticated、不校验密钥；`AgentController.java:163`：重置 API Key 的响应返回原始 `apiKey`，而管理端点本身无认证 | 所有业务/管理端点默认拒绝；API Key 关闭时不得放行；响应不含原始密钥；越权负例通过 |
| TD-018 | 明文凭证与密钥存储 | **P0** | 15/16 | `datasource.password` 明文列（`schema.sql:106`，注释写“加密存储”但无加密逻辑）且 `DatasourceServiceImpl.java:196` 直接 `setPassword`；`model_config.api_key`/`proxy_password` 明文列（`schema.sql:253,269`）；`ApiKeyCredentialService.java:42-44` 对非 `{` 开头的存量 key 做明文等值比较；提示词/证据含本机配置 | 凭证加密或外部密钥管理；日志/响应/证据扫描无明文；轮换与保留策略验证 |
| TD-019 | 4 张调整表的约束与列序缺陷 | **P1** | 11/12 | `created_at` 不在末列（`01:680-684/735-741/760-762/799-802`）；`fin_task` UK 含可空列（`01:1252`）；`fin_draft_member`/`fin_snapshot_member` PK 与 UK 冲突（`01:822-824`、`:916` 段）；`fin_config_version.config_type` 无 CHECK | 修订 DDL 并在空库执行；约束负例（NULL、重复版本、非法 config_type）均被拒绝 |

> TD-017 与 TD-001/TD-015 不重叠：TD-001 是跨租户授权模型，TD-015 是许可证与“凭证不入 Git”，TD-017 是**入口放行与密钥回显**的具体缺陷；TD-018 是**存储层明文**。三者可并行关闭。

### 4.3 欠债关闭顺序（建议）

1. 第 11 阶段：TD-008/013/015/016/019 + TD-018 的配置侧；先修“上游 12→13 表”与 4 表 DDL。
2. 第 12/13 阶段：TD-002/004/006/012/014；建立版本指针与大规模取数。
3. 第 14 阶段：TD-003/007/009/010；报告事实约束与多轮审核。
4. 第 15/16 阶段：TD-001/005/011/017 + TD-018 的存储侧；安全与多实例验收。

## 5. 结论

- 复用判断：Graph 16 节点中 13 个原样复用、3 个扩展、1 个新增；基础设施中鉴权/凭证/运行表三处**不可直接产品化**，分别由 TD-017、TD-018、TD-001/TD-006 承接。
- 功能边界：108 项中 POC 只对 F07/F10 的核心链路与 F06/F11/F12 的部分能力有证据；V0.1 的 57 项仍需按域补齐，V0.2/V0.3 未进入 POC。
- 欠债：16 项既有 TD 全部保留；新增 3 项中 2 项为 P0 安全类，建议在第 11 阶段即启动 TD-017/TD-018 的配置侧整改，不等待第 15 阶段。
- 本矩阵不改变 POC 结论（GO 有条件），也不构成生产就绪声明。
