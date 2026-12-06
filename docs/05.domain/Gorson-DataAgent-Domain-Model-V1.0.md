---
title: Gorson-DataAgent 领域模型设计
type: domain-model
topic: 企业智能流水分析与现金流尽调
status: 待评审
created: 2026-12-03
version: '1.0'
phase: '09'
tags: [DataAgent, 金融科技, 领域模型, 数据架构]
---

# Gorson-DataAgent 领域模型设计 V1.0

> 第09阶段 · 设计评审稿。依据已认可 PRD、修复后的功能清单（57/38/13，共108项）、第06阶段交互设计、第07阶段六份业务规范和第08阶段 HLD 原文件。本轮为自主候选物理设计，未修改前序文件。第07/08阶段仍待评审；未审查 DataAgent 源码、未锁定依赖版本。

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
| 智能分析 | Conversation、AnalysisTask、ToolExecution | 会话绑定A，工具权限由服务端控制 | F10/F12 |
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
| TaskLease | taskId、owner、leaseUntil、fencingToken |

## 3. 聚合关系与版本

![DM-02 版本领域模型](diagrams/DM-02.svg)

[绘图源文件](diagrams/DM-02.dot) · [SVG](diagrams/DM-02.svg)

D为可修订草稿，S固定全部输入清单，A固定配置版本及实际结果，R/C绑定完整A。账户主体、项目期间等历史字段不能从当前项目头回查，写入S.subject_scope及账户版本；覆盖区间及证据在账户成员固化。S成员保留纳入与排除原因，分类候选可保留为输入但指标只使用确认状态。

## 4. 领域命令与事务边界

| 命令 | 原子变更 | 拒绝条件 |
|---|---|---|
| RegisterFile | 原件元数据、任务登记 | 重复哈希返回既有记录；权限/类型不符拒绝 |
| AmendClassification | 新分类版本、草稿成员、revision、审计 | expectedRevision冲突；自动任务不得覆盖人工确认 |
| ResolveQuality | 新复核记录及必要修订 | 阻断项不能仅点确认，必须重新核验 |
| PublishSnapshot | S清单与DQ及固定复核意见绑定、head.latest、generation、A和任务 | 草稿修订不匹配、核验错误、阻断未解决 |
| CompleteAnalysis | 校验租约、清单完整、A完成、CAS当前指针 | 错误/取消/过期worker；迟到A只保留历史结果 |
| ConfirmTransfer | 草稿两端配对及revision | 双端非同主体、不同币种/金额、已占用或方向不一致 |
| CreateConversation | 固定完整A、主体权限 | 无完整A或无授权 |
| SubmitReport / ApproveReport | 修订状态、意见、审计 | 自审、无证据、滞后版本未处理 |

## 5. 领域事件与读模型

`FileRegistered`、`DraftRevised`、`SnapshotPublished`、`AnalysisCompleted`、`ReportSubmitted` 是候选业务事件名称，不引入消息队列；首期使用同事务的持久化任务及审计记录，事件重放由任务事件表负责。看板请求固定解析一次A；每个后续下钻携带A、重新授权，拒绝跨版本拼接。V0.1全量计算，V0.2才增加完整互转、动态SQL与风险。

## 6. 源码边界

此阶段不定义真实上游 Java 类或包。第10阶段确认上游模块、API、BOM和可插拔能力；第13阶段再交付包图、类图和方法签名。

## 参考基线

- PRD V1.0：F01–F12、AC01–AC12。
- Functional-Specification-V1.0-fixed：108项功能与版本交付边界。
- Interaction-Design-V1.0：工作区、版本联动与审批。
- Phase07：Transaction-Standard、Transaction-Classification、Data-Quality-Rules、Financial-Metrics、Risk-Rules、Due-Diligence-Report V1.0。
- System-Architecture-V1.0：ADR-01–08，第6、7、10、11、12节及 A01–A03 待决策项。

本文的类名、表名、索引、状态映射及物理实现为新设计，须评审后方可冻结；未进行真实系统或数据库验收。
