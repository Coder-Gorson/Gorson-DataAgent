---
title: 第10.1阶段 · Codex 分阶段实施指令 V1.0
type: poc-codex-tasks
topic: 企业智能流水分析平台
status: 待执行
created: '2026-12-06'
version: '1.0'
tags:
- DataAgent
- POC
- Graph
- Financial
---

# 第10.1阶段 · Codex 分阶段实施指令 V1.0

> 每次复制一个阶段的任务指令给 Codex。不要一次性执行 S1–S5。优先在 WSL 中同一工作区执行，前后端路径、端口和运行配置按本地源码确认。

## 0. 统一执行约束（每次任务均适用）

- 阅读同目录 `Gorson-DataAgent-POC-Plan-V1.0.md`、`Gorson-DataAgent-POC-Acceptance.md` 与 `fixtures/`；如源码工作区未含文档，由用户提供路径。以本地固定 SHA 为准，不能依据设计示例猜测方法、路由、事件字段。
- 本轮只验证原有 Graph 的扩展。不创建独立金融 Graph、独立 Runtime、独立前端或六个新 Maven 模块；不修改第09阶段 DDL，不升级 BOM，不新增自研物理外键。
- 保护用户现有工作：不覆盖未提交文件、不 reset/clean、不强推、不自动合并、不访问真实金融数据、不写入生产数据库。不执行任何未审查的初始化脚本；凭证和日志脱敏，模型只处理虚构数据。
- 运行命令必须记录实际退出码。测试未执行就写 NOT_RUN，依赖或环境阻塞写 BLOCKED；禁止伪造测试通过、用 mock 冒充真实模型或 UI 结果、跳过失败测试来制造绿灯。需要用户提供权限、模型或服务启动时停止并说明。
- 后续新建 Java 类优先采用 Lombok `@RequiredArgsConstructor` 和 final 字段注入（若上游已支持 Lombok）；纯领域计算类不需要 Spring 依赖。遵守上游现有风格。

## S1 · 仓库与环境预检（本次只执行这一阶段）

```text
你是 Gorson-DataAgent 项目的本地工程实施助手。现在只执行第10.1阶段 POC 的 S1：固定 DataAgent 源码基线与环境预检。先读取 docs/06-upstream/poc/ 下 POC 方案和验收标准（若在独立文档目录，请报告缺失并使用用户给出的路径）。
1. 检查当前工作目录、Git 根目录、remote、branch、HEAD SHA、git status、最近提交，确认是否已有 spring-ai-alibaba/DataAgent 的源码，以及本地是否已经 fork/改造。不要猜路径，不要覆盖现有工程。
2. 如果当前目录没有上游源码，先报告所在位置；仅在用户明确允许且目标目录不存在时 clone 官方仓库至独立目录。不要在已有项目内嵌套 clone。
3. 确认官方来源及本地实验基线，记录完整 commit SHA。若本地有改动或无法追溯上游，不擅自 stash、reset、clean、checkout；报告并停止分支写操作。若工作区干净且分支不存在、当前 HEAD 已经是用户认可的实验基线，则创建 poc/financial-node-integration；若分支已存在，先核查基线和差异，不能覆盖。
4. 检查 pom.xml、后端 POM、README、Quick Start、package.json、包管理器锁文件、Maven Wrapper、启动脚本及数据库脚本。记录路径与声明版本，不修改依赖。
5. 检查 java -version、Maven、Node、pnpm、Docker、MySQL 客户端/容器、端口占用；仅输出版本和可用性，不输出环境变量中的凭证。WSL 如存在代理问题，仅诊断，不修改系统全局代理。
6. 输出 S1 结果：仓库路径、官方 remote 证据、UPSTREAM_BASE_SHA（未知则写未知）、POC_BASE_SHA、分支及工作区状态、运行环境版本、缺失项、下一阶段所需配置。不得启动业务应用、导入数据库、改源码或执行 S2。
```

建议的只读命令（按本地环境调整）：

```bash
pwd
git rev-parse --show-toplevel
git remote -v
git status --short --branch
git rev-parse HEAD
git log -1 --format='%H %s'
java -version
mvn -version
node --version
pnpm --version
docker version
docker ps --format '{{.Names}} {{.Ports}}'
mysql --version
```

