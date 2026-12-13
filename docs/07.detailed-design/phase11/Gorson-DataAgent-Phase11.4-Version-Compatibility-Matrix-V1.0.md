---
title: 第11.4阶段技术版本与兼容矩阵
type: version-matrix
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-13'
version: '1.0'
phase: '11.4'
tags:
- DataAgent
- SpringAI
- 技术选型
---

# 第11.4阶段技术版本与兼容矩阵 V1.0

## 1. 字段口径

A为原始POC/11.1盘点参考，不将声明值误当实际解析；C为11.3系列实际观察（有独立探针、运行包、日志的区别）；研发方向为决策，生产版本全部未锁定。`DIRECTION_FIXED`仅锁技术方向；`CANDIDATE`为实验可复现版本，非生产安全承诺；`OPEN`需选型或治理；`RESTRICTED`仅限实验；`DEFERRED`延后或关闭。42项是本阶段重新组织后的技术矩阵，非与11.1的42项逐行一一映射。

## 2. 版本矩阵

| ID | 领域 | 组件 | A参考 | C观察 | 研发方向 | 状态 | 启用/治理 | 来源 |
|---|---|---|---|---|---|---|---|---|
| V01 | 工具链 | JDK | release 17; runtime 21 | 21.0.13.1 / release 21 / major 65 | 统一 JDK 21 编译运行；供应商、补丁、镜像摘要第17阶段锁定 | DIRECTION_FIXED | TR-03 | S03,S05,S06 |
| V02 | 工具链 | Maven / Wrapper | 实际3.9.15；wrapper发行版3.9.12 | 3.9.15 | 3.9.15研发候选；wrapper/CI对齐及校验值待实施 | CANDIDATE | TR-03 | S03,S06 |
| V03 | 平台 | Spring Boot | 3.4.8 | 4.1.3 | C；BOM管理，禁止任意覆盖 | CANDIDATE | TR-02,TR-03 | S03,S05,S07 |
| V04 | 平台 | Spring Framework | 随A BOM | 7.0.11 | 随目标Boot BOM | CANDIDATE | TR-02 | S05,S07 |
| V05 | 平台 | Spring AI | 1.1.2 | 2.0.3 | C；与Boot/Alibaba作为组合治理 | CANDIDATE | TR-02,TR-03 | S03,S05,S07 |
| V06 | 平台 | Spring AI Alibaba / Graph Core | 1.1.2.2 | 2.0.3.0 | 保留DataAgent Graph；随组合治理 | CANDIDATE | TR-03,TR-05 | S03,S07,S14 |
| V07 | 平台 | Spring Security / WebFlux | A BOM | 7.1.3 / 7.0.11 | 保留WebFlux安全边界；默认拒绝 | CANDIDATE | TR-02,TD-017 | S07,S24 |
| V08 | 平台 | Netty | 4.1.123/4.1.114混用 | netty-common 4.2.20.Final | 按完整BOM/native classifier核验；不可强钉单个jar | CANDIDATE | TR-02 | S03,S07 |
| V09 | 平台 | Jackson | A依赖树 | 1.9.13 / 2.21.8 / 3.1.8（mapper/databind） | 分析各栈来源及序列化契约；不盲目排除 | CANDIDATE | TR-02,TR-03 | S07,S11 |
| V10 | 数据 | MySQL Server | 8.0.46 | 8.4.13 | 8.4 LTS；精确补丁和镜像digest待安全治理 | DIRECTION_FIXED | TR-06 | S03,S05,S20 |
| V11 | 数据 | Flyway core + mysql | 无正式迁移 | 12.4.0独立探针 | Flyway同版本迁移组件；独立进程和账号 | DIRECTION_FIXED | TR-06 | S05,S11,S20,S21 |
| V12 | 数据 | MySQL Connector/J | 9.3.0 | 26.10.0运行包 | 随目标BOM；独立迁移探针与应用实际组合分别验证 | CANDIDATE | TR-02,TR-06 | S03,S07,S11 |
| V13 | 数据 | MyBatis Starter / core | 3.0.4 / 3.5.17 | 4.1.0 / 3.5.19 | 保留MyBatis；事务与阻塞调度专项验收 | DIRECTION_FIXED | TR-03,TR-06 | S03,S07 |
| V14 | 数据 | HikariCP / Druid | Druid 1.2.22 | HikariCP 7.0.2 / Druid 1.2.22 | 连接池保持待定；先核实际DataSource，Druid AST单列 | OPEN | TR-02,TR-06 | S07,S04 |
| V15 | 数据 | SQL AST Parser | Druid 1.2.22 | Druid 1.2.22 | V0.2优先评估Druid解析；只读投影与AST限制；版本待治理 | CANDIDATE | TD-005 | S07,S24 |
| V16 | 数据 | Graph Checkpoint | MysqlSaver 1.1.2.2 | 2.0.3.0，真实进程恢复 | MySQL；禁止应用自动建表；服务端绑定及授权 | DIRECTION_FIXED | TR-05,TR-06 | S07,S14 |
| V17 | 数据 | JDBC ChatMemory | 1.1.2 | 2.0.3；sequence_id；并发失败 | JDBC + 会话串行读改写；独立业务历史 | DIRECTION_FIXED | TR-05 | S07,S13 |
| V18 | 检索 | Elasticsearch Server | 7.17.20 | 8.19.0独立探针 | 8.x受支持版本线；部署版本与客户端整体复验 | CANDIDATE | TR-07 | S03,S15 |
| V19 | 检索 | Elastic Java/REST Client | 8.18.0 | 8.18.0运行包；独立探针通过 | 修复Rest5Client缺类，版本待治理，禁止直接强钉 | OPEN | TR-03,TR-07 | S07,S08,S15 |
| V20 | 检索 | Spring AI ES Store | 1.1.2 | 2.0.3 | 持久化Schema检索优先ES；应用集成及删除隔离通过才启用 | CANDIDATE | TR-07 | S07,S08 |
| V21 | 检索 | SimpleVectorStore | 1.1.2内存 | 实验自定义适配器 | 仅本地合成数据；非生产，正式持久化方案另验 | RESTRICTED | TR-07 | S11,S18 |
| V22 | 检索 | Milvus | SDK2.5.8 | starter/store存在；未实测 | 备选不部署；评估排除 | DEFERRED | TR-02 | S03,S07 |
| V23 | 模型 | OpenAI Java SDK | OpenAiApi | openai-java-core 4.101.0 | 可配置Chat/Embedding provider；兼容默认路径，不支持配置明确拒绝 | CANDIDATE | TR-04 | S07,S18 |
| V24 | 模型 | LLM / Embedding | DeepSeek-V3.2 / bge-m3 POC | 本地Mock | 保留可配置provider；真实模型ID、维度、限额另验 | OPEN | TR-04,TD-003 | S01,S11 |
| V25 | 模型 | MCP SDK | 0.14.0/0.17.0混用 | 2.1.0（mcp/core/json-jackson3） | V0.3能力；当前关闭外部入口并检查依赖可达性 | DEFERRED | TR-02,TR-04 | S03,S07 |
| V26 | 模型 | DashScope / Sandbox | Alibaba 1.1.2.2 | Alibaba 2.0.3.0 | 按使用范围裁剪；代码执行V0.3，禁止宿主socket暴露 | DEFERRED | TR-02 | S07,S04 |
| V27 | 解析 | Apache POI / CSV | 历史解析依赖 | POI 4.1.2/5.5.1混合；commons-csv 1.8 | V0.1 Excel/CSV；显式依赖、版本收敛、解析限额 | OPEN | TR-02,TR-06 | S07,S04 |
| V28 | 解析 | Tika / PDFBox | Tika 3.2.3 | Tika 3.3.1 / PDFBox 3.0.7 | V0.2电子PDF，V0.3 OCR；V0.1评估裁剪 | DEFERRED | TR-02 | S03,S07 |
| V29 | 存储 | 原文及报告存储 | 本地/适配器 | 无正式存储验收 | V0.1受控本地存储接口；生产对象存储待部署选型 | OPEN | TD-001,TD-018 | S04,S24 |
| V30 | 中间件 | Redis / Kafka / Nacos | 已有本地独立容器或未用 | 无正式集成证明 | V0.1不引入；数据库任务表+Worker | DIRECTION_FIXED | TD-006 | S03,S24 |
| V31 | 前端 | Node / pnpm | 24.15.0 / 11.9.0 | 24.15.0 / 11.9.0 | Node24与pnpm11.9.0候选，固定执行器及补丁 | CANDIDATE | TR-07,TR-08 | S03,S05,S16 |
| V32 | 前端 | Nuxt | 4.3.0（盘点lock） | 4.3.x（报告） | 保留Nuxt；精确运行解析以最终lock为准 | DIRECTION_FIXED | TR-07 | S03,S05,S16 |
| V33 | 前端 | Vue / Vuetify | 3.5.27 / 3.11.8（盘点lock） | 沿用锁文件；独立版本未复核 | 保留框架；最终lock及浏览器验收 | DIRECTION_FIXED | TR-07 | S03,S16 |
| V34 | 前端 | Pinia / ECharts / Axios | 源码^3.0.4 / ^6.0.0 / ^1.13.4 | 未独立解析精确版本 | 保留现有用法；最终lock及安全审计 | CANDIDATE | TR-07,TR-08 | S04,S16 |
| V35 | 前端 | TypeScript / Vitest | 5.9.3 / 3.2.7（盘点lock） | 未独立执行单测 | 保留；frozen install + unit + build + 浏览器联调 | CANDIDATE | TR-07 | S03,S16 |
| V36 | 测试 | Mockito / Byte Buddy | A解析版本见S03 | 5.23.0 / 1.18.17 | 优先修ES缺类；不直接归因JDK21 | CANDIDATE | TR-03 | S07,S08 |
| V37 | 测试 | H2 / Testcontainers | 2.3.232 / 1.21.4 | C POM属性仍为2.3.232 / 1.21.4 | 实际解析待核；MySQL方言验收必须真实MySQL | CANDIDATE | TR-03,TR-06 | S03,S17 |
| V38 | 质量 | Checkstyle / Spotless / JaCoCo / Failsafe | POM插件 | Checkstyle 0；Spotless跳过；exec无HTML；Failsafe未执行 | 保留原门禁或经ADR批准的等价门禁；完整verify必须通过 | OPEN | TR-03 | S08,S11,S17 |
| V39 | 观测 | OpenTelemetry / Langfuse | 1.43.0解析 / disabled | 1.62.0运行包 | 结构化日志/trace；外发默认关闭，脱敏 | CANDIDATE | TD-010,TD-015 | S03,S07 |
| V40 | 部署 | Docker / Compose | 29.1.3 / 2.40.3（盘点） | 隔离容器实验 | Compose单实例优先；固定镜像digest、扫描、备份 | DIRECTION_FIXED | TR-08,TD-006 | S03,S11 |
| V41 | 治理 | CycloneDX / OSV / SPDX | 盘点未完成 | 467组件；71条ID；146 classifier错误 | 采用标准工具；最终依赖图、真实PURL、扫描覆盖与许可义务 | DIRECTION_FIXED | TR-02,TR-08 | S07,S09,S10,S11 |
| V42 | 安全 | 鉴权 / 凭证管理 | 原入口存在旁路 | 未完成正式安全实现 | 会话+外部Key；自发Key单向验证；第三方秘密外部管理优先 | DIRECTION_FIXED | TD-001,TD-017,TD-018 | S01,S24 |

