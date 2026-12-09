# 第 11 阶段输入清单（T07）

本文件把第 10.2 阶段核验得到的版本、模块、数据、测试与决策输入整理为第 11 阶段可直接消费的清单。所有版本号均取自固定基线源码（HEAD `68494f1` / `poc-v1.0`），未做升级。

## 1. 版本与依赖基线

| 组件 | 版本/坐标 | 证据位置 | 备注 |
|---|---|---|---|
| JDK | 17（`maven.compiler.source/target`） | `pom.xml:31-35` | 本机运行 JDK 21（S5 环境），编译目标仍为 17 |
| Spring Boot | 3.4.8 | `pom.xml:39` | BOM 导入 |
| Spring AI | 1.1.2 | `pom.xml:38`、`spring-ai-bom` | |
| Spring AI Alibaba | 1.1.2.2 | `pom.xml:24` | 项目版本属性 |
| graph-core | 1.1.2.2 | `data-agent-management/pom.xml:273-274` | 本机 `~/.m2` 无该 JAR，属外部/私服依赖（NOT_VERIFIED） |
| DashScope SDK | 2.15.1 | `pom.xml:28` | |
| MyBatis | 由 `mybatis.version` 属性管理 | `pom.xml:109-115` | MyBatis-Plus 风格 Mapper，无 XML |
| Maven Wrapper | 3.9.12 | `.mvn/wrapper/maven-wrapper.properties` | 以 `./mvnw` 构建 |
| 前端 | Nuxt `^4.3.0`、Vue 3.5.x、pinia 3.0.4、echarts 6、pnpm 11.9.0 | `data-agent-frontend-nuxt/package.json`、`pnpm-lock.yaml` | 锁文件 360,268 B；S5 观测 Node v24.15.0 |
| 数据库 | MySQL 8.0（docker `mysql8`） | S5 环境记录 | 候选包按 MySQL 8 方言 |
| 许可证 | Apache License 2.0 | `LICENSE` | 依赖许可证清单未审计（TD-015） |

**第 11 阶段注意**：`graph-core` 需在构建环境可达的仓库中固定版本并锁定校验和；前端需锁定 lockfile；`revision` 属性控制后端版本。

## 2. 模块与目录输入

- 现状：单后端模块 `data-agent-management`（Spring Boot）+ `data-agent-frontend-nuxt`（Nuxt 4）+ `docker-file`；无金融独立模块、无新增 Maven 依赖、无新增数据库迁移目录。
- POC 采用包内扩展：`service/financial`、`workflow/node/FinancialMetricNode`、`dto/financial`、`util/FinancialResultAdapter`、`properties/FinancialPocProperties`。
- 可选方案（需第 11 阶段决策）：
  - A. 维持单模块 + `financial` 子包（改动最小，与 POC 一致）；
  - B. 拆分 `data-agent-financial` 模块（边界清晰，但需处理 Graph 节点注册与自动配置）；
  - C. 独立服务（不建议：与 Graph 状态机、SSE、权限耦合深）。
- 建议默认 A，待 TD-006（分布式任务）与 TD-003（报告事实源）方案明确后再评估拆分。

## 3. 数据库与迁移输入

| 项 | 数量/内容 | 证据 |
|---|---|---|
| 上游既有表 | 13 张（`schema.sql`，144 列，10 个物理 FK） | `data-agent-management/src/main/resources/sql/schema.sql` |
| 运行期由依赖创建 | 3 张：`GRAPH_THREAD`、`GRAPH_CHECKPOINT`（graph-core 初始化）、`SPRING_AI_CHAT_MEMORY`（Spring AI JDBC 仓储） | `S3/mysql-saver-bytecode.txt:830-838`、`application.yml:28-33` |
| 金融候选表 | 51 张（521 列、138 条逻辑引用、0 物理外键） | `sql/01-schema-candidate.sql`、`schema-model.json` |
| V0.1 实际启用 | 45 张（6 张 V0.2 表不开放） | `Database-Design-V2.0.md:123-158` |
| 需调整的既有表 | 4 张：`fin_conversation`、`fin_message`、`fin_task`、`fin_query_projection` | `01:680-806`、DB 文档 `:1244-1420` |
| 迁移工具 | 无（当前 `spring.sql.init.mode=never`，`data.sql` 仅 4 表种子） | `application.yml:20-27` |

**第 11 阶段必须决策**：引入 Flyway/Liquibase 之一并纳入 V0.1 的 45 张表；明确 `GRAPH_*` 与 `SPRING_AI_CHAT_MEMORY` 的建表归属（应用账号需 DDL/ALTER 权限，或提供独立 DBA 脚本）；`02-dictionary-catalog-demo.sql` 仅作样例，不能直接作为生产种子。

