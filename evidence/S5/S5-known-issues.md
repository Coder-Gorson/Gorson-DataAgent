---
title: S5 已知问题与限制
stage: S5
status: completed
date: 2026-12-07
baseline: 27e7baa85db868a7364a977031f8f705d5988f1c
experiment_workspace: D:/workspace/self_study/Gorson-DataAgent-poc
parent: 06.upstream/poc 第10阶段
---

# S5 已知问题与限制

## 1. 环境与基础设施限制

| 编号 | 问题 | 影响 | 处置 |
| --- | --- | --- | --- |
| ENV-01 | Schema 向量库为内存版（SimpleVectorStore），后端重启后不持久化：启动日志 `No locally serialized vector database file was found.` | 新启动的后端若无 schema 初始化，`SchemaRecallNode` 召回 0 表，流程 `SchemaRecallNode → END`，前端表现为只有节点进度、无计划无报告 | 每次后端重启后调用 `POST /api/agent/5/datasources/init` 重建向量（S5 执行记录：22:05:29 初始化成功，tables=1） |
| ENV-02 | 真实模型 Feasibility 判定不稳定：同一 query 偶发判为闲聊直接 END（S4 交接时已记录，S5 复现一次） | 单次请求可能无计划；非确定性 | 重试并在证据中记录 R1/R2；用例判定以重试成功轮为准，失败轮保留日志 |
| ENV-03 | SSE 长思考阶段（QueryEnhance LLM 调用）最长约 40s，期间前端无 stop-btn、无增量事件 | 自动化过早判定“无流”而中断观察 | 浏览器脚本已改为 success-detected 早停 + 40 次静默轮询（>90s）才判失败 |
| ENV-04 | WSL 终端 `screen size is bogus` 告警 | 无功能影响 | 忽略 |
| ENV-05 | 本地 POC 临时账号 `s5_dataagent_app`（mgmt 库）为本次 S5 验证创建 | 仅限本机，非交付代码 | 已记录在环境章节；不写入任何仓库文件/凭据 |

## 2. 上游缺陷（沿用 S4 结论，未修复）

| 编号 | 缺陷 | 本轮是否阻断 | 说明 |
| --- | --- | --- | --- |
| UP-01 | 人工审核超限 END 不匹配 | 否 | 与金融路径无关 |
| UP-02 | Python fallback 未显式复位 | 否 | 本轮未使用 Python |
| UP-03 | 原 SQL 输出混入 Prompt 示例 | 否 | 原 SQL 回归用例 7 正常 |
| UP-04 | `PromptConstantTest` 模板变量清单需随 planner 模板扩展同步 | 否 | S4 已同步，S4.9 回归通过 |

## 3. 金融路径限制（设计内，非缺陷）

1. 每个金融计划仅允许 1 个金融计算节点（S3 约束），不支持多金融段。
2. 金融计划不允许混入 Python 节点。
3. 金融能力默认关闭，必须通过环境变量显式启用；服务端配置为唯一授权来源，LLM/客户端/Checkpoint 中的授权声明一律不信任。
4. 数据变化后仅支持“终止当前分析并要求重新发起”，不做正式快照/自动回滚。
5. Checkpoint 仅为技术恢复机制，不等同正式金融审计记录。
6. 金融报告采用局部缓冲渲染，首字延迟高于普通报告（接受）。

## 4. 浏览器端到端（用例 8）限制

1. 使用 Edge headless CDP 自动化（非真实用户交互），截图与 SSE 事件可从 Network 域捕获，但不等同 S6 人工验收。
2. 前端为 Nuxt dev 模式（3000），未做生产构建验收。
3. 如遇模型非确定性失败，重试后以成功轮为准并在 test-results 记录失败轮。
