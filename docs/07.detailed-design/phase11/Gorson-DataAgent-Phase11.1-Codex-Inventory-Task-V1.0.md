---
title: 第11.1阶段 技术栈盘点与依赖基线核验任务书
type: codex-task
topic: 企业智能流水分析与现金流尽调
status: ready-for-execution
created: '2026-12-10'
version: '1.0'
tags:
- DataAgent
- 技术选型
- 依赖管理
- SpringAI
---

# 第11.1阶段 技术栈盘点与依赖基线核验任务书 V1.0

## 1. 目标及范围

第10.2.1阶段已通过最终评审（PASS_WITH_RECORDED_RISKS）。本任务仅执行11.1：取得正式研发源码、实际解析依赖、当前本地运行环境、POC历史实测四类基线及差异清单，为11.2选型提供证据。不得把声明版本、历史实测版本、当前安装版本和最终选定版本混为一谈。

后续顺序：11.2候选技术选型评审 → 11.3隔离环境专项验证 → 11.4正式技术栈与ADR固化 → 11.5验收。此次完成后停止，不自动进入11.2。

## 2. 固定输入与前置条件

正式工程：`D:/workspace/self_study/Gorson-DataAgent`；分支 `dev`。可使用WSL2或Git Bash，但记录实际执行环境，不能把Windows与WSL的JAVA_HOME、Maven缓存、Node混用。

| 基线 | 固定值 | 用途 |
|---|---|---|
| 最终整改/验收 | `e7ffa0ab2851cfa273dca4e65de5769f2cc066af` | 本次正式源码读取起点 |
| 源码核验 | `68494f10e59d6169167e564568b122fc24156079` | 历史源码核验参考 |
| 架构设计交付 | `3873723f2ffb81637b53315cf3a6f946a830cbbf` | V2.1历史交付参考 |
| 官方上游 | `27e7baa85db868a7364a977031f8f705d5988f1c` | main参考 |
| POC实现 | `4b72626f9de6e806c0dcd732a5f8387b72dafa95` | 实验实现参考 |
| POC冻结 | `poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c` | 只读验收证据参考 |

必须读取：

- `docs/06.upstream/phase10.2.1/README.md`
- `docs/06.upstream/phase10.2.1/Gorson-DataAgent-Phase11-Inputs-V2.1.md`
- 同目录 `Gorson-DataAgent-Technical-Debt-Register-V2.1.md`、`Gorson-DataAgent-ADR-10-POC-Baseline-V1.1.md`、`Gorson-DataAgent-System-Architecture-V2.1.md`、`Gorson-DataAgent-Database-Design-V2.1.md`、`Gorson-DataAgent-Version-Task-Design-V2.1.md`、`schema-model.json`、`sql/01-schema-candidate.sql`、`sql/04-v01-logical-reference-audit-candidate.sql`。
- 本地 `evidence/Phase10.2.1/` 三份核验报告及 `final-review.md`（若存在）；本地S3/S5证据，缺失则使用固定Tag的脱敏文档并标明来源。不得把Tag与本地原始证据视为逐字节同一文件。

交接材料若存在历史统计或门禁口径差异，以最终评审及当前V2.1正式设计为准，并记差异：V01–V19（不是旧摘要V01–V13）；51/521/138/0，V0.1 45与V0.2新增6；上游13/145/10；19项债务未关闭；S5五行POC不等同于正式AC07。

## 3. 约束和保护

