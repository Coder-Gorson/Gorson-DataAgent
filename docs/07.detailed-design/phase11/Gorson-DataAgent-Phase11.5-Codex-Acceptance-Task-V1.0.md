---
title: 第11.5阶段研发技术基线验收任务书
type: codex-task
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-13'
version: '1.0'
phase: '11.5'
tags:
- DataAgent
- SpringAI
- 技术选型
---

# 第11.5阶段研发技术基线验收任务书 V1.0

## 1. 目标与限制

仅静态验收第11.4研发设计文档，不复跑11.3实验，不修源码、不升级依赖、不安装工具、不调用模型、不执行DDL、不启动/停止容器、不执行Git写操作（包括git write-tree）。不试图使G2–G5全部变为PASS，不进行生产锁定。正式参考HEAD `e7ffa0ab2851cfa273dca4e65de5769f2cc066af`；POC tag `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`。如HEAD只因用户文档提交前进，报告实际SHA、父子关系及完整差异；业务代码偏离须停止并报告。暂存/未跟踪文档可存在，保护其原状态，不擅自清理。

输入为本目录全部11.4交付物、11.3最终收尾裁决、原V2.1架构/数据库/TD登记册、11.1与11.3系列本地历史证据。按照README及`validation.json`核对原始交付包。历史证据未取得保持NOT_VERIFIED，不补造。用户负责最终确认。

## 2. 验收任务 Q01–Q08

| ID | 检查 | 通过标准 | 不通过处理 |
|---|---|---|---|
| Q01 | 固定基线及保护 | HEAD/Tag、索引文件SHA、status、正式/POC/设计/历史evidence/参考资料前后清单；统一执行器及换行口径，排除仅本轮输出 | 非预期变更立即停止，列差异 |
| Q02 | 版本与证据 | 42条矩阵逐项对照S03/S05/S06/S07；区分声明、观察及研发方向；所有production_version=null；补丁SHA与实验记录对照 | 版本不明或JAR未提供标NOT_VERIFIED，不冒称复现 |
| Q03 | ADR与架构 | D1–D10各有唯一决策，ADR集合15条；无重复旧编号或覆盖；V2.1/108项/Graph边界不变 | 冲突记录，不自行改文档 |
| Q04 | 数据库及持久化 | 45→51、61/67、62/68、118+2与138区分；第三方DDL归属、账号、thread映射、并发门禁一致；原schema与SQL未改 | 报告证据不足，不执行SQL |
| Q05 | 供应链与质量 | G2 PARTIAL、G5 FAIL；1713/1693/11/9；71条ID及10/32/28/1；146 classifier、463 bom-ref、241/226许可；风险ID未裁定 | 不重扫、不关闭真实风险、不伪造扫描覆盖 |
| Q06 | 责任移交及发布控制 | TR01–08、TD01–19保留；12–16设计、17基础工程先治理、18发布；生产/真实数据/启用阻断明确 | 缺少责任/验收条件则提出勘误 |
| Q07 | 交付一致性 | MD/HTML标题、版本及导航、JSON解析、YAML严格解析、文件哈希、内部链接；不新增一级目录 | 无法解析标NOT_VERIFIED；不覆盖原件 |
| Q08 | 总结及保护 | 保护前后逐字节一致或有明确用户操作披露；总结独立的研发验收结论与原实验风险 | 禁止自动进入12或commit/push |

## 3. 交付及退出判定

输出仅限 `evidence/Phase11/11.5/`（已由/evidence/忽略）；生成 `development-baseline-acceptance.md`、`verification-result.json`、`protected-workspace-check.md`，另附前后清单及 `manifest.sha256`（不包含自身）。每项状态为PASS/PARTIAL/FAIL/NOT_VERIFIED，附原始定位与限制。设计验收通过可以记 `PASS_WITH_RECORDED_RISKS`，但G2/G3/G4 PARTIAL、G5 FAIL原样保留；如有阻断性文档不一致，结论PARTIAL/FAIL，待人工裁决。验收完成停止；用户确认后再进入第12阶段。不得擅自提交Git。

## 4. 保护及安全

读取含临时凭证的历史日志时，不将值复制进交付报告或公开文档。实际运行JAR如只存在报告SHA，不得伪造二进制复算；读取不到保留限制。任务书不要求执行新的实验或联网扫描。
