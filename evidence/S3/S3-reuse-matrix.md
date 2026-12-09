---
title: "S3 上游复用与51张候选表映射"
stage: S3
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S3 上游复用与51张候选表映射

状态约定：VERIFIED＝固定源码或指定依赖字节码确认；OBSERVED＝已有 S2 运行证据；PROPOSED＝S4 候选方案；UNKNOWN＝未验证。静态路径可达不等于运行通过。所有源码链接指向独立固定基线副本，路径及行号在 source-anchors.json 中可校验。

## 上游能力与管理库

| 责任 | 上游真实对象/证据 | 建议 |
| --- | --- | --- |
| Agent | agent / Agent实体与服务；[data-agent-management/src/main/resources/sql/schema.sql:4](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/resources/sql/schema.sql:4)（CREATE TABLE IF NOT EXISTS agent） | 保留Runtime与Agent配置；增加受控能力，不建金融Agent Runtime |
| Datasource | datasource、agent_datasource；DatabaseUtil/Accessor | 保留连接与schema能力；业务金融表不是管理库替代 |
| 知识 | agent_knowledge / business_knowledge；向量存储另层 | 复用检索，不把知识文档当交易原始证据 |
| 语义 | semantic_model | 复用指标业务描述；金额计算仍确定性服务 |
| 关系 | logical_relation | 复用逻辑schema关联；不自动为fin_*建立物理FK |
| 会话/消息 | chat_session/chat_message；ChatSessionService/ChatMessageService | 复用对话、timeline、历史；项目/租户绑定另评审 |
| Checkpoint | graph-core MysqlSaver 的 GRAPH_THREAD/GRAPH_CHECKPOINT | 保留，区别于永久执行/业务审计 |
| 执行记录 | step_N状态、timeline、Langfuse；schema.sql无独立tool_execution表 | 金融tool_execution可作审计桥，不重复实现运行引擎 |
| 配置 | model_config/user_prompt_config、agent_preset_question | 模型/Prompt运行配置与金融不可变规则版本分责 |

管理库schema共有12个CREATE TABLE：agent、business_knowledge、semantic_model、agent_knowledge、datasource、logical_relation、agent_datasource、agent_preset_question、chat_session、chat_message、user_prompt_config、model_config。checkpoint由依赖初始化；ChatMemory JDBC等依赖自带表不能靠这12表计数排除，当前在线完整schema未核查（UNKNOWN）。

## 第09阶段候选模型逐表映射

来源 docs/05.domain/schema-model.json 和 sql/01-schema-candidate.sql，共 51 表。以下建议全为PROPOSED，不删除/改名/修改正式模型。ADR-09继续有效：fin_*无物理FK，以logical_references及审计规则保障；上游现存FK保留。候选模型版本/约束是否生产可用不由此次源码复用研究替代。

