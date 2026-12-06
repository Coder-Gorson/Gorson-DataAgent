---
title: Gorson-DataAgent 交易分类字典
type: classification-dictionary
topic: 企业智能流水分析与现金流尽调
status: 待评审
created: 2026-12-02
version: '1.0'
phase: '07'
tags: [DataAgent, 金融科技, 流水分析, 业务设计]
---

# Gorson-DataAgent 交易分类字典 V1.0

> 第07阶段业务设计，待评审。依据已认可的 PRD V1.0、第05阶段修复版功能清单（57 / 38 / 13，共108项）及第06阶段交互设计。本文定义本项目自主业务口径，不是竞品内部规则、会计准则或监管标准；不改变已约定的功能编号与版本范围。所有样本与阈值均为模拟或候选设计，正式启用需通过评审及基准测试。

## 1. 分类职责与五维模型

对应 F06、F07、F08、AC04/05/06/07。分类描述交易性质，不直接决定所有指标是否纳入。分类值及人工确认状态独立。资金方向由标准化确定，不允许 LLM 改写。为与第05阶段五类逻辑维度一致，对手类型与关系归入同一逻辑维度，但存储为两个独立字段。

| 维度 | 字段 | 基数 | 示例 |
|---|---|---|---|
| 1 方向 | direction | 1 | IN、OUT |
| 2 资金性质 | cashFlowType | 1 | OPERATING、INVESTING、FINANCING、INTERNAL_TRANSFER、OTHER、UNKNOWN |
| 3 交易用途 | purposeCode | 1 | SALES_RECEIPT、PURCHASE_PAYMENT 等 |
| 4 对手与关系 | counterpartyType / relationshipTags | 类型1、关系0..n | ENTERPRISE / CUSTOMER、RELATED_PARTY |
| 5 分析标签 | analysisTags | 0..n | REVERSAL、LARGE_AMOUNT、MANUAL_REVIEW |

## 2. 性质及用途字典

以下是本项目流水分析口径，不是会计现金流量表分类。默认候选含义明确；业务规则可根据证据选择分类，不得由关键词单独确认复杂交易。所有用途都需校验允许方向及资金性质。反向交易只有退款或冲正等明确证据时才适用。

| 性质编码 | 中文名 | 定义 |
|---|---|---|
| OPERATING | 经营 | 主营及其他已确认经营活动的资金往来 |
| INVESTING | 投资 | 已确认投资、理财、投资收益等 |
| FINANCING | 融资 | 借款、资本投入、债务偿还等 |
| INTERNAL_TRANSFER | 内部互转 | 已确认同一主体账户之间资金划转 |
| OTHER | 其他 | 已明确但不纳入上述类别的活动 |
| UNKNOWN | 未知 | 证据不足或规则冲突；不等同 OTHER |