remote URL 如含凭证需脱敏。若已确认安全，可使用 `git switch -c poc/financial-node-integration`；分支命令不是无条件执行。官方仓库 URL 为 `https://github.com/spring-ai-alibaba/DataAgent.git`。不将公开 main 的当前 HEAD 与本地基线混为一谈。

## S2 · 原版构建、启动与 SQL 基线

```text
仅执行 S2。确认 S1 已通过，当前 POC 源码与记录的基线一致，无业务代码修改。阅读固定提交的 README、Quick Start、POM 和启动配置。
1. 通过现有 Wrapper 或可用 Maven 运行后端完整构建和适用测试，记录命令、退出码、Surefire 报告及失败项；生成 effective POM / dependency tree 至本地证据目录（不记录秘钥）。如上游已有测试失败，原样记录，不修改或静默跳过。
2. 检查并使用隔离的本地 MySQL 管理库，先阅读 schema.sql/data.sql 及 USE、DROP、TRUNCATE 等语句，禁止导入现有业务库。用独立 demo schema 初始化 fixtures/01-poc-transactions.sql；给被分析数据源只读权限，仅允许访问该 demo 表。不要用 root 作为分析账号。若需要用户授权、端口/凭证或现有数据库可能受影响，则停止相关步骤并报告。
3. 使用上游支持的模型配置，仅处理虚构数据；不得打印 token。根据实际配置决定是否需要 embedding；不要启动 Python Sandbox 或动态依赖。启动后端和原有前端，遵照锁文件安装依赖，不升级版本、不覆盖 lockfile。记录实际访问地址和启动日志。
4. 在原有 UI 配置测试 Agent/数据源、仅 SQL 模式（如存在），提出“查询 poc_transaction 表全部收入合计及支出合计（不需要 Python）”。预期 1500000.00 与 400000.00。保存真实计划、SQL、查询结果、SSE 终态、浏览器截图及 Agent 测试配置（脱敏）。如不便操作浏览器，可由用户完成并提交证据；UI 未验证不得标 PASS。
5. 保存原版证据及差异；不新增金融节点，不进入 S3。
```

候选命令，需先核查本地文件：

```bash
./mvnw -pl data-agent-management -am clean verify
./mvnw -pl data-agent-management help:effective-pom
./mvnw -pl data-agent-management dependency:tree
./mvnw -pl data-agent-management spring-boot:run
# 另一终端，在前端目录内，锁文件存在且支持时：
cd data-agent-frontend-nuxt
pnpm install --frozen-lockfile
pnpm dev
```

若无 wrapper，使用 `mvn`；以固定提交的包管理器与命令为准。实际端口冲突要报告，不杀掉其他服务。SQL fixture 须先建立或选择专用 `dataagent_poc_demo` 库，具体命令由本地权限决定；不自动修改现有 MySQL 账户。

## S3 · 源码逆向与最小修改方案

```text
仅执行 S3，保持业务代码未变。通过本地固定 SHA 全量定位 Graph 构建/编译与注册、Planner、计划 DTO/schema/校验与提示词、PlanExecutor 白名单和条件路由、SQL/Python 节点结果回写、ReportGenerator 输入、状态键及 reducer、checkpoint、GraphService SSE 转换、前端事件消费及上游测试。不要假定设计中的候选类名存在。
输出实际路径:行号、方法签名、调用链及最小差异方案；说明新步骤如何进入原 Plan、如何绑定可信上下文、如何校验 metricCodes，如何在既有 step result 结构中写回且只推进一次、如何从新节点回到原执行路由/报告。检查原有仅SQL模式与通用模式差异、普通 Agent 是否会看到新能力、前端是否需要小改。
列出拟修改文件及新增文件，说明每项变更原因、风险、可测试点。记录需要修改的原有核心类数量，不用行数虚构复用比例。若现有协议无法增量扩展或需要改写 Planner/Executor/Runtime 主要逻辑，明确证据并停止，提交评审。仅输出分析和方案，不写实现代码。
```

检索线索（仅当工具存在）：

```bash
rg -n 'class (GraphController|GraphServiceImpl|PlannerNode|PlanExecutorNode|ReportGeneratorNode|SqlExecuteNode)' data-agent-management
rg -n 'StateGraph|addNode|addEdge|addConditionalEdges|CheckpointSaver|SQL_GENERATE_NODE|REPORT_GENERATOR_NODE' data-agent-management
rg -n 'EventSource|event:complete|threadId|conversationId' data-agent-frontend-nuxt
```