## 3. 兼容矩阵与实际验证范围

| 组合/边界 | 现有证据 | 研发约束 | 剩余验收 |
|---|---|---|---|
| JDK21 + C组合 | 303源码release21，应用启动，普通Graph/SSE运行 | 保持组合，不混用旧API | 1713测试失败项与全量verify修复 |
| Spring AI2 + OpenAI SDK | Mock基本路径 | 动态配置、代理和自定义路径必须明确支持/拒绝 | 真实内部工具、路径请求记录及图表流式回归 |
| Spring AI ES Store2.0.3 + client8.18 | 独立探针可检索；应用测试8个缺类错误 | 按实际transport/BOM对齐 | 真实应用检索、删除、隔离、重启 |
| MySQL8.4.13 + Flyway12.4 | 45→51，专用账号、checksum | 按最终驱动和DDL重验 | 非空样本、20条V0.2引用、约束负例、迁移失败恢复 |
| Graph2.0.3.0 + MySQL | 同线程kill -9恢复 | 逻辑thread_name与物理thread_id区分 | 租户授权、并发、取消、fencing |
| ChatMemory2.0.3 + MySQL | sequence_id；8线程7死锁异常 | 完整读改写串行；业务历史独立 | 大窗口唯一ID及正常窗口顺序/幂等 |
| Nuxt/Node24/pnpm | frozen build与SSR 200 | lockfile精确解析；安全扫描 | 单测、生产代理、浏览器SSE/取消/权限 |
| Jackson1/2/3、Netty native | 实际运行包存在多栈 | 不得盲排；检查传递路径及序列化 | checkpoint/JSON/工具契约和CVE回归 |
| POI/Tika/PDFBox | 运行包可见；POI多版本 | Excel/CSV优先，按启用能力瘦身 | 恶意文件、限额及版本收敛 |