| 用途编码 | 名称 | 性质 | 方向 | 识别及指标边界 |
|---|---|---|---|---|
| SALES_RECEIPT | 销售货款 | OPERATING | IN | 有业务证据的客户回款，不等同营业收入 |
| SERVICE_RECEIPT | 服务收入 | OPERATING | IN | 服务合同/回款证据 |
| PURCHASE_PAYMENT | 采购款 | OPERATING | OUT | 已识别供应商采购；M038分母 |
| SALARY_PAYMENT | 工资支出 | OPERATING | OUT | 企业代发、工资用途 |
| RENT_PAYMENT | 房租 | OPERATING | OUT | 已证实经营租赁；非融资租赁本金 |
| TAX_PAYMENT | 税费 | OPERATING | OUT | 实际经营相关税费 |
| UTILITY_PAYMENT | 水电等 | OPERATING | OUT | 经营性公用事业支出 |
| OPERATING_FEE | 经营费用 | OPERATING | OUT | 明确经营用途 |
| OPERATING_REFUND | 经营退款 | OPERATING | IN/OUT | 有原经营交易依据；反向现金流，不归为新销售或采购 |
| OPERATING_OTHER | 其他经营款 | OPERATING | IN/OUT | 必须有确定经营性质证据 |
| WEALTH_PURCHASE | 理财申购 | INVESTING | OUT | 非经营性投资流出 |
| WEALTH_REDEMPTION | 理财赎回 | INVESTING | IN | 不计经营性收入 |
| INVESTMENT_INCOME | 投资收益 | INVESTING | IN | 已确认投资收益 |
| INVESTMENT_PAYMENT | 投资支出 | INVESTING | OUT | 已确认投资活动 |
| INVESTMENT_OTHER | 其他投资款 | INVESTING | IN/OUT | 证据支持投资性质 |
| BANK_LOAN_DRAW | 银行借款 | FINANCING | IN | 已识别贷款发放 |
| SHAREHOLDER_LOAN | 股东借款流入 | FINANCING | IN | 股东身份与借款性质均有依据；不能只凭股东转账认定 |
| OTHER_LOAN_DRAW | 其他借款 | FINANCING | IN | 已确认非银行融资 |
| CAPITAL_INJECTION | 资本投入 | FINANCING | IN | 与借款区分，不纳入已识别债务 |
| LOAN_PRINCIPAL | 偿还本金 | FINANCING | OUT | 明确还本；M029 |
| LOAN_INTEREST | 偿付利息 | FINANCING | OUT | 明确债务利息；M029 |
| LOAN_REPAYMENT | 本息合并还款 | FINANCING | OUT | 未拆分本息时整笔计入M029一次 |
| FINANCE_LEASE_PAYMENT | 融资租赁偿还 | FINANCING | OUT | 明确债务性质的偿还款；M029 |
| SHAREHOLDER_LOAN_REPAY | 偿还股东借款 | FINANCING | OUT | 已确认借款偿还；M029 |
| FINANCING_OTHER | 其他融资款 | FINANCING | IN/OUT | 无法细分但融资性质明确；不默认视为偿还 |
| SELF_TRANSFER | 同主体账户互转 | INTERNAL_TRANSFER | IN/OUT | 账户归属及交易证据；合并剔除另需两端匹配 |
| GUARANTEE_DEPOSIT | 保证金往来 | OTHER | IN/OUT | 默认已明确的其他用途；明确经营/融资性质时按实际口径重分类 |
| BANK_FEE | 银行手续费 | OTHER | OUT | 未归属经营费用时使用；不视为债务还款 |
| DEPOSIT_INTEREST | 存款利息 | OTHER | IN | 不默认经营收入 |
| OTHER_CONFIRMED | 其他明确交易 | OTHER | IN/OUT | 已知非上述性质，保留说明 |
| UNKNOWN_PURPOSE | 未知用途 | UNKNOWN 或已确认性质 | IN/OUT | 性质可独立确认；不强制猜测用途 |

冲正标记 REVERSAL：有银行证据并可关联原交易，继承原资金性质；purpose 保持对应用途或经批准的反向用途，方向例外由明确冲正规则校验。M029 只统计真实已识别 OUT 偿还，若存在已确认还款冲正，须披露总偿还和冲正明细，不把退款 IN 当作额外还款。

## 3. 对手与分析标签

| 对手类型 | 含义 |
|---|---|
| ENTERPRISE | 企业或其他经营法人 |
| INDIVIDUAL | 自然人 |
| FINANCIAL_INSTITUTION | 银行、持牌融资机构等，有依据 |
| GOVERNMENT | 政府、税务等 |
| PAYMENT_INSTITUTION | 第三方支付机构；不自动视为实际最终交易对手 |
| UNKNOWN | 未确认 |

| 关系标签 | 定义与确认条件 |
|---|---|
| CUSTOMER | 客户关系有业务依据；不以任意流入推定 |
| SUPPLIER | 供应商关系有业务依据 |
| SHAREHOLDER | 已核实股东身份 |
| EMPLOYEE | 已核实员工身份 |
| RELATED_PARTY | 有依据确认的关联方；法律关系不由模型自行认定 |
| POTENTIAL_RELATED_PARTY | 待核实候选；不可自动用于已确认关联方指标 |
| SELF_ACCOUNT | 已核实同主体账户；互转剔除仍需匹配 |
| UNKNOWN | 无明确关系；与已确认关系互斥 |

| 分析标签 | 来源 |
|---|---|
| REVERSAL | 银行明确冲正证据；保留原始两笔 |
| LARGE_AMOUNT / FREQUENT_TRANSACTION / ROUND_AMOUNT | 规则命中，不是交易性质 |
| RAPID_TRANSFER / POSSIBLE_LOAN | 风险规则候选；须人工核实 |
| MANUAL_REVIEW | 缺失、冲突、低可靠性或 AI 结果需复核 |