- 不修改业务代码、POM/BOM、package.json、锁文件、配置、SQL、设计原件、历史证据、Git忽略规则或其他工程文件；不执行git add/commit/push/merge/reset/checkout/tag，不启动或停止任何已有容器/服务。
- 不启动应用、不执行数据库DDL/DML、不运行全量构建/测试、不安装或升级JDK、Maven、Node、pnpm、框架依赖及扫描器。不接入真实数据或调用付费LLM。
- 优先使用当前工具及已缓存依赖离线解析；允许读取现有外部工具缓存。离线解析失败，保留失败原因；未经授权不切换镜像、不拉取新依赖、不重试联网下载。不要为了得到PASS修改settings或POM。Maven诊断若产生target等新文件，应停止并记录；不要清理原有文件。
- 输出只允许写入 `evidence/Phase11/11.1/`（已由 `/evidence/` 忽略）。可在系统临时目录保存中间文件；不得将凭证、原始settings.xml、环境变量全量输出、带鉴权URL、真实数据或秘密写入报告/日志。依赖仓库地址若含内部信息只用占位符。输出默认本地，不发布。
- 运行前后核对HEAD、索引、工作树及受保护文件SHA256；应覆盖跟踪文件及 `docs/参考资料/`、已有 `evidence/`（含忽略日志），新任务输出目录排除。记录保护清单聚合方法、数量及前后指纹；不得以仅比较git status代替内容保护。任务书若新放置在未跟踪目录，将其记为前置已有文件。
- `dev` HEAD与固定验收基线不一致时，先核验差异。若存在未授权的代码/依赖/SQL变更或其他暂存变更，停止并记录BLOCKED；纯文档新增也须明确记录，不擅自修改或提交。

## 4. 远程源码已知声明（核验锚点，不是选型结论）

以下来自固定验收提交 `e7ffa0a` 的实际源码读取；本地需再次核对，并补齐实际解析、运行及POC实测证据。

| 组件 | 声明/历史值 | 本轮重点 |
|---|---|---|
| Java | `java.version=17`，source/target引用该属性 | S5 JDK21与当前JDK分别记录；确认release、实际classfile目标 |
| Spring Boot / AI | 3.4.8 / 1.1.2 | effective-POM及传递解析值 |
| Spring AI Alibaba / graph-core | 1.1.2.2（属性引用需核对） | 实际GAV、JAR、来源、SHA256 |
| DashScope SDK | 2.15.1 | BOM覆盖、实际传递依赖 |
| MyBatis / Druid | 3.0.4 / 1.2.22 | 各starter、连接池实际生效路径 |
| ES Java Client | 8.18.0（父POM声明） | 对照本地/POC ES 7.17.x；不假定兼容 |
| H2 / Testcontainers | 2.3.232 / 1.21.4 | 测试scope与实际依赖 |
| Maven Wrapper | wrapper 3.3.4、distribution Maven 3.9.12 | S5实测3.9.15；本机实际版本另列 |
| 前端 | Nuxt ^4.3.0、Vue ^3.5.27、Pinia ^3.0.4、ECharts ^6.0.0、Vuetify ^3.11.8、pnpm ^11.9.0 | 区分semver声明、lock解析、实际安装及Node/pnpm执行器 |
| 数据库与缓存 | S5 MySQL8、Redis、ES；历史模型DeepSeek-V3.2、bge-m3 | 镜像/容器存在不等于已启用或兼容 |

源码位置：根 `pom.xml`、`data-agent-management/pom.xml`、`.mvn/wrapper/maven-wrapper.properties`、`data-agent-frontend-nuxt/package.json`、`pnpm-lock.yaml`。上述远程核验仅覆盖声明，不代表依赖已解析。

## 5. 执行任务 I01–I08

### I01 固定基线与保护快照

读取第2节输入，记录分支、HEAD、Tag解引用、暂存区、已存在未跟踪/忽略文件、远程跟踪分支。生成保护范围的排序清单（相对路径、大小、SHA256）与聚合SHA256。验证 `git check-ignore` 对新任务输出生效。禁止直接输出远程URL中的凭证。

```bash
git branch --show-current
git rev-parse HEAD
git rev-parse 'poc-v1.0^{commit}'
git status --short
git diff --cached --name-only
git diff --name-status 68494f10e59d6169167e564568b122fc24156079 HEAD
git check-ignore evidence/Phase11/11.1/inventory-report.md
```

### I02 构建与运行工具链

分别盘点操作系统/WSL、JDK运行/编译器、Maven系统版本与Wrapper发行版、实际settings及本地仓库路径、Node、npm、pnpm、Docker和Compose版本。只读探测，不启动服务。记录工具是否存在、执行路径（脱敏）、版本命令及退出码。Wrapper未缓存时不要触发下载；读取properties并记录NOT_VERIFIED。

```bash
java -version
javac -version
mvn -v
node -v
npm -v
pnpm -v
docker version
docker compose version
```

