---
title: Gorson-DataAgent 数据流与证据架构设计
type: data-flow
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-08'
version: '2.0'
phase: '10.2'
tags:
- DataAgent
- 金融科技
- 架构设计
---

# Gorson-DataAgent 数据流与证据架构设计 V2.0

> 第09阶段 V2.0；保留金融数据流和证据链，增加上游交互/Checkpoint与金融业务数据分工。

## 1. 系统数据流图

![DFD-00 流水数据流与存储边界](diagrams/DFD-00.svg)

[绘图源文件](diagrams/DFD-00.dot) · [SVG](diagrams/DFD-00.svg)

DFD描述数据产生、转换与存储，不表达程序调用顺序。节点D1–D5为逻辑存储域，MySQL业务真值与私有对象存储分离；Redis、索引和查询投影均为可重建派生数据。

| 过程 | 输入 | 输出与存储 | 安全/失败策略 |
|---|---|---|---|
| P1 上传 | 授权项目、文件 | 对象原件、SHA256、文件元数据 | 检查真实类型、大小、展开限额；对象与DB对账 |
| P2 解析 | 文件流、模板版本 | 原始行、位置、标准记录候选 | 原字段保留；无法解析记录留异常 |
| P3 核验分类 | 记录、规则及人工意见 | D成员、DQ执行、分类/关系版本、S | 错误与阻断拒绝发布；AI只候选 |
| P4 分析 | 固定S、规则、范围 | A、指标、风险、证据 | 计算确定性、旧A继续服务 |
| P5 智能报告 | A、授权工具及模板 | 会话、报告、审计 | 真实流水默认禁止外发；模型不写业务库 |

## 2. 证据数据流

![DFD-01 指标与原件证据链](diagrams/DFD-01.svg)

[绘图源文件](diagrams/DFD-01.dot) · [SVG](diagrams/DFD-01.svg)

证据成员必须属于指定A的S清单，记录版本一致，排除证据也须可定位。简单聚合保存固定查询规范及计算器版本；复杂匹配与人工排除物化成员。分页重放基于固定S和scope，不查询最新分类。证据中引用的raw/batch/file须核验所属机构和项目；下载原件需要单独授权。

## 3. 动态查询与模型数据边界

V0.2只读投影：从完整A对应S选择授权字段及范围，生成隔离数据集；投影元数据记录policy hash、授权版本、生命周期、凭证引用，不存秘密凭证。Schema RAG只索引授权投影的结构；查询经AST白名单、独立只读凭证、资源限制和脱敏。不能依赖模型WHERE或主库SELECT账号做隔离。撤权时禁止新查询并丢弃在途输出，回收投影；不能证明隔离则关闭动态SQL，仅保留预定义工具。

模型网关默认禁止真实流水外发；允许的模拟数据和经批准数据须最小化，敏感账号、原始文件、密钥不进入默认日志或模型上下文。模型响应只作为候选/文字解读，核心金额由工具结果引用。

## 4. 原 DataAgent 与金融数据流分工

![DFD-02 会话与恢复所有权](diagrams/DFD-02.svg)

[绘图源](diagrams/DFD-02.dot) · [SVG](diagrams/DFD-02.svg)

原会话正文归上游，金融绑定固定A与授权范围；模型仅收到允许的结构化结果与证据引用，不能访问业务库。金融指标服务读取固定A；临时按需结果以独立引用持久化，不能改写A。技术Checkpoint仅用于Graph恢复。正式报告内容和审批是金融业务资产，原Chat输出不是正式报告发布。权限撤销、会话删除、缓存清除、原始数据合法删除必须联动对账，禁止凭上游会话ID直接访问。

## 5. 追踪矩阵

| 验收 | 主要数据表/图 |
|---|---|
| AC01/02 | ER-02，file/raw/transaction版本与行数对账 |
| AC03/04 | ER-03，DQ run/result/review及分类版本 |
| AC05/06 | ER-04/05，快照成员、配对、scope与指标 |
| AC07 | DM-02、ST-01，head、S/A、报告/会话固定版本 |
| AC08 | ER-06，conversation/message/task/tool |
| AC09 | ER-01、DFD-00，授权、脱敏、隔离数据面 |
| AC10 | DFD-01、ER-07，报告引用与证据 |
| AC11 | ST-02，lease、token、幂等、事件恢复 |
| AC12 | 10万笔、10并发、P95≤2秒、标准1万笔解析≤60秒（不含AI）；待压测 |

## 参考基线

- PRD V1.0：F01–F12、AC01–AC12。
- Functional-Specification-V1.0-fixed：108项功能与版本交付边界。
- Interaction-Design-V1.0：工作区、版本联动与审批。
- Phase07：Transaction-Standard、Transaction-Classification、Data-Quality-Rules、Financial-Metrics、Risk-Rules、Due-Diligence-Report V1.0。
- System-Architecture-V2.0：ADR-01–08，第6、7、10、11、12节及 A01–A03 待决策项。

本文的类名、表名、索引、状态映射及物理实现为新设计，须评审后方可冻结；未进行真实系统或数据库验收。
