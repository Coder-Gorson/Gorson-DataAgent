---
title: 第11阶段技术选型输入 V2.1
type: phase-handoff
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-09'
version: '2.1'
phase: 10.2.1
tags:
- DataAgent
- 金融科技
- 架构设计
---

# 第11阶段技术选型输入 V2.1

## 1. 版本与依赖基线

| 组件 | 版本/坐标 | 证据位置 | 备注 |
|---|---|---|---|
| JDK | 17（`maven.compiler.source/target`） | `pom.xml:31-35` | 本机运行 JDK 21（S5 环境），编译目标仍为 17 |
| Spring Boot | 3.4.8 | `pom.xml:39` | BOM 导入 |
| Spring AI | 1.1.2 | `pom.xml:38`、`spring-ai-bom` | |
| Spring AI Alibaba | 1.1.2.2 | `pom.xml:24` | 项目版本属性 |
| graph-core | 1.1.2.2 | `data-agent-management/pom.xml:273-274` | T04未取得JAR原文；仓库来源/校验和待核（NOT_VERIFIED） |
| DashScope SDK | 2.15.1 | `pom.xml:28` | |
| MyBatis | 由 `mybatis.version` 属性管理 | `pom.xml:109-115` | Mapper注解及实际依赖、实现方式待effective-POM核对 |
| Maven Wrapper | 3.9.12 | `.mvn/wrapper/maven-wrapper.properties` | 源码wrapper声明；S5实际使用Maven3.9.15，最终入口待选型 |
| 前端 | Nuxt `^4.3.0`、Vue 3.5.x、pinia 3.0.4、echarts 6、pnpm 11.9.0 | `data-agent-frontend-nuxt/package.json`、`pnpm-lock.yaml` | 锁文件 360,268 B；S5 观测 Node v24.15.0 |
| 数据库 | MySQL 8.0（docker `mysql8`） | S5 环境记录 | 候选包按 MySQL 8 方言 |
| 许可证 | Apache License 2.0 | `LICENSE` | 依赖许可证清单未审计（TD-015） |

**第 11 阶段注意**：`graph-core` 需在构建环境可达的仓库中固定版本并锁定校验和；前端需锁定 lockfile；`revision` 属性控制后端版本。

## 2. 模块与目录输入

- 现状：单后端模块 `data-agent-management`（Spring Boot）+ `data-agent-frontend-nuxt`（Nuxt 4）+ `docker-file`；无金融独立模块、无新增 Maven 依赖、无新增数据库迁移目录。
- POC 采用包内扩展：`service/financial`、`workflow/node/FinancialMetricNode`、`dto/financial`、`util/FinancialResultAdapter`、`properties/FinancialPocProperties`。
- 既有架构选择（仅必要时通过ADR复议）：
  - A. 维持单模块 + `financial` 子包（改动最小，与 POC 一致）；
  - B. 拆分 `data-agent-financial` 模块（边界清晰，但需处理 Graph 节点注册与自动配置）；
  - C. 独立服务（不建议：与 Graph 状态机、SSE、权限耦合深）。
- V2.1架构默认 A，不重新选 Agent 框架；任何模块拆分须独立 ADR 评审。

## 3. 数据库与迁移输入

| 项 | 数量/内容 | 证据 |
|---|---|---|
| 上游既有表 | 13 张（`schema.sql`，145 列，10 个物理 FK） | `data-agent-management/src/main/resources/sql/schema.sql` |
| 依赖运行表候选（NOT_VERIFIED） | 3 张：`GRAPH_THREAD`、`GRAPH_CHECKPOINT`（graph-core 初始化）、`SPRING_AI_CHAT_MEMORY`（Spring AI JDBC 仓储；DDL未核） | `S3/mysql-saver-bytecode.txt:830-838`、`application.yml:28-33` |
| 金融候选表 | 51 张（521 列、138 条逻辑引用、0 物理外键） | `sql/01-schema-candidate.sql`、`schema-model.json` |
| V0.1 设计范围 | 45 张（6 张 V0.2 表不开放） | `Database-Design-V2.1.md §3` |
| 需调整的既有表 | 4 张（相对V1.1，V2.1保留V2.0结构）：`fin_conversation`、`fin_message`、`fin_task`、`fin_query_projection` | `01:680-806`、DB 文档 §4 对应表 |
| 迁移工具 | 无（当前 `spring.sql.init.mode=never`，`data.sql` 仅 4 表种子） | `application.yml:20-27` |

**第 11 阶段必须决策**：评估 Flyway/Liquibase 等迁移工具及版本；45/51 表部署二选一，优先评估45表；明确 `GRAPH_*` 与 `SPRING_AI_CHAT_MEMORY` 的建表归属（优先独立迁移账号/DBA脚本，确认自动初始化关闭或可控，运行账号最小权限）；`02-dictionary-catalog-demo.sql` 仅作样例，不能直接作为生产种子。

## 4. 测试与验收输入