S3 输出需附原 Graph 拓扑及拟扩展节点关系（可用 Mermaid 或 DOT 源码），并标明真实源码与候选改动的区别。

## S4 · 最小扩展与确定性测试

```text
仅执行 S4。以用户确认的 S3 最小变更方案为准，不重建原有 Graph/Planner。先实现纯 Java 金融计算器，输入 fixtures/transactions.csv 同源交易数据（可复制成测试资源并校验哈希）；使用 BigDecimal 按方向与确认分类计算 M001/M002/M011/M012/M013/M028，结果附证据交易 ID。expected.json 只作为测试断言，不得被生产计算代码读取。对空/无效输入、未知指标、未知字段、非法金额、变异交易与错误范围编写测试。
其次扩展原有计划协议与提示词，启用受服务端控制的实验能力；普通 Agent 默认不暴露新类型。新增 FinancialMetricNode（实际名称服从上游约定），通过原 PlanExecutor 白名单和路由执行；接入原状态键/step result 模型，保持步骤推进及 reducer 正确，错误时不重复执行、不输出伪成功。报告节点复用结构化结果，金额做确定性引用或校验。优先复用原 SSE 事件类型及 UI，确需修改才做最小兼容扩展。
使用原 Graph 装配进行受控集成测试：通过 stub/mock 模型产生真实计划协议输入并实际执行原 Planner 解析/Executor/Graph/Node/Report 链路，不能直接调用计算器冒充 Graph 通过。另测禁用 Agent、未知类型/参数、错误节点结果、SQL 分支兼容。执行后端构建和适用前端检查。所有测试记录实际命令、退出码、证据位置。
报告实际修改文件、原有类复用情况、测试结果、剩余风险及 git diff --stat/name-status。不得执行 S5 或合并/推送分支；如建议代码提交，使用 Conventional Commits，提交行为需遵守用户授权。
```

候选代码提交建议（不是要求自动提交）：`feat(poc): integrate financial metric step into DataAgent graph`。先审核 diff，仅暂存本阶段代码与测试，不使用无差别 `git add .`。

## S5 · 真实端到端、回归与决策评审

```text
仅执行 S5。以同一 POC 分支、相同 fixture 和隔离环境启动扩展后 DataAgent；记录 SHA、模型标识、启用配置（无秘钥）。使用原有前端真实发起三轮独立的金融问题，至少覆盖 M011/M012/M013，另外验证 M001/M002/M028。每轮保存原始计划脱敏摘要、路由节点、结构化计算结果、报告节点、SSE 事件、浏览器展示。检查每个金额与 expected.json 一致且证据确实来自 Java 服务，不是 LLM 猜测；记录所有失败轮次，不挑选成功案例。
在普通 Agent 重复 S2 相同 SQL 请求，验证仍走原 SQL 路由；检查原版与扩展后结果一致，禁用金融能力后金融步骤不可执行。执行混合 SQL+金融步骤及人工反馈/多轮兼容性 P1，无法验证明确标 NOT_RUN。测试不得查询真实表或开启未授权 Python 执行。
填报 POC-Acceptance 全部条目及 POC-Result 模板：PASS/FAIL/BLOCKED/NOT_RUN、命令退出码、证据路径、失败原因、实际变更与复用矩阵。提出 GO/CONDITIONAL/NO-GO/BLOCKED 建议，不代替用户冻结架构。不修改第08–10阶段正式文档，不合并、不推送。
```

## 6. 每次反馈给 ChatGPT 的固定格式

```text
阶段：S1/S2/S3/S4/S5
仓库路径：
基线 SHA / 当前 SHA：
分支 / 工作区状态：
实际执行命令及退出码：
通过项及证据路径：
失败/阻塞/未执行项：
修改文件及原因：
敏感信息已脱敏：是/否（否则先脱敏）
下一阶段前需要用户处理的事项：
```

用户只需转发上述摘要与必要错误日志、源码定位、截图。完整日志无需反复粘贴；必要时再提供具体文件。先验收当前步骤，再发下一条指令。
