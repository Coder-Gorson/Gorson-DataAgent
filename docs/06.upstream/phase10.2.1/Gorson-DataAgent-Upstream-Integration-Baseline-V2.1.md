---
title: Gorson-DataAgent 上游源码与二次开发集成基线
type: upstream-integration
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-09'
version: '2.1'
phase: '10.2.1'
tags:
- DataAgent
- 金融科技
- 架构设计
---

# Gorson-DataAgent 上游源码与二次开发集成基线 V2.1

> 本文是第10阶段源码分析/集成设计的 V2.1 综合替代入口。原S3源码行号清单和S4/S5补丁留作证据，不假装本轮独立读取完整上游735文件。

## 1. 固定基线与实际扩展

| 项目 | 基线/结果 | 证据 |
|---|---|---|
| 正式 dev 基线 | `68494f10e59d6169167e564568b122fc24156079` | T01/远程核对 |
| POC 代码提交 | `4b72626f9de6e806c0dcd732a5f8387b72dafa95` | 32代码文件 |
| POC 冻结标签 | `poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c` | 50脱敏文档及代码 |
| 上游 SHA | `27e7baa85db868a7364a977031f8f705d5988f1c` | S3-summary / S5-environment |
| 补丁 | 32文件、17新增15修改；331441 bytes | S5/patches/s5-full.patch |
| 补丁SHA256 | `ae7968233f551b4b3a8f8705a9b2ba226befa1600fa75185471228a3042bf1ea` | 本轮从ZIP字节独立计算 |
| 真实混合分析 | SQL → FinancialMetric → Report | S5/real-model-plans/case3-mixed-plan-* |
| 构建 | 1814/0/0/0；JaCoCo门禁；VERIFY_EXIT=0 | S5/logs/s5-final-verify.log |

## 2. 复用与扩展矩阵

| 组件 | V2.1处理 | 生产化约束 |
|---|---|---|
| 原 Graph/Planner/Executor | 复用主链，增量工具类型 | 原始参数严格白名单、服务端授权、范围/版本固定 |
| 原检索与 Schema | 复用 | 向量持久化、授权前置过滤；SimpleVectorStore重启问题 |
| 原 SQL生成/修复/执行 | V0.2复用 | 隔离投影/只读账号；V0.1金融动态SQL关闭 |
| 原 Python | 保留，V0.3才开放金融场景 | 回归与隔离沙箱未验证 |
| 原 ReportGenerator | 复用组织与模型调用 | 事实结构化，Java渲染与业务草稿发布门禁 |
| 原 SSE / Nuxt | 复用 | 统一鉴权、任务状态与断流/取消、生产构建 |
| 原 MysqlSaver / GraphServiceImpl | 复用技术恢复 | 单实例POC证据；分布式业务任务协调待设计 |
| 原数据源/模型/知识/会话管理 | 复用 | 秘密管理、租户授权、正文保护及审计 |
| 金融领域 | 自研 | 数据导入、核验、分类、版本、确定性计算、证据及审批 |

![原Graph扩展](diagrams/AR-02.svg)

## 3. 上游表职责映射（13个管理表 + 运行表）

来源为 `poc-v1.0` 固定源码 `data-agent-management/src/main/resources/sql/schema.sql`，以及 T04 本地源码盘点。13张管理表、145列、10个物理FK；原 S3 复用矩阵漏 agent_datasource_tables，V2.0 本表漏 agent_preset_question，均在本版纠正而不改写冻结历史。依赖运行时DDL仍未完整验证。