- 自动化：1814 项测试（0 失败/0 错误/0 跳过），证据 `evidence/S5/S5-test-results.md`；POC 新增测试资产覆盖指标计算、Graph 集成、检查点恢复、混合计划、报告复核。
- 回归场景：V01–V13（13 个），见 `Gorson-DataAgent-Version-Task-Design-V2.1.md §4`；各场景对应的版本门禁（P0 / P1 / P2）以该文档与功能规格的版本列为准，需在第 11 阶段映射为验收用例。
- 金额验收：AC07（`Version-Task-Design-V2.1 §4`）——M001 12,860,000；M002 8,350,000；M003 4,510,000；M011 9,860,000→9,360,000；M013 2,560,000→2,060,000；M028 1,800,000→2,300,000（V0.2）。
- 非功能：10 万行数据量、10 并发（HLD与Data-Flow V2.1验收目标）；当前 POC 仅验证小样本（5 条 fixture）。
- 安全验收：需覆盖入口鉴权（TD-017）、凭证加密与回显（TD-018）、SSRF/提示词注入、越权与租户隔离（TD-001）。
- 人工回归：建议保留 `poc-v1.0` 作为对照基线，测试资源 `test/resources/financial/`（expected.json、transactions.csv）作为固定只读测试参考，正式开发时经评审选择性迁移。

## 5. 环境与部署输入

- 本地/演示：MySQL 8、Redis、Elasticsearch 7.17（S5 环境为 docker）；后端 8065、前端 3000。
- 模型：DeepSeek-V3.2（chat）、bge-m3（embedding）；POC 仅启用 1 个 embedding 与 1 个 chat 配置。
- 已知环境缺陷：SimpleVectorStore 内存态，重启丢向量，需重新执行上游数据源初始化（TD-008）；Feasibility 输出非确定（ENV-02）；SSE 40s 静默无取消（TD-011）。
- 生产化缺口：前端仅 dev 模式验证（TD-013）；无容器化金融配置；POC 测试账号需替换（ENV-05）。

## 6. 开放决策清单（交由第 11 阶段评审）

| 编号 | 决策 | 选项 | 建议 | 关联 |
|---|---|---|---|---|
| D1 | 金融代码组织 | 单模块子包 / 独立模块 / 独立服务 | 单模块子包 | TD-006 |
| D2 | 数据库迁移工具 | Flyway / Liquibase / 手工脚本 | Flyway（MySQL 8 成熟） | TD-016 |
| D3 | 入口鉴权模型 | 全部 API Key / 会话+API Key 混合 / OAuth2 | 混合（TD-017） | TD-017 |
| D4 | 凭证加密 | AES-GCM / KMS / 外部密钥库 | 系统Key单向验证；第三方秘密KMS/外部引用或认证加密，密钥独立管理 | TD-018 |
| D5 | Graph 表租户列 | 增加 tenant/project 列 / 应用层隔离 | 先核验原依赖映射，优先应用层隔离及独立绑定；无兼容实证不改依赖表 | TD-001 |
| D6 | `SPRING_AI_CHAT_MEMORY` 归属 | 应用初始化 / DBA 脚本 / 第三方 | DBA 脚本 + 启动校验 | TD-016 |
| D7 | V0.1 表范围 | 45 张 / 51 张 | 45 张（优先评估；两个实体引用必须为空、对账裁剪） | TD-019 |
| D8 | 运行账号权限 | 全 DDL / 最小权限 + 迁移账号 | 最小权限 + 迁移账号 | TD-016 |
| D9 | 编译/运行 JDK | 17 / 21 | 验证17编译目标/JDK21运行或统一21，选型后冻结 | — |
| D10 | 证据缺口闭合 | 补普通 SQL 同题日志、人工多轮 | 第11确定回归策略，13–16阶段执行对应验收 | TD-012 |


## 7. 第11阶段启动与退出门禁（修订）

启动条件：用户批准V2.1设计基线、固定源码与POC标签可只读访问、T01–T08报告与P01–P19裁决可追溯、19项技术债登记。**不要求在启动前关闭需要未来设计或编码的P0。**

| 退出交付 | 通过标准 |
|---|---|
| 技术栈及版本锁定 | 编译/运行JDK、Maven、BOM、graph、前端lockfile、MySQL、对象存储/解析/SQL parser等；声明与实际解析版本区分 |
| 兼容性和依赖 | 实际effective-POM/依赖树、JAR校验和、graph-core/ChatMemory DDL、前端生产构建方案；未验证项不得伪称PASS |
| 迁移技术 | 13上游表与51金融候选、45/51部署选择、迁移/运行账号分离、种子发布与回滚、空库实测计划；不得直接操作生产库 |
| 安全选型 | 入口认证、API Key单向验证、第三方凭证受管加密/外部秘密、授权边界；形成第15/16详细设计输入 |
| 许可证/SBOM | 上游Apache-2.0、直接/传递依赖许可与漏洞清单，生成SBOM或明确阻断/经授权的例外 |
| 测试/验收矩阵 | 保持108项57/38/13；V01–V19、AC01–AC12分阶段；S5五行POC与正式AC07独立 |

本文件为第11阶段输入，不是第11阶段已完成的选型。所有选择在相应阶段评审，不自动升级依赖、拆分服务或改上游运行表。Graph/ChatMemory原始DDL、依赖许可证、历史定时任务状态仍待核。

## 8. 证据定位

原 `phase11-inputs.md`、`upstream-schema-inventory.md` 和 T01–T08交付报告仅本地只读保留。本修订版纠正145列及阶段门禁；AC07不与S5混用。`poc-v1.0` 固定标签可作为回归参考，不能作为正式产品验收。