重点确认本地实际Maven仓库，不能只搜索 `~/.m2/repository`。历史S5使用 `settings-gorson.xml`、Windows `D:/maven_repository_gorson`（WSL通常 `/mnt/d/maven_repository_gorson`）；这是历史线索而非当前事实。检查实际settings选择、`localRepository`、命令覆盖属性等，必要时通过已缓存help插件离线获取effective值。不得复制settings原文。

### I03 Maven直接与传递依赖

解析根POM及模块POM、parent/BOM、profiles、plugins、dependencyManagement、scope、exclusions和版本属性。优先在正式源码上用当前已缓存的Maven插件执行只读goal；未缓存就保留NOT_VERIFIED。下列为示例，`<实际settings>` 替换为确认路径；若默认settings为实际入口则去掉 `-s`。输出路径使用任务证据目录绝对路径，写前检查不含秘密。命令原始输出经脱敏后保存。

```bash
mvn -o -s '<实际settings>' -pl data-agent-management help:effective-pom -Doutput='<证据目录>/effective-pom.xml'
mvn -o -s '<实际settings>' -pl data-agent-management dependency:tree -Dverbose -DoutputFile='<证据目录>/dependency-tree.txt'
```

如需临时原始输出，先写入系统临时目录并脱敏。不要输出effective-settings原文。记录实际active profiles、Java source/target/release、BOM冲突/覆盖、重复版本、omitted/conflict、运行与测试scope。至少覆盖Boot、AI、Alibaba Graph、MCP、DashScope、MyBatis、Druid、MySQL、H2、Testcontainers、ES、Milvus、Tika/解析、SQL parser、Netty、HTTP客户端、日志、JSON、测试及构建插件；不存在/未解析应明确标记。不能把静态POM解析作为effective-POM成功的替代。

### I04 Graph / ChatMemory 与本地JAR资源

在I02确认的真实本地仓库定位 `spring-ai-alibaba-graph-core` 及JDBC ChatMemory相关JAR（实际GAV由I03或本地POM确定，不猜artifact路径）。记录精确版本、JAR大小、SHA256、POM来源线索、依赖范围；缺失时区分未找到与尚未搜索真实仓库。`_remote.repositories` 仅作为缓存来源线索，不等同签名或可信性证明。

只读使用已有 `jar tf` / `javap -p -c` 或ZIP读取，提取MysqlSaver类、相关DDL资源、表名及字段/键候选、初始化方法、线程逻辑标识与物理ID映射、JDBC ChatMemory的schema资源和初始化配置。如果只有字节码字符串，明确其不是数据库实际执行结果。对照S3/S5；列出11.3需实测的DDL、初始化开关、重启恢复、账号权限、ID映射和隔离边界。不得修改第三方表、执行DDL或启动应用。

### I05 数据库、缓存、向量与运行环境

只读查看现有容器列表、镜像tag/digest、端口和健康状态（不输出环境变量或连接秘密），核对本地服务版本可证据化程度；如已有不含凭证的只读版本探测可用，则记录命令和结果，否则NOT_VERIFIED。不连接真实数据库或执行候选SQL。

核验 `schema.sql` 13表/145列/10物理FK、51/521/138/0金融候选、45/6范围、04脚本118引用+2空值检查。此处只引用并验证已有文件哈希/静态统计，不重复完整R01–R08。盘点SQL init、Graph/ChatMemory、连接池、默认profile、SimpleVectorStore、ES/Milvus profile及启用条件。区分“配置存在/依赖存在/容器运行/功能实测”。记录ES client 8.x与ES 7.x的兼容性待验证，不能因端口可达判PASS。识别当前无迁移工具（若源码不同，以实测为准）；Flyway/Liquibase/手工脚本和45/51选择均留11.2评审，11.3空库验证。

### I06 前端及其他能力依赖

读取package.json、pnpm-lock.yaml、Nuxt配置、Docker部署文件，记录锁文件SHA256、lockfileVersion、直接依赖声明及importer解析版本、Node/pnpm要求来源、已安装依赖证据（若存在）、生产构建脚本。不得运行pnpm install/build；实际生产构建留11.3。盘点文件存储、Excel/CSV/PDF解析、动态SQL AST、模型provider/embedding、可观测性、安全认证及密钥管理候选所需依赖，标明已有/未有/未知；不提前实现或引入组件。