| 上游表 | 复用 | 金融边界 |
|---|---|---|
| agent | 原智能体定义 | fin_project 仍独立，不以 agentId授权 |
| datasource | 原连接配置 | fin_query_projection 绑定实际授权数据源身份 |
| agent_datasource | 原关联配置 | 重新校验绑定与实际访问；不能用关联代替授权 |
| agent_datasource_tables | 原表选择 | 仅元数据，不是数据库安全边界 |
| agent_preset_question | 原预设问题 | 可复用为交互提示，不替代固定指标契约或授权 |
| semantic_model | 原业务语义 | 金融配置版本另存 fin_config_version |
| business_knowledge | 原知识检索 | 不能替代已发布指标/分类规则 |
| agent_knowledge | 原知识关联 | 机构、项目、版本过滤必须有效 |
| logical_relation | 原表关系元数据 | 不是金融互转、主体关系或物理FK |
| chat_session | 原会话正文所属会话 | fin_conversation 仅绑定固定A与权限 |
| chat_message | 原消息正文 | fin_message 仅引用、hash、结构化证据；不重复正文 |
| model_config | 原模型定义/配置 | 凭证管理与真实数据外发策略另设门禁 |
| user_prompt_config | 原Prompt配置 | 金融规则/模板发布版本不由自由Prompt替代 |
| GRAPH_THREAD / GRAPH_CHECKPOINT | 原运行时技术恢复 | fin_task 引用thread/当前pause；不替代业务任务与审计 |
| SPRING_AI_CHAT_MEMORY（待核） | 依赖JDBC记忆存储候选 | 不等同于 chat_session/chat_message 正文；真实DDL/配置/初始化归属待核 |

### 3.1 逐表静态统计（不含依赖运行表）

| 表名 | 列数 | 物理FK数 |
|---|---:|---:|
| `agent` | 13 | 0 |
| `business_knowledge` | 11 | 1 |
| `semantic_model` | 13 | 1 |
| `agent_knowledge` | 18 | 1 |
| `datasource` | 15 | 0 |
| `logical_relation` | 11 | 1 |
| `agent_datasource` | 6 | 2 |
| `agent_preset_question` | 7 | 1 |
| `chat_session` | 8 | 1 |
| `chat_message` | 7 | 1 |
| `user_prompt_config` | 12 | 0 |
| `agent_datasource_tables` | 5 | 1 |
| `model_config` | 19 | 0 |
| 合计 | 145 | 10 |

`agent_datasource_tables` 五列：id、agent_datasource_id、table_name、create_time、update_time；唯一键 `(agent_datasource_id, table_name)`；一个 FK 指向 agent_datasource.id，含 UPDATE 和 DELETE CASCADE，不是两个FK。十个FK均包含 DELETE CASCADE：business_knowledge/semantic_model/agent_knowledge/agent_datasource/agent_preset_question/chat_session 指向 agent，logical_relation/agent_datasource 指向 datasource，chat_message 指向 chat_session，agent_datasource_tables 指向 agent_datasource。禁止通过直接上游删除绕过金融绑定保护。

运行时 `GRAPH_THREAD`、`GRAPH_CHECKPOINT` 及 `SPRING_AI_CHAT_MEMORY` 为依赖建表候选，T04未取得完整 JAR/DDL 原文；不得将 13+3 写成已经运行验证的16张表，不修改 graph-core 的物理表或添加租户列直到兼容性验证。会话正文、技术记忆与 checkpoint 归属需分别核验。