## 4. 分类流程和优先级

| 顺序 | 处理方式 | 生效条件 |
|---|---|---|
| 1 | 本交易人工确认 | 未被新修订撤销，版本与证据有效；自动任务不得覆盖 |
| 2 | 明确确定性规则 | 启用版本，方向/性质/用途相容，证据满足；冲突进入复核 |
| 3 | 已确认历史案例 | 同机构授权范围、适用范围及字段匹配，不能直接套用相似但不同交易；RAG增强V0.3 |
| 4 | LLM 兜底 | V0.1：结构化候选，字段白名单、枚举及证据校验；默认人工确认后才用于已确认经营/融资分类 |
| 5 | UNKNOWN | 无证据、规则冲突、超时、非法返回或拒识；仍保留有效流水 |

历史案例仅作为候选依据，不覆盖明确规则。确定性规则同优先级冲突不得任意取首条。后续若考虑自动接受 AI 分类，须使用独立标注集校准并评审阈值、错误成本和拒识率；模型自报 confidence 不作真实概率。V0.1 先支持人工确认及单笔修订，V0.2批量及效果统计。

## 5. 规则、输出与审核契约

```json
{
  "transactionId": "TX-REV-001",
  "recordVersion": 1,
  "cashFlowType": "FINANCING",
  "purposeCode": "SHAREHOLDER_LOAN",
  "counterpartyType": "INDIVIDUAL",
  "relationshipTags": ["SHAREHOLDER"],
  "analysisTags": [],
  "classificationSource": "MANUAL",
  "reviewStatus": "CONFIRMED",
  "dictionaryVersion": "1.0",
  "ruleVersion": null,
  "evidenceRefs": ["E-001"],
  "reason": "模拟股东借款协议与入账记录核对一致"
}
```

来源枚举 MANUAL/RULE/HISTORICAL/AI/UNKNOWN；审核状态 PENDING/CONFIRMED/REJECTED。自动规则仅满足已审批的强证据条件可自动确认；AI候选单独展示，未确认的性质在正式指标中作为 UNKNOWN；被拒绝的结果不得计算。人工修改需旧版本、理由及证据；并发冲突重新加载。修订后生成新分类版本并触发数据草稿、指标及风险重算，不改历史报告。

## 6. 验收及评估

| 用例 | 预期 |
|---|---|
| 摘要“货款”且已知客户与合同吻合 | 经营/销售回款候选，按强证据规则确认 |
| 股东汇款但无借款协议或用途 | 关系可确认；性质待核实，不自动认定借款 |
| AI 输出不在字典的用途 | 拒绝输出，保留UNKNOWN及待复核 |
| 人工确认后重新跑规则 | 不覆盖人工确认结果 |
| 同一对手既客户又供应商 | 保留多关系，交易用途分别判断 |
| AI 调用超时 | 交易仍有效；分类UNKNOWN并记录错误 |
| 50万元货款改股东借款 | S2/A2 经营流入减50万、融资流入加50万；旧S1/A1不变 |

AC04：独立人工标注集，按六个资金性质类别计算 macro-F1；未决预测按 UNKNOWN 计，基准真实不确定也应明确标为 UNKNOWN；报告每类样本数、Precision/Recall/F1、拒识率与混淆矩阵。PRD 目标 macro-F1≥0.85，未完成评估前不得声称达标。另记录人工修订率和自动接受误差。

## 参考基线与变更约束

| 来源文件 | 用途 |
|---|---|
| `Gorson-DataAgent-PRD-V1.0.md` | 已认可的产品需求、AC01–AC12 |
| `Gorson-DataAgent-Functional-Specification-V1.0-fixed.md` | 第05阶段功能编号、版本分配、指标/规则候选范围 |
| `Gorson-DataAgent-Interaction-Design-V1.0.md` | 项目工作空间、数据快照、分析版本及复核交互 |
| `Gorson-DataAgent-Competitive-Research-V2.0.md` | 前期自主候选字典与业务参考 |

本阶段不修改这些源文档，不预设数据库表结构、具体 Java 类、DataAgent 扩展点或生产性能。口径变更须新版本、测试、审批及显式重算；历史快照和报告保持不变。
