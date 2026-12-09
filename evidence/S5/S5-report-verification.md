---
title: S5 报告金额可靠性验证
stage: S5
date: 2026-12-07
evidence_dir: evidence/S5/real-model-plans, evidence/S5/checkpoint-verification
author: S5 execution agent
---

# S5 报告金额可靠性验证

目标：证明金融报告中的每个金额都可追溯到已校验指标结果，而不是依靠正则扫描自由文本“宣称”确定性。

## 1. 复用的原 ReportGenerator 路径

- 主调用链、模型调用机制、结果聚合与 SSE 事件类型未改造：`ReportGeneratorNode` 在金融模式下先缓冲模型草稿，经 `FinancialResultAdapter.renderValidatedReport` 严格校验，再由 Java 追加以已校验指标结果渲染的确定性表格。
- 普通 Agent 报告继续走原流式路径（S5 用例 7 回归验证）。

## 2. 校验规则（实现级）

| 规则 | 行为 |
| --- | --- |
| 金额引用协议 | 模型正文只允许通过 `{{metric:Mxxx}}` 引用金额/指标；Java 替换为已校验金额 |
| 占位符语法/归属 | 未知指标、非法语法、占位符附近出现其他指标标签 → 失败 |
| 未绑定金额 | 凡未绑定占位符的阿拉伯金额、千分位金额、中文金额、万元/亿元/百分比/年份 → 失败 |
| 指标归属 | 指标显示名与金额必须同属一个占位符窗口，防止“M011 引用 M028 金额” |
| 必要指标 | 运营现金流三件套（M011/M012/M013）同时要求；单指标/双指标请求按请求集合校验 |
| 矛盾表述 | “净现金流为负”与实际正值等矛盾文本 → 失败 |
| 产出确定性表格 | Java 渲染指标编码、名称、金额（十进制字符串，无 double 转换）、币种、期间、口径、fixture、证据交易编号 |

未通过校验的草稿不会进入最终报告、不会持久化、不会以成功事件输出。

## 3. 真实模型证据

| 用例 | 报告 | 确定性表格 |
| --- | --- | --- |
| 1 六指标 | `real-model-plans/case1-six-metrics-report.txt` | 六行指标 + 证据 T001–T005 |
| 2 单指标 M013 | `real-model-plans/case2-single-metric-report.txt` | M011/M012/M013 三行 |
| 3 SQL→金融→Report | `real-model-plans/case3-mixed-plan-report.txt` | 六行指标 + 证据 |
| 4 人工审核恢复 | `checkpoint-verification/case4-human-review-resume-report.txt` | 六行指标 |
| 5 变异数据恢复 | `checkpoint-verification/case5-mutation-resume-report.txt` | 新值 1550000.00 / 1050000.00 / 650000.00 |

- 所有报告 `finalReportHasPlaceholder=false`（无 `{{metric:` 残留）。
- 失败路径：用例 2 首轮在真实模型报告上触发指标归属校验拒绝（证据编号 T002 误判），后端返回明确错误、未输出半成品报告、未写入成功事件；修复误报逻辑后重跑通过（失败原始证据保留 `case2-single-metric-failed-*`）。
- 证据交易编号与输入一致：M001 证据 T001/T002/T003、M002 证据 T004/T005、M011 T001/T002、M012 T004/T005、M013 四笔经营流水、M028 T003，与 fixture 实际计算输入一致。

## 4. 前端渲染（用例 8）

见 `S5-test-results.md` 用例 8 与 `evidence/S5/frontend-e2e/`：浏览器中真实渲染的报告正文与 Java 确定性表格一致，截图与页面文本已存档。