## 4. 证据索引

以下是本地项目相对路径，原始证据不进入公开仓库，未在本包复制。对应报告与固定设计原件用于11.5只读核验。

| ID | 来源 |
|---|---|
| S01 | docs/06.upstream/phase10.2.1/Gorson-DataAgent-Phase11-Inputs-V2.1.md |
| S02 | docs/06.upstream/phase10.2.1/Gorson-DataAgent-Technical-Debt-Register-V2.1.md |
| S03 | evidence/Phase11/11.1/technology-inventory.json |
| S04 | docs/07.detailed-design/phase11/Gorson-DataAgent-Phase11.2-Technology-Selection-Review-V1.0.md |
| S05 | evidence/Phase11/11.3.2/version-matrix.json |
| S06 | evidence/Phase11/11.3.2-closeout/artifact-and-protection-manifest.json |
| S07 | evidence/Phase11/11.3.2-closeout/artifacts/runtime-jars-resolved.json |
| S08 | evidence/Phase11/11.3.2-closeout/logs/50b-mvn-verify.log |
| S09 | evidence/Phase11/11.3.2-closeout/sbom/osv-details.json |
| S10 | evidence/Phase11/11.3.2-closeout/sbom/license-inventory.json |
| S11 | docs/07.detailed-design/phase11/Gorson-DataAgent-Phase11.3-Closeout-Decision-V1.0.md |
| S12 | evidence/Phase11/11.3.2-closeout/logs/95-k05-db04.log |
| S13 | evidence/Phase11/11.3.2-closeout/logs/98-k06-chatmemory.txt |
| S14 | evidence/Phase11/11.3.2/logs/94-p02-after.log |
| S15 | evidence/Phase11/11.3.2/logs/99-k07-es-probe.txt |
| S16 | evidence/Phase11/11.3.2/logs/99-k07-frontend-build.out.log |
| S17 | evidence/Phase11/11.3.2-closeout/config/pom-root.xml |
| S18 | evidence/Phase11/11.3.2-closeout/patch/candidate-C.patch |
| S19 | evidence/Phase11/11.3.2-closeout/corrected-gates.json |
| S20 | evidence/Phase11/11.3.2-closeout/db/V0.1.0__v0_1_61_tables.sql |
| S21 | evidence/Phase11/11.3.2-closeout/db/V0.2.0__v0_2_increment_6_tables.sql |
| S22 | evidence/Phase11/11.3.2-closeout/logs/97-k05-db06.txt |
| S23 | evidence/Phase11/11.3.2-closeout/logs/62-test-triage.log |
| S24 | docs/06.upstream/phase10.2.1/Gorson-DataAgent-System-Architecture-V2.1.md |
| S25 | docs/06.upstream/phase10.2.1/Gorson-DataAgent-Version-Task-Design-V2.1.md |

机器可读版本：`technology-version-matrix.json`。所有 `production_version` 均为 null；不是POM、BOM或依赖锁文件。
