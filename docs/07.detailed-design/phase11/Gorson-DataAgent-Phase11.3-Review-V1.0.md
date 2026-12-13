---
title: Gorson-DataAgent 第11.3阶段专项验证评审
type: review
topic: phase11
status: BLOCKED
created: 2026-12-11
version: '1.0'
tags: [DataAgent, TechnicalValidation, SpringAI]
---
# 第11.3阶段专项验证评审 V1.0

## 1. 裁决及固定输入

11.3 实验交付验收通过；正式技术选型门禁仍为 BLOCKED。不得进入11.4生产版本冻结。保留 11.3 原报告、失败记录和全部产物。建议新增11.3.1增量适配与门禁补验，不重复已完成的独立探针。方案C仍为优先候选，A仅对照，B仍待批准，D不执行。运行本次补验任务的用户指令构成对限额内适配的批准；本评审不授权超限改造、正式仓库写入或生产部署。

- 正式基线 `e7ffa0ab2851cfa273dca4e65de5769f2cc066af`；POC `poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`。
- 输入 `11.3.zip`，RUN_ID `P11-3-20261211T084500`；任务书 V1.0、11.2选型评审、V2.1设计。
- ZIP实际109文件（108条manifest加manifest本身），全部108条SHA256匹配，CRC通过；11,345,241 B（未压缩）。未在用户环境重跑实验。

## 2. 分项评审

| 任务 | 独立证据裁决 | 未满足门禁 |
|---|---|---|
| V11-01 | PASS_WITH_NOTES：两份1205文件清单独立按路径比对，唯一差异为忽略的IDE workspace；历史证据已纳入 | POC工作区独立写后清单、统一工具链索引哈希及容器完整状态证据不足；引擎重启不等于服务全程无中断 |
| V11-02 | BLOCKED：A 1712/0/0/0 Surefire实际成功，C真实编译失败 | C main/test compile、核心回归、应用启动、真实Graph/SSE；A运行及POC fixture本轮未证实 |
| V11-03 | PARTIAL：金融45→51表及Flyway探针通过 | 13管理表、目标运行表统一迁移；全量审计、CHECK/PK/UK负例、数据保持、validate/失败恢复 |
| V11-04 | PARTIAL：24/24 SQL权限断言成功，修复schema级DML授权 | 完整应用非DDL账号启动、正常读写、缺表失败；最小授权细化、投影实际资源授权隔离 |
| V11-05 | PARTIAL：目标JAR级持久化及新排序键探针通过 | 实际应用进程重启、暂停/恢复/反馈、跨租户项目拒绝、并发CAS与首建竞态、ChatMemory并发 |
| V11-06 | PARTIAL：ES8.19.0关键字CRUD成功 | 目标实际Java客户端、Spring AI VectorStore及DataAgent检索、向量和隔离 |
| V11-07 | PARTIAL：安装及生产build成功 | 成功重跑脚本无显式frozen标志，缺前后完整lock hash证据；单测、preview、SSE/XSS烟测未交付 |
| V11-08 | PARTIAL / P0未放行：A/C依赖清单已有 | 标准SBOM、漏洞、许可证、实际链接兼容，扫描未知不得视为安全 |

以上为评审对任务书原验收范围的重新映射，不修改Codex历史结果、不否认已成功的子实验。

## 3. 勘误和风险

| 编号 | 复核依据及裁决 |
|---|---|
| E01 | `08-A-tests.log` 末尾1712 tests，0 failures/errors/skips，BUILD SUCCESS；执行命令为mvn test，跳过Spotless/Checkstyle，非完整verify，也非POC历史1814。A编译日志303源文件release17，不是300。 |
| E02 | `07-C-compile-online.log` 16条带文件/位置的ERROR出现次数，实际8个唯一诊断位置（Maven结尾重复打印），3文件、4类断裂。当前失败不代表适配后不可行，javac首轮报错不能推断总成本。 |
| E03 | `platform-migration-assessment.md` 给出的部分C POM、API探针日志未随ZIP交付；候选依赖树已在 `experiments/supply-chain/C`，后续补充实际POM、effective POM、JAR签名与哈希。 |
| E04 | `25-flyway12-run.log` 12.4.0真实迁移51金融表+history=52表，驱动9.3.0而非C应用26.10.0；没有证据证明整套C数据源/Flyway集成。旧版告警不等于迁移失败。 |
| E05 | `24-mysql-permissions-v3.log` 24个PASS；204个表级权限为探针方案，不是所有表均需四种权限的正式最小授权证明。Graph探针使用迁移账号，不能证明应用非DDL运行。 |
| E06 | `50-graph-harness.log` 新saver/repository对象恢复，不是服务进程重启；4×5同线程put及初始checkpoint计21，证明累积写入，不证明后写覆盖/线性一致或无丢失的业务状态推进。`51-graph-index-check.log` UNIQUE实测有效，另有saved_at列查询错误（该列不在THREAD），不影响唯一性元数据。 |
| E07 | Graph 2.0.3.0的active_thread_name生成列及checkpoint_seq、JDBC memory 2.0.3的sequence_id需要纳入所选版本的基础DDL。新建正式库无需先创建旧表再以产品V0.3升级；仅存在真实旧数据迁移需求时另设基础设施迁移版本。外键不是2.x才首次出现，1.x已有CASCADE。 |
| E08 | `30-frontend-build.ps1` 成功重跑脚本调用pnpm install未明确--frozen-lockfile；日志显示lockfile up to date且build_exit=0，归档lockfile SHA256与单份记录匹配，但不是前后冻结证明。 |
| E09 | C依赖树实际解析 `elasticsearch-java:8.18.0`，不能以Boot管理9.x声称实际9.x；Netty handler 4.2.20.Final + native-epoll 4.1.114.Final；Jackson 3.1.8与2.21.8同时存在（不同group/package，非自动错误）；MyBatis starter仍3.0.4。0 omitted-for-conflict只是当前输出未显示冲突，不证明类路径收敛。 |
| E10 | ZIP中的实验账号脚本存在疑似明文临时凭证赋值；不复述、不上传公开仓库。确认仅实验使用，结束后轮换/销毁实验账号，公开材料只保留脱敏副本；原证据本地保留。 |
| E11 | 前后清单显示IDE差异；POC仅有导出清单而无同口径工作区写后清单；前后索引报告使用不同hash口径，不宜宣称所有Git原始指纹逐字节独立证实。未发现正式源码或历史证据实际内容差异。 |

## 4. 下一轮方向

建议先对现有三个编译断点文件执行受控语义适配：DynamicModelFactory需同时验证Chat和Embedding模型以及动态Provider/代理；MetadataAwareSimpleVectorStore保留过滤、按元数据清理行为；DataAgentConfiguration保留工具发现优先级、MCP server工具排除及超时配置，并关闭运行时DDL。原始C源码编译失败是一个真实阶段性门禁，不是禁止经评审继续适配的永久结论。

11.3.1只补缺口，优先P0。沿用20个生产源码文件/500行增删预算（累计相对固定dev），预计超限必须停止评估，不以降低核心能力换编译通过。实际源码还未修改，不能预估为必然可行。D1–D10继续维持11.2推荐、所有TD保持OPEN。下一轮验收后再决定是否冻结C、是否需转B或独立迁移立项。