### I07 许可证、供应链及技术债输入

读取上游LICENSE/NOTICE（缺失如实记录），从已解析POM、JAR元数据及前端lock整理可证据化的许可证/依赖坐标，区分直接、传递、运行、开发/测试范围。记录已有SBOM生成器、漏洞扫描器及可用的本地数据库/报告版本；本轮不安装扫描器，不宣称完整SBOM或无漏洞。未解析的许可证、依赖、安全公告和SBOM缺口提交11.2/11.3，最终11.5门禁必须处理或明确例外。

对照D1–D10开放决策与TD-001–019；至少给出11阶段相关TD-008/013/015/016/017/018/019的现状、证据、缺口、后续验证和责任阶段。不得关闭尚未实现的债务。保留POC-10 PARTIAL；正式AC07、V01–V19与S5证据分开。

### I08 汇总、核验与保护复查

对照声明版本/解析版本/当前环境/POC实测/目标选型（目标栏统一TBD），明确差异及风险。确认每项证据路径/行号或命令与退出码，缺失有原因和补验计划。复算保护集、索引、HEAD及工作树，验证新增输出仅限本任务目录。形成结论：PASS、CONDITIONAL_PASS或BLOCKED/FAIL。不得把未知版本或历史测试结果作为当前验证PASS。

## 6. 交付物与格式

输出至 `evidence/Phase11/11.1/`：

| 文件 | 必须内容 |
|---|---|
| `inventory-report.md` | I01–I08结论；环境、源码、依赖、运行时对象、前端、许可和债务；来源及差异 |
| `technology-inventory.json` | 结构化版本/依赖清单；每条声明、实际解析、当前环境、历史POC、证据、状态；目标版本TBD |
| `verification-result.json` | 固定SHA、执行时间、I01–I08状态、命令/退出码、发现、未验证项、D1–D10映射、证据文件摘要 |
| `protected-workspace-check.md` | 前后HEAD、index、工作树、保护范围文件数/字节数/聚合SHA256及差异 |
| `logs/`（按需） | 脱敏后的effective-POM、dependency-tree、JAR资源/反编译、环境探测、静态清单；原始失败也需保留脱敏证据 |

版本记录最小结构示例（示例值不是实际核验）：

```json
{
  "component": "spring-ai-alibaba-graph-core",
  "declared_version": "1.1.2.2",
  "resolved_version": null,
  "current_runtime_version": null,
  "poc_observed_version": null,
  "target_version": "TBD",
  "status": "NOT_VERIFIED",
  "evidence": ["data-agent-management/pom.xml"],
  "reason": "示例：依赖尚未解析",
  "next_validation": "I03/I04 或 11.3"
}
```

所有null/NOT_VERIFIED项必须有原因。JSON使用UTF-8，不含凭证；报告中引用路径优先相对工程根目录，必要时用 `${PROJECT_ROOT}`、`${MAVEN_LOCAL_REPOSITORY}`。对四份主交付物自检并在结果JSON中记录其余文件哈希（不要求自引用哈希）。

## 7. 11.1完成判据与后续移交

| 条件 | 判据 |
|---|---|
| 基线与保护 | 固定源码可追溯，未修改受保护文件，输出范围合规 |
| 版本盘点 | 声明、解析、当前安装、历史实测分层；所有关键组件有记录 |
| 缺口 | Graph JAR/DDL、ChatMemory、实际Maven仓库、ES、前端build、许可证/SBOM等有明确证据或补验计划 |
| 选型输入 | D1–D10及关键TD有现状/风险/后续问题；没有擅自决定升级、迁移或拆分 |
| 交付 | 四份主文件可读，JSON解析，证据可定位；不公开秘密 |

PASS表示盘点任务通过，不表示兼容性或产品验收通过。关键依赖无法实际解析等非阻断缺口，保留CONDITIONAL_PASS供评审；保护违规或固定源码无法核验则BLOCKED/FAIL。第11阶段最终退出仍需版本锁定、隔离空库实测、运行时DDL、兼容性、许可/SBOM、安全选型及验收矩阵。不得因本次盘点自动进入第12阶段。

完成后停止，提交四份主交付物及必要脱敏日志供评审。不要执行Git写操作。