| 候选表 | 领域/职责 | 对应上游能力 | 建议 |
| --- | --- | --- | --- |
| fin_tenant | 授权 / 机构与隔离根 | 安全配置 / Agent | 保留金融授权；Agent不是tenant或用户身份，隔离待验证 |
| fin_user | 授权 / 机构内用户，认证身份由可信提供者解析 | 安全配置 / Agent | 保留金融授权；Agent不是tenant或用户身份，隔离待验证 |
| fin_role | 授权 / 机构角色及权限映射（权限码受控） | 安全配置 / Agent | 保留金融授权；Agent不是tenant或用户身份，隔离待验证 |
| fin_user_role | 授权 / 用户角色分配 | 安全配置 / Agent | 保留金融授权；Agent不是tenant或用户身份，隔离待验证 |
| fin_project | 授权 / 单企业尽调项目；当前主体名称仅供工作区显示 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；单企业尽调项目；当前主体名称仅供工作区显示无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_project_member | 授权 / 项目成员和范围授权；机构角色不自动获得流水访问 | 安全配置 / Agent | 保留金融授权；Agent不是tenant或用户身份，隔离待验证 |
| fin_config_version | 配置 / 已发布的模板、字典、计算器配置、风险与报告规则版本 | model_config / user_prompt_config / agent | 分开保留：上游运行配置≠不可变金融规则版本；可记录配置引用/hash |
| fin_account | 流水 / 稳定账户标识，账户信息版本随快照固定 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；稳定账户标识，账户信息版本随快照固定无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_account_version | 流水 / 不可变账户资料版本：归属、加密账号、覆盖有效期 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；不可变账户资料版本：归属、加密账号、覆盖有效期无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_file | 流水 / 原件及替换关系，哈希唯一不泄漏跨项目存在性 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；原件及替换关系，哈希唯一不泄漏跨项目存在性无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_draft | 版本 / 可修订草稿头；固定修订号控制并发 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；可修订草稿头；固定修订号控制并发无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_import_batch | 流水 / 导入批次：每次明确模板版本与草稿，记录行数对账 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；导入批次：每次明确模板版本与草稿，记录行数对账无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_raw_record | 流水 / 不可变原始抽取记录，包括失败/排除位置 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；不可变原始抽取记录，包括失败/排除位置无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_transaction | 流水 / 稳定交易ID，不以弱指纹自动合并 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；稳定交易ID，不以弱指纹自动合并无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_transaction_version | 流水 / 不可变标准记录，含有效性与来源 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；不可变标准记录，含有效性与来源无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_transaction_source | 流水 / 同一标准版本的其他原始来源，重复确认证据 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；同一标准版本的其他原始来源，重复确认证据无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_classification_version | 分类 / 不可变分类版本；候选与已确认独立，绑定标准版本 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；不可变分类版本；候选与已确认独立，绑定标准版本无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_entity_version | 关系 / 对手实体版本：身份归一化与关系确认依据 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；对手实体版本：身份归一化与关系确认依据无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_dq_run | 核验 / 固定草稿修订号、规则集及核验结果 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；固定草稿修订号、规则集及核验结果无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_dq_result | 核验 / 每规则每对象的执行结果，含通过/不可核验/错误 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；每规则每对象的执行结果，含通过/不可核验/错误无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_dq_review | 核验 / 追加核验复核意见，旧意见不可覆盖 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；追加核验复核意见，旧意见不可覆盖无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_snapshot | 版本 / 不可变S头，固定DQ运行和资料范围 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；不可变S头，固定DQ运行和资料范围无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_draft_account | 版本 / draft 账户版本与可信覆盖区间清单 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；draft 账户版本与可信覆盖区间清单无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_draft_file | 版本 / draft 文件及解析批次清单（含排除依据） | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；draft 文件及解析批次清单（含排除依据）无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_draft_member | 版本 / draft 交易、标准版本、分类版本及对手版本引用 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；draft 交易、标准版本、分类版本及对手版本引用无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_draft_transfer | 关系 / draft 已确认内部互转配对（两端完整引用） | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；draft 已确认内部互转配对（两端完整引用）无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_snapshot_account | 版本 / snapshot 账户版本与可信覆盖区间清单 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；snapshot 账户版本与可信覆盖区间清单无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_snapshot_file | 版本 / snapshot 文件及解析批次清单（含排除依据） | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；snapshot 文件及解析批次清单（含排除依据）无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_snapshot_member | 版本 / snapshot 交易、标准版本、分类版本及对手版本引用 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；snapshot 交易、标准版本、分类版本及对手版本引用无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_snapshot_transfer | 关系 / snapshot 已确认内部互转配对（两端完整引用） | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；snapshot 已确认内部互转配对（两端完整引用）无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_analysis | 分析 / A候选，固定S、代数、计算配置、预期结果清单；完成后不可改 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；A候选，固定S、代数、计算配置、预期结果清单；完成后不可改无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_project_head | 版本 / 项目发布指针与分析目标；一项目一行 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；项目发布指针与分析目标；一项目一行无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_analysis_scope | 分析 / 不可变分析范围：账户/期间/口径/维度/权限策略摘要 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；不可变分析范围：账户/期间/口径/维度/权限策略摘要无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_evidence_set | 分析 / 证据清单或可复现查询规范，绑定A与范围 | SQL结果step_N / EVIDENCE | 保留金融结果与交易证据；上游EVIDENCE是检索文本，不等于证据集合 |
| fin_evidence_member | 分析 / 显式参与/排除/配对证据，固定标准版本 | SQL结果step_N / EVIDENCE | 保留金融结果与交易证据；上游EVIDENCE是检索文本，不等于证据集合 |
| fin_metric_result | 分析 / 固定指标结果，数值或序列及局限；同A/范围/指标唯一 | SQL结果step_N / EVIDENCE | 保留金融结果与交易证据；上游EVIDENCE是检索文本，不等于证据集合 |
| fin_risk_result | 风险 / 每规则每范围对象一次执行，质量根因单独映射 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；每规则每范围对象一次执行，质量根因单独映射无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_risk_review | 风险 / 人工确认/排除风险线索，独立于A结果 | Datasource + 原SQL/Schema能力（访问层） | 保留金融领域模型；人工确认/排除风险线索，独立于A结果无上游同义业务表，可复用访问/分析能力，不合并业务事实 |
| fin_task | 任务 / 持久化任务：幂等、租约、fencing、输入固定 | GraphRuntime / checkpoint | 复用调度步骤概念；保留业务任务状态机/幂等与审计；异步长期任务整合待验证 |
| fin_task_step | 任务 / 步骤级幂等产物与执行记录 | GraphRuntime / checkpoint | 复用调度步骤概念；保留业务任务状态机/幂等与审计；异步长期任务整合待验证 |
| fin_task_event | 任务 / 可重放SSE事件，递增序号 | GraphRuntime / checkpoint | 复用调度步骤概念；保留业务任务状态机/幂等与审计；异步长期任务整合待验证 |
| fin_conversation | Agent / 会话固定A；换版创建新分支 | chat_session / chat_message | 合并职责候选：复用会话UI与存储接口，金融项目/tenant/snapshot关联需扩展；不直接删候选表 |
| fin_message | Agent / 授权会话消息与结构化引用，敏感内容加密 | chat_session / chat_message | 合并职责候选：复用会话UI与存储接口，金融项目/tenant/snapshot关联需扩展；不直接删候选表 |
| fin_tool_execution | Agent / 工具调用审计，记录脱敏参数和结果引用 | Graph checkpoint / timeline / Langfuse | 复用执行入口，保留金融审计索引；checkpoint会release，不能替代审计台账 |
| fin_query_projection | Agent / 只读分析投影元数据；不存凭证或真实明细 | Datasource / schema recall / logical_relation | 复用查询入口，保留金融投影与snapshot权限约束，不能映射为任意datasource |
| fin_report | 报告 / 稳定报告标识 | ReportGenerator / chat_message timeline | 复用生成展示；保留金融版本、审批、指标引用与制品，不把聊天记录当法定报告版本 |
| fin_report_version | 报告 / 不可变报告内容修订；审批状态单独流转 | ReportGenerator / chat_message timeline | 复用生成展示；保留金融版本、审批、指标引用与制品，不把聊天记录当法定报告版本 |
| fin_report_metric_ref | 报告 / 报告章节引用同A指标，禁止跨分析版本拼接 | ReportGenerator / chat_message timeline | 复用生成展示；保留金融版本、审批、指标引用与制品，不把聊天记录当法定报告版本 |
| fin_report_action | 报告 / 提交、退回、审批、发布的追加记录 | ReportGenerator / chat_message timeline | 复用生成展示；保留金融版本、审批、指标引用与制品，不把聊天记录当法定报告版本 |
| fin_report_artifact | 报告 / 授权导出产物元信息，不作为公开链接 | ReportGenerator / chat_message timeline | 复用生成展示；保留金融版本、审批、指标引用与制品，不把聊天记录当法定报告版本 |
| fin_audit_event | 治理 / 追加审计：权限、修订、外发、导出等；支持机构级事件 | Langfuse / timeline | 保留不可替代审计；运行日志不是完整业务审计 |

## 运行能力复用结论

保留原Agent服务、GraphRuntime、16节点、Planner/Executor主流程、知识与Schema召回、SQL自动修复、Python、ReportGenerator模型调用、GraphService/SSE、前端聊天/表格/报告、MysqlSaver/人工审核。扩展只有一个确定性计算节点及其输入/输出边界。FINANCIAL_METRIC_NODE是工具类型，不是第二Agent；6个既有核心Java类的局部修改见change-manifest。

待验证：正式项目/租户授权如何绑定Agent/datasource/thread、长期任务与checkpoint生命周期、金融报表版本与聊天消息存储的关联、51表中候选重复责任最终合并。S4 POC不应提前建这51表，也不预先宣称第11阶段建库可开始。
