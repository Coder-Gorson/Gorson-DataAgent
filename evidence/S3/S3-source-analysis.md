---
title: "S3 源码范围、模块与装配"
stage: S3
baseline_sha: "27e7baa85db868a7364a977031f8f705d5988f1c"
date: "2026-12-07"
status: review-ready
---

# S3 源码范围、模块与装配

状态约定：VERIFIED＝固定源码或指定依赖字节码确认；OBSERVED＝已有 S2 运行证据；PROPOSED＝S4 候选方案；UNKNOWN＝未验证。静态路径可达不等于运行通过。所有源码链接指向独立固定基线副本，路径及行号在 source-anchors.json 中可校验。

## 基线与保护

VERIFIED：分析 target/s2-27e7baa/source（无独立 .git，因此不能称其“Git 工作区干净”）。以正式仓库 git ls-tree 的固定 SHA 逐文件校验 735 个 tracked blob：23 完全一致、712 仅 CRLF、0 内容差异。正式工程 HEAD=68494f10e59d6169167e564568b122fc24156079，分支 dev；正式工程并非直接处于上游 SHA。17 个既有 staged 文档保留，tracked unstaged diff 为空；未跟踪参考资料另存 SHA-256。证据：[baseline-verification.json](baseline-verification.json)。

OBSERVED：S2 原生 WSL Git 副本的 SHA/clean 记录及 LF verify 结果见 ../S2/linux-git-head.txt、linux-lf-status.txt、linux-lf.exit 和 S2-baseline.md。本阶段未把历史 clean 声明为当前 WSL 临时目录仍在；当前分析对象经过全部 blob 校验，不重新克隆 main。基线文件可复现，但 target 可能被将来 clean 删除，应在技术评审前保留该副本。

## 实际工程与依赖

| 对象 | 实际结构/版本 | 依据 |
| --- | --- | --- |
| 父工程 | spring-ai-alibaba-data-agent；packaging pom；只声明 data-agent-management 一个 Maven 子模块 | [pom.xml:13](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/pom.xml:13)（<modules>） |
| 后端 | spring-ai-alibaba-data-agent-management；Spring Boot 应用，非独立 graph Maven 模块 | [data-agent-management/pom.xml:12](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/pom.xml:12)（<artifactId>spring-ai-alibaba-data-agent-management） |
| 版本 | Java target 17；Spring Boot 3.4.8；Spring AI 1.1.2；Alibaba Graph/Sandbox 1.1.2.2；MyBatis starter 3.0.4；Druid 1.2.22 | [pom.xml:24](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/pom.xml:24)（<spring-ai-alibaba.version>） |
| 向量 | Elasticsearch client 8.18.0；这不是 ES 7.17.20 已兼容的证明。S3 不接入或升级 ES | [pom.xml:68](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/pom.xml:68)（<elasticsearch-client.version>） |
| 前端 | data-agent-frontend-nuxt 独立 Nuxt/Vue 包，不在 Maven reactor；Nuxt ^4.3.0、Vue ^3.5.27、TS ^5.9.3、Vitest ^3.2.7，均为声明范围而非安装实测版本 | [data-agent-frontend-nuxt/package.json:14](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-frontend-nuxt/package.json:14)（"dependencies"） |
| 其他 | 根 mvnw/mvnw.cmd/.mvn；README.md；docs/QUICK_START.md；前端 pnpm-lock.yaml；resources/sql/schema.sql；resources/application.yml。未复制配置值以免泄密。 | 固定 tree 全量清单见 baseline-verification 与 source-index |

[可编辑图：maven-modules](diagrams/maven-modules.mmd)

## Java 包与 Bean 装配

| 包（统一前缀 com.alibaba.cloud.ai.dataagent） | 责任与方向 |
| --- | --- |
| controller | HTTP 输入、Graph 流、会话消息管理 → service；不是业务 Runtime 实现 |
| service.graph / service.llm / service.nl2sql | Graph 编译调用、模型请求、SQL prompt/生成；调用 workflow、connector、mapper 等 |
| workflow.node / workflow.dispatcher | NodeAction 返回 State 增量或 streaming generator；EdgeAction 返回路由字符串 |
| config / properties / util | Bean 与条件配置、属性、NodeBeanUtil/FluxUtil/StateUtil；NodeBeanUtil 从 ApplicationContext 取节点并包装 async |
| mapper / entity | MyBatis 管理库持久化；没有应当虚构的 Spring Data Repository 层 |
| connector | Accessor/JDBC/pool/ddl 多数据源访问，与应用管理库 Datasource 的责任不同 |
| dto / bo / vo / constant / prompt | 计划、schema/result、HTTP/SSE、状态常量与模板；金融 DTO 应跟随既有分层 |

装配证据：com.alibaba.cloud.ai.dataagent.DataAgentApplication；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/DataAgentApplication.java:24](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/DataAgentApplication.java:24)（class DataAgentApplication）；com.alibaba.cloud.ai.dataagent.util.NodeBeanUtil；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/util/NodeBeanUtil.java:42](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/util/NodeBeanUtil.java:42)（getNodeBeanAsync）；com.alibaba.cloud.ai.dataagent.config.DataAgentConfiguration；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/config/DataAgentConfiguration.java:149](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/config/DataAgentConfiguration.java:149)（public StateGraph nl2sqlGraph）。节点由 @Component 注册，Graph Bean 集中注册动作；GraphServiceImpl 构造时 compile 一次。com.alibaba.cloud.ai.dataagent.service.graph.GraphServiceImpl；[data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:72](D:/workspace/self_study/Gorson-DataAgent/target/s2-27e7baa/source/data-agent-management/src/main/java/com/alibaba/cloud/ai/dataagent/service/graph/GraphServiceImpl.java:72)（this.compiledGraph =）

[可编辑图：java-packages](diagrams/java-packages.mmd)

## 分析范围与复现

对 735 个基线文件做身份校验；对其中非 test 的 Java/XML/Vue/TS/SQL/TXT/JSON 建立 409 项文件索引。核心全文精读覆盖 Graph 配置、16 Nodes、11 Dispatchers、Planner DTO、GraphService、FluxUtil、SQL/Python/Report、前端 graph service/store/timeline/message、管理库 schema 与候选 51 表。source-index 是扫描范围，不表示每个文件每个方法均被人工审计；核心结论以 source-anchors 定位为准。

本阶段不运行应用、不调模型、不执行 SQL、不重跑 S2 测试。S2 verify PASS 为历史 OBSERVED；S3 验证只验证证据、引用和未改动约束。
