---
title: Gorson-DataAgent 领域模型设计
type: domain-model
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

# Gorson-DataAgent 领域模型设计 V2.1

> 第09阶段 V2.1；结合 POC 的原 Graph 复用，保留金融聚合、业务版本及权限，调整会话与运行状态所有权。

## 1. 领域边界与聚合策略

采用模块化单体中的逻辑限界上下文，而非八个独立服务。Project 不是持有十万笔交易的巨大聚合；交易、文件、任务、快照及报告分别控制事务。跨聚合使用稳定 ID 和不可变版本引用。权限由应用服务前置并在异步提交时重新验证；领域计算器不直接读取数据库或调用模型。

![DM-01 领域上下文与业务端口](diagrams/DM-01.svg)

[绘图源文件](diagrams/DM-01.dot) · [SVG](diagrams/DM-01.svg)

| 上下文 | 聚合根与实体 | 核心不变量 | 需求 |
|---|---|---|---|
| 权限 | Tenant、Project、ProjectMember | 项目范围默认拒绝，撤权即失效 | F01/F02 |
| 流水 | Account、StatementFile、ImportBatch、Transaction | 原件与原始行不可变；交易修订新增版本；零额不进入有效交易 | F02–F04 |
| 分类与核验 | ClassificationRevision、QualityRun、QualityIssue | AI候选不作为已确认经营收入；阻断门禁，错误不能当通过 | F05/F06 |
| 数据版本 | Draft、Snapshot、ProjectHead | revision控制修改；S发布不可变；当前A仅在完整计算时更新 | F05/F07 |
| 专业分析 | Analysis、AnalysisScope、MetricResult、EvidenceSet | 固定S及规则，范围统一，NA与ERROR分离 | F07/F08/F09 |
| 关系与风险 | CounterpartyRevision、TransferPair、RiskResult、RiskReview | 互转双边确认；候选不能用于确认指标；复核追加 | F08/F09 |
| 智能分析 | ConversationBinding、MessageReference、AnalysisTask、ToolExecution | 会话绑定A，原交互正文由上游维护，金融证据引用及授权由金融域控制 | F10/F12 |
| 报告 | Report、ReportRevision、ApprovalAction | 固定A、禁止本人审批、历史文本及意见不覆盖 | F11 |

## 2. 值对象与领域契约

| 值对象 | 字段和校验 |
|---|---|
| ProjectKey | tenantId + projectId；不可由模型授予 |
| Money | CNY + BigDecimal；正绝对额与 IN/OUT 分离；余额可负 |
| BookingDate | 本地入账日，时间可空；按 Asia/Shanghai 转换期间 |
| SourceLocation | XLSX sheet/1基行；CSV逻辑记录和物理行范围；PDF页码及区域 |
| RecordRef | transactionId + recordVersion + scope；分类引用必须匹配记录版本 |
| ClassificationRef | recordRef + classificationVersion；未确认按UNKNOWN统计 |
| Scope | 账户集合、起止日均含、GROSS/CONSOLIDATED、受控筛选 |
| MetricValue | 数值/序列、unit、OK/PARTIAL/NA、limitations、evidenceId |
| EvidenceRef | A、scope、resultId、成员或固定查询规范 |
| ConversationBinding | 金融 C、固定 A、owner、上游 namespace/sessionRef、授权版本；换 A 新建 C |
| GraphRunRef | 业务 task 与 namespace/threadRef 一对一；feedbackEpoch 与有效 checkpointRef |
| FactRef | A/scope/resultId、单位、证据、事实类型、版本；不以模型文字为真值 |
| TaskLease | taskId、owner、leaseUntil、fencingToken |

## 3. 聚合关系与版本

![DM-02 版本领域模型](diagrams/DM-02.svg)

[绘图源文件](diagrams/DM-02.dot) · [SVG](diagrams/DM-02.svg)

D为可修订草稿，S固定全部输入清单，A固定配置版本及实际结果，R/C绑定完整A。账户主体、项目期间等历史字段不能从当前项目头回查，写入S.subject_scope及账户版本；覆盖区间及证据在账户成员固化。S成员保留纳入与排除原因，分类候选可保留为输入但指标只使用确认状态。

### 3.1 领域不变量补充

