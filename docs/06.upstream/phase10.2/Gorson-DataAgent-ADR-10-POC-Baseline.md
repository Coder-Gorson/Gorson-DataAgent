---
title: Gorson-DataAgent ADR-10 与 POC 固化决策
type: architecture-decision
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-08'
version: '1.0'
phase: '10.2'
tags:
- DataAgent
- 金融科技
- 架构设计
---

# Gorson-DataAgent ADR-10 与 POC 固化决策 V1.0

## 1. 决策

ADR-10：采用 Spring AI Alibaba DataAgent 深度二次开发，同进程扩展原 Graph/Planner/Executor/ReportGenerator，原 Nuxt 增加金融工作台，金融领域保留独立规则和数据真值。决策状态：GO（有条件），本轮设计修订稿待用户评审。ADR-09 自研 fin_* 无物理外键继续有效。

备选：完全自主研发需重复构建智能分析核心；独立服务集成增加权限、会话、数据版本和交互的跨进程协调。POC 已给出同进程复用证据，因此不采用上述方案作为首选。若未来无法满足安全、升级或生产约束，须新 ADR 评审，而非自动切换。

## 2. 固化对象

| 对象 | 当前值 | 状态 |
|---|---|---|
| 官方 SHA | `27e7baa85db868a7364a977031f8f705d5988f1c` | 用户/验收报告确认 |
| POC分支 | `poc/financial-node-integration` | 用户报告 HEAD 仍为官方SHA，尚未提交 |
| 最终补丁 | `evidence/S5/patches/s5-full.patch` | ZIP 内32文件，17新增15修改，331441 bytes |
| SHA256 | `ae7968233f551b4b3a8f8705a9b2ba226befa1600fa75185471228a3042bf1ea` | 本轮独立校验 |
| 自动化构建 | 1814/0/0/0 | S5原日志已核对 |
| 运行证据 | 六指标、单指标场景、混合计划、原UI、人工单轮恢复 | 已交付，限制见证据账本 |
| 生产就绪 | 否 | 仍需正式安全、规模、版本、许可证及部署验收 |

本阶段只生成设计资产；未访问本地Git、未提交、未推送、未取消本地Codex任务。请以附带本地固化任务完成代码快照，并检查之前报告提及的续跑任务是否仍active。不能把官方SHA误称为含32个变更的提交。

## 3. 基线证据账本

| POC编号 | 结论 | 证据与边界 |
|---|---|---|
| 01 | PASS | S2原版编译启动；S5最终verify日志 |
| 02 | PASS（S2） | S2原收支SQL与445事件；S5同题日志未随包提供 |
| 03 | PASS | S5真实plan JSON，存在模型非确定性失败/重试 |
| 04/05 | PASS | S4拓扑、S5真实金融及混合执行；节点/边数据交付报告 |
| 06/07 | PASS | S5六指标resultset，BigDecimal，step_N及回归；固定5行样本 |
| 08 | PASS（限定） | 原报告主链、确定性指标表；自由文案不等于全量事实验证 |
| 09 | PASS（自动化） | frontend-e2e/attempt2-final.png；Nuxt dev/headless Edge，不是人工/生产UI验收 |
| 10 | PARTIAL（证据完整性） | 1814全量测试通过、报告称普通SQL通过；s5-reg-sql.log缺失，S5 SQL-only另有可解释错误，未见原题同结果原始日志 |
| 11 | PASS | case3真实SQL→金融→Report，交易数5及六指标 |
| 12 | PARTIAL | 单轮审批恢复、重启、变异重算；多轮/多实例/真实取消未充分验证 |

S5报告总体给出01–10 PASS；本轮沿用上次评审对10证据完整性的保守评级，不否定已验证的技术可行性。不再扩大POC；缺失证据并入正式回归。S5 summary、decision-report、regression、known-issues、环境、真实plan/resultset/report及最终verify日志均在交付ZIP。未独立重跑本地构建或应用补丁。

## 4. 技术欠债与退出门禁