固定源码入口：[schema.sql](https://github.com/Coder-Gorson/Gorson-DataAgent/blob/8093bd6a518f3f96aa6ff77141f3345c7e2a344c/data-agent-management/src/main/resources/sql/schema.sql)。T04 报告原始144列与错误的级联计数保留为历史，以上是评审勘误。

## 4. 51张候选表逐项复核

保留所有业务生命周期独立性；4表调整、47表结构保留。不能为了减少表数强行用上游配置、历史或 checkpoint 替代金融快照、审批与审计。

| 金融表 | 策略 | 复用/保留依据 |
|---|---|---|
| `fin_tenant` | 保留 | 机构授权不是Agent配置 |
| `fin_user` | 保留 | 认证主体映射需正式鉴权 |
| `fin_role` | 保留 | 金融权限码与职责分离 |
| `fin_user_role` | 保留 | 机构角色分配 |
| `fin_project` | 保留 | 业务尽调项目独立于agent |
| `fin_project_member` | 保留 | 项目范围与字段授权 |
| `fin_config_version` | 保留 | 已发布规则/口径/模板不可变，与Prompt或知识配置不同 |
| `fin_account` | 保留 | 稳定账户标识，账户信息版本随快照固定；上游通用数据分析不承担该金融业务不变量 |
| `fin_account_version` | 保留 | 不可变账户资料版本：归属、加密账号、覆盖有效期；上游通用数据分析不承担该金融业务不变量 |
| `fin_file` | 保留 | 原件及替换关系，哈希唯一不泄漏跨项目存在性；上游通用数据分析不承担该金融业务不变量 |
| `fin_draft` | 保留 | 可修订草稿头；固定修订号控制并发；上游通用数据分析不承担该金融业务不变量 |
| `fin_import_batch` | 保留 | 导入批次：每次明确模板版本与草稿，记录行数对账；上游通用数据分析不承担该金融业务不变量 |
| `fin_raw_record` | 保留 | 不可变原始抽取记录，包括失败/排除位置；上游通用数据分析不承担该金融业务不变量 |
| `fin_transaction` | 保留 | 稳定交易ID，不以弱指纹自动合并；上游通用数据分析不承担该金融业务不变量 |
| `fin_transaction_version` | 保留 | 不可变标准记录，含有效性与来源；上游通用数据分析不承担该金融业务不变量 |
| `fin_transaction_source` | 保留 | 同一标准版本的其他原始来源，重复确认证据；上游通用数据分析不承担该金融业务不变量 |
| `fin_classification_version` | 保留 | 不可变分类版本；候选与已确认独立，绑定标准版本；上游通用数据分析不承担该金融业务不变量 |
| `fin_entity_version` | 保留 | 对手实体版本：身份归一化与关系确认依据；上游通用数据分析不承担该金融业务不变量 |
| `fin_dq_run` | 保留 | 固定草稿修订号、规则集及核验结果；上游通用数据分析不承担该金融业务不变量 |
| `fin_dq_result` | 保留 | 每规则每对象的执行结果，含通过/不可核验/错误；上游通用数据分析不承担该金融业务不变量 |
| `fin_dq_review` | 保留 | 追加核验复核意见，旧意见不可覆盖；上游通用数据分析不承担该金融业务不变量 |
| `fin_snapshot` | 保留 | 不可变S头，固定DQ运行和资料范围；上游通用数据分析不承担该金融业务不变量 |
| `fin_draft_account` | 保留 | draft 账户版本与可信覆盖区间清单；上游通用数据分析不承担该金融业务不变量 |
| `fin_draft_file` | 保留 | draft 文件及解析批次清单（含排除依据）；上游通用数据分析不承担该金融业务不变量 |
| `fin_draft_member` | 保留 | draft 交易、标准版本、分类版本及对手版本引用；上游通用数据分析不承担该金融业务不变量 |
| `fin_draft_transfer` | 保留 | draft 已确认内部互转配对（两端完整引用）；上游通用数据分析不承担该金融业务不变量 |
| `fin_snapshot_account` | 保留 | snapshot 账户版本与可信覆盖区间清单；上游通用数据分析不承担该金融业务不变量 |
| `fin_snapshot_file` | 保留 | snapshot 文件及解析批次清单（含排除依据）；上游通用数据分析不承担该金融业务不变量 |
| `fin_snapshot_member` | 保留 | snapshot 交易、标准版本、分类版本及对手版本引用；上游通用数据分析不承担该金融业务不变量 |
| `fin_snapshot_transfer` | 保留 | snapshot 已确认内部互转配对（两端完整引用）；上游通用数据分析不承担该金融业务不变量 |
| `fin_analysis` | 保留 | A候选，固定S、代数、计算配置、预期结果清单；完成后不可改；上游通用数据分析不承担该金融业务不变量 |
| `fin_project_head` | 保留 | 项目发布指针与分析目标；一项目一行；上游通用数据分析不承担该金融业务不变量 |
| `fin_analysis_scope` | 保留 | 不可变分析范围：账户/期间/口径/维度/权限策略摘要；上游通用数据分析不承担该金融业务不变量 |
| `fin_evidence_set` | 保留 | 证据清单或可复现查询规范，绑定A与范围；上游通用数据分析不承担该金融业务不变量 |
| `fin_evidence_member` | 保留 | 显式参与/排除/配对证据，固定标准版本；上游通用数据分析不承担该金融业务不变量 |
| `fin_metric_result` | 保留 | 固定指标结果，数值或序列及局限；同A/范围/指标唯一；上游通用数据分析不承担该金融业务不变量 |
| `fin_risk_result` | 保留 | 每规则每范围对象一次执行，质量根因单独映射；上游通用数据分析不承担该金融业务不变量 |
| `fin_risk_review` | 保留 | 人工确认/排除风险线索，独立于A结果；上游通用数据分析不承担该金融业务不变量 |
| `fin_task` | 调整 | 业务租约/幂等/恢复轮次独立于Graph；增加thread绑定 |
| `fin_task_step` | 保留 | 业务产物提交与fencing，不复制step_N临时状态 |
| `fin_task_event` | 保留 | 业务可重放进度，非原SSE token镜像 |
| `fin_conversation` | 调整 | 复用chat_session正文/标题管理；仅金融固定A绑定 |
| `fin_message` | 调整 | 复用chat_message正文；仅证据索引与hash |
| `fin_tool_execution` | 保留 | 金融授权与结果审计，不以技术日志代替 |
| `fin_query_projection` | 调整 | 复用datasource配置，金融投影身份/权限独立 |
| `fin_report` | 保留 | 正式报告生命周期非聊天记录 |
| `fin_report_version` | 保留 | 不可变正文与已审批修订 |
| `fin_report_metric_ref` | 保留 | 正式事实引用同A |
| `fin_report_action` | 保留 | 独立人工审批记录 |
| `fin_report_artifact` | 保留 | 受控导出记录 |
| `fin_audit_event` | 保留 | 金融业务审计非运行日志 |

## 5. POC到生产的改造边界

- 保留 S5 patch 为可复用原型，不能把固定 Agent 5 / datasource 3、单账户、单月、fixture、六指标硬编码或本机权限配置直接带入正式功能。
- `FinancialMetricService` 取数改为授权应用端口；已发布A的指标和证据直接查询，不每次全表计算；批量计算在DB侧过滤/聚合或游标批处理。
- 原结果 JSON 对接原 ReportGenerator，正式事实渲染依据结构化引用；百分比、比较期、方向、风险事实和证据不可从自由文案推断。
- 固定数据源ID仍不足以授权，验证实际连接及投影身份，同配置执行，撤权后丢弃在途结果。
- 所有原 API（含模型、数据源、会话、Graph恢复、SSE）纳入认证与项目范围，未经验证的通用管理功能默认不对普通金融用户开放。
- V0.2动态SQL只访问专用投影；V0.3金融Python/MCP隔离后开放。

### 5.1 拒绝直接复用的安全路径

TD-017/018 的源码依据、目标认证规则、密钥单向验证与第三方秘密认证加密分工见[总体架构](Gorson-DataAgent-System-Architecture-V2.1.md)第13节。上游入口、凭证生命周期和旧会话权限不能只复制 POC 配置；未经授权的生成/轮换必须拒绝，授权后的新密钥仅一次性展示。上游静态16节点/37展开边 → POC17/39（新增 FINANCIAL_METRIC_NODE 与两条展开边），非两套Graph。

## 6. 第11阶段输入

固定源码/POM/effective-POM/依赖树、前端锁文件、实际构建工具入口、许可证清单、原 schema.sql 与表生命周期、SQL安全和向量持久化的兼容性实证。当前 S5 环境存在 Redis/ES 容器，不等于 DataAgent 已验证 Redis/ES 应用集成。