- 交易 T 可以有多个不可变标准版本；每个草稿 D 或快照 S 对 T 仅有一条成员记录，选定单一标准/分类版本。不同 D/S 可以固定不同版本，已发布 S 不能覆盖。
- 互转两端引用须匹配同 D/S 的成员及记录版本，不能用同一交易的其他历史版本代替。V0.1 不写入对手实体引用，两字段同空；V0.2 才开放已确认实体与互转。
- AgentTask 业务身份由 tenant/project/task_type/idempotency_key 确定；未绑定 Graph 不等于重复任务，绑定后 namespace/threadRef 唯一。C 上的活跃任务不变量由应用事务锁保证。
- ConfigVersion 是已发布的规则/模板/字典及计算配置权威版本；模型 Prompt 和上游自由配置不能替代。绑定版本类型、内容摘要、发布状态及来源，A/R 必须保存固定引用。
- CredentialRef 是基础设施秘密引用而不是业务数据，领域和模型不直接读取秘密；用户身份、项目范围、API Key 身份相互独立，撤权优先于历史版本访问。

## 4. 领域命令与事务边界

| 命令 | 原子变更 | 拒绝条件 |
|---|---|---|
| RegisterFile | 原件元数据、任务登记 | 重复哈希返回既有记录；权限/类型不符拒绝 |
| AmendClassification | 新分类版本、草稿成员、revision、审计 | expectedRevision冲突；自动任务不得覆盖人工确认 |
| ResolveQuality | 新复核记录及必要修订 | 阻断项不能仅点确认，必须重新核验 |
| PublishSnapshot | S清单与DQ及固定复核意见绑定、head.latest、generation、A和任务 | 草稿修订不匹配、核验错误、阻断未解决 |
| CompleteAnalysis | 校验租约、清单完整、A完成、CAS当前指针 | 错误/取消/过期worker；迟到A只保留历史结果 |
| ConfirmTransfer | 草稿两端配对及revision | 双端非同主体、不同币种/金额、已占用或方向不一致 |
| CreateConversation | 本地PENDING绑定；原会话创建后核验归属并原子标为BOUND | 无完整A、无授权、歧义或重复上游引用 |
| StartAgentRun | 固定C/A、服务端计划范围；持久化task及唯一thread映射 | 同C有运行/等待任务、绑定无效、撤权 |
| ResumeAgentRun | 检查当前任务、pause ref、epoch及授权；CAS领取新token | 陈旧/歧义/重复反馈或版本不符 |
| IndexMessageReference | 核对原消息归属及正文hash，写结构化事实引用 | 上游会话不匹配、同引用不同hash、旧token |
| SubmitReport / ApproveReport | 修订状态、意见、审计 | 自审、无证据、滞后版本未处理 |

## 5. 领域事件与读模型

`FileRegistered`、`DraftRevised`、`SnapshotPublished`、`AnalysisCompleted`、`ReportSubmitted` 是候选业务事件名称，不引入消息队列；首期使用同事务的持久化任务及审计记录，事件重放由任务事件表负责。看板请求固定解析一次A；每个后续下钻携带A、重新授权，拒绝跨版本拼接。V0.1全量计算，V0.2才增加完整互转、动态SQL与风险。

## 6. 源码边界与所有权

| 对象 | 唯一所有者 | 不可混用 |
|---|---|---|
| 上游 Agent / Datasource / Model / Knowledge | DataAgent 管理模块 | 不作为金融项目、成员、规则发布或数据访问最终授权 |
| 上游 chat_session / chat_message | 原对话历史与正文 | 金融库不重复保存聊天正文；原持久化必须满足加密、脱敏、访问与删除策略后才能用真实数据 |
| 金融 C / MessageReference | fin_conversation / fin_message | 只保存绑定、固定A、内容哈希、结构化证据及审计引用；上游删除需受业务保护，不直接级联删除金融历史 |
| Graph thread / checkpoint | 原 Graph 技术恢复 | 不替代业务 task、审批、S/A 或审计 |
| 金融 A / Evidence / Report | 金融应用及领域 | 原聊天报告是交互输出，不是正式已审批报告 |

应用层端口负责从已完成A取数；适配器负责原 step_N / ResultSetBO / SSE。金融领域不得依赖原 Graph 对象、模型配置或上游 ORM。实际源文件映射见上游集成基线 V2.1。正式包、类、方法和事务边界在第13阶段细化。

## 参考基线

- PRD V1.0：F01–F12、AC01–AC12。
- Functional-Specification-V1.0：108项功能与版本交付边界。
- Interaction-Design-V1.0：工作区、版本联动与审批。
- Phase07：Transaction-Standard、Transaction-Classification、Data-Quality-Rules、Financial-Metrics、Risk-Rules、Due-Diligence-Report V1.0。
- System-Architecture-V2.1：ADR-01–08，第6、7、10、11、12节及 A01–A03 待决策项。

本文为正式领域候选设计；POC 已验证核心 Graph 接入，但本轮新增绑定、事务和业务数据模型未实现或实测。