| ID | 问题 | 优先级 | 责任阶段 | 可执行退出条件 |
|---|---|---|---|---|
| TD-001 | 多租户/项目/原端点授权 | P0 | 15/16 | 跨机构、项目、A、会话、thread、SSE、历史及撤权负例全部拒绝 |
| TD-002 | D/S/A及R/C固定版本 | P0 | 12/13 | AC07旧A保留、迟到提交、同S新规则、旧报告与换版测试通过 |
| TD-003 | 报告事实约束 | P0 | 14 | 结构化引用，错误归属/金额/百分比/方向/比较期/证据均拒绝；未验证解释不作事实 |
| TD-004 | 大规模流水取数 | P0 | 13/16 | DB侧过滤/限制/聚合或分页；10万笔、10并发目标实测，不全表载入 |
| TD-005 | SQL授权数据面 | P0（V0.2开放前） | 15/16 | 独立投影、最小账号、AST与资源门禁；越权/跨库/撤权负例 |
| TD-006 | 分布式任务与恢复 | P0（多实例前） | 13/14/16 | 租约/fencing/epoch、重启、歧义、旧worker、并发及取消；未验前单实例 |
| TD-007 | Feasibility非确定性 | P1 | 14 | 30问评估含失败轮与拒识，明确重试/快速路径 |
| TD-008 | Schema向量持久化 | P1 | 11/14 | 重启重建或持久化、授权过滤、版本一致；验证客户端兼容 |
| TD-009 | 多轮人工审核与上下文 | P1 | 14 | 多轮暂停、批准/拒绝、旧epoch、换A不串上下文 |
| TD-010 | Agent耗时和Token | P1 | 14/16 | 单指标与综合分析分别记录P95、Token、失败及重试；S5单次约95s非SLA |
| TD-011 | 长静默/取消/前端体验 | P1 | 15/16 | 心跳、可取消、断流重连、终态准确，自动化+人工验收 |
| TD-012 | 上游已知缺陷与同题回归 | P1 | 13/16 | SQL原题与Python、人工超限、fallback、Prompt示例回归，保存完整原始日志 |
| TD-013 | 前端生产构建/部署 | P1 | 11/16 | frozen lockfile、正式构建、生产代理/SSE/TLS/权限验证 |
| TD-014 | 测试进程资源释放 | P2 | 13/16 | 排查Surefire退出告警、无泄漏、测试可稳定退出 |
| TD-015 | 许可证/依赖/凭证保护 | P0 | 11/16 | 完整LICENSE/NOTICE、依赖许可证与漏洞清单；凭证不入Git、原聊天加密及保留策略验证 |
| TD-016 | 上游表与跨库引用核对 | P0 | 11/13 | 固定schema/ID/级联/消息时机确认；候选DDL空库验证与对账，不修改上游物理FK |

P0按功能启用前关闭；不是所有V0.2/V0.3欠债都阻塞V0.1研发。禁止以技术路线GO宣称金融生产上线合格。

## 5. 版本与文件替代关系

| 原交付 | 本次替代 | 说明 |
|---|---|---|
| HLD V1.1 | System-Architecture V2.0 | 原Graph扩展替代独立金融Graph与预设六Maven模块 |
| Domain-Model V1.0 | Domain-Model V2.0 | C/消息绑定与原历史分工 |
| Database-Design V1.1 | Database-Design V2.0 | 51候选表，4调整、47保留，138本地逻辑引用，无FK |
| Version-Task V1.0 | Version-Task V2.0 | task/thread、feedback epoch、恢复门禁 |
| Data-Flow V1.0 | Data-Flow V2.0 | 上游交互与业务事实所有权 |
| 上游源码/集成 V1.0 | Upstream-Integration-Baseline V2.0 | S3–S5证据与复用边界 |
| Phase10.1 POC | 归档不改写 | 保留原过程、失败、日志、补丁 |

PRD/108项功能（57/38/13）/六份业务规范不变。POC M028仅技术验证，不提前V0.2正式交付。第06交互原型保留业务设计，实际页面复用详设在后续阶段。