## 4. 测试与验收输入

- 自动化：1814 项测试（0 失败/0 错误/0 跳过），证据 `evidence/S5/S5-test-results.md`；POC 新增 13 个测试类覆盖指标计算、Graph 集成、检查点恢复、混合计划、报告复核。
- 回归场景：V01–V13（13 个），见 `Gorson-DataAgent-Version-Task-Design-V2.0.md:146-162`；各场景对应的版本门禁（P0 / P1 / P2）以该文档与功能规格的版本列为准，需在第 11 阶段映射为验收用例。
- 金额验收：AC07（`Version-Task-Design:164`）——M001 12,860,000；M002 8,350,000；M003 4,510,000；M011 9,860,000→9,360,000；M013 2,560,000→2,060,000；M028 1,800,000→2,300,000（V0.2）。
- 非功能：10 万行数据量、10 并发（`Version-Task-Design` 中有明确阈值）；当前 POC 仅验证小样本（5 条 fixture）。
- 安全验收：需覆盖入口鉴权（TD-017）、凭证加密与回显（TD-018）、SSRF/提示词注入、越权与租户隔离（TD-001）。
- 人工回归：建议保留 `poc-v1.0` 作为对照基线，测试资源 `test/resources/financial/`（expected.json、transactions.csv）应随第 11 阶段测试资产一起迁移。

## 5. 环境与部署输入

- 本地/演示：MySQL 8、Redis、Elasticsearch 7.17（S5 环境为 docker）；后端 8065、前端 3000。
- 模型：DeepSeek-V3.2（chat）、bge-m3（embedding）；POC 仅启用 1 个 embedding 与 1 个 chat 配置。
- 已知环境缺陷：SimpleVectorStore 内存态，重启丢向量，需重新 `POST /api/agent/5/datasources/init`（TD-008）；Feasibility 输出非确定（ENV-02）；SSE 40s 静默无取消（TD-011）。
- 生产化缺口：前端仅 dev 模式验证（TD-013）；无容器化金融配置；POC 测试账号需替换（ENV-05）。

## 6. 开放决策清单（交由第 11 阶段评审）

| 编号 | 决策 | 选项 | 建议 | 关联 |
|---|---|---|---|---|
| D1 | 金融代码组织 | 单模块子包 / 独立模块 / 独立服务 | 单模块子包 | TD-006 |
| D2 | 数据库迁移工具 | Flyway / Liquibase / 手工脚本 | Flyway（MySQL 8 成熟） | TD-016 |
| D3 | 入口鉴权模型 | 全部 API Key / 会话+API Key 混合 / OAuth2 | 混合（TD-017） | TD-017 |
| D4 | 凭证加密 | AES-GCM / KMS / 外部密钥库 | KMS 或 AES-GCM + 配置密钥 | TD-018 |
| D5 | Graph 表租户列 | 增加 tenant/project 列 / 应用层隔离 | 增加列并建索引 | TD-001 |
| D6 | `SPRING_AI_CHAT_MEMORY` 归属 | 应用初始化 / DBA 脚本 / 第三方 | DBA 脚本 + 启动校验 | TD-016 |
| D7 | V0.1 表范围 | 45 张 / 51 张 | 45 张（V0.2 功能后置） | TD-017 |
| D8 | 运行账号权限 | 全 DDL / 最小权限 + 迁移账号 | 最小权限 + 迁移账号 | TD-016 |
| D9 | 编译/运行 JDK | 17 / 21 | 锁定 17 构建、21 运行需验证 | — |
| D10 | 证据缺口闭合 | 补普通 SQL 同题日志、人工多轮 | 第 11 阶段首迭代补齐 | TD-012 |

## 7. 第 11 阶段启动门禁

- [ ] TD-001/002/003/004/005/006/015/016 关闭或批准例外（ADR-10 `:75`）。
- [ ] D-01（ER 图引用）与 D-02（文档遗漏 `agent_datasource_tables`）完成勘误。
- [ ] 51→45 表范围、4 张调整表 DDL 评审通过（含 `created_at` 列序、冗余 UK、可空 UK 三项修订）。
- [ ] 迁移脚本、种子数据、回滚方案评审通过。
- [ ] 入口鉴权与凭证加密方案评审通过。
- [ ] `poc-v1.0` 作为回归对照基线纳入测试计划。
- [ ] 依赖许可证清单与 SBOM 生成完成（TD-015）。

## 8. 不在本阶段范围

- 不合并 `poc` 分支到 `dev`，不基于 POC 直接进入功能开发。
- 不修改上游 13 张表结构、不升级依赖版本、不新建数据库。
- 不把 `poc-v1.0` 当作验收基线。
