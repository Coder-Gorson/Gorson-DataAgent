# S2 原版基线记录 · 2026-12-06

官方提交为 27e7baa85db868a7364a977031f8f705d5988f1c。主工作区 dev 的 HEAD 为 68494f10e59d6169167e564568b122fc24156079。使用独立源码副本和新建的隔离库。现有容器均保留。

## S2 最终验收

2026-12-06 在官方提交 `27e7baa85db868a7364a977031f8f705d5988f1c` 上完成 S2。POC-01 和 POC-02 均为 **PASS**。Windows 构建失败及模型额度不足记录作为历史证据保留。

| 验收项 | 实测结果 |
|---|---|
| POC-01 原版构建启动 | WSL2 原生检出和挂载盘复核的完整 Maven verify 均退出 0，各运行 1,712 项测试并通过 JaCoCo 门禁。Windows 原始构建有 6 项断言失败。前后端在 Windows 回环地址 8065 和 3000 启动。 |
| 模型与数据源 | 硅基流动 Chat `deepseek-ai/DeepSeek-V3.2` 和 Embedding `BAAI/bge-m3` 原版连接测试均通过。Agent 5、数据源 3、唯一选表 `poc_transaction`，Schema 初始化成功。 |
| POC-02 真实 SQL 问答 | Edge 在原版数据问答页选择「仅NL2SQL」「显示SQL结果」，提交“查询 poc_transaction 表全部收入合计及支出合计（不需要 Python）。” 运行命令 `node target/s2-27e7baa/run-ui.cjs` 退出 0。 |
| 计划与执行 | PlannerNode 的实际计划包含一个 SQL_GENERATE_NODE 步骤。首次输出混入示例说明，被 Druid SQL 解析拒绝；原有工作流在同一线程内自动重生成。第二次 SQL 成功，未手工修改 SQL。 |
| 数据与终态 | 5 笔样本。数据库基线、SqlExecuteNode 结果集和 UI 表格的收入与支出分别为 1500000.00、400000.00。浏览器收到 445 个查询流事件，第 444 个为 RESULT_SET，最后一个为 complete。 |
| 已观察的展示问题 | 首次失败输出中的示例提到订单日期，实际 Planner 指令和最终执行的 SQL 均针对样本表全量收支。 |

[浏览器截图](ui-GQvKVw/result.png) · [实际计划](ui-GQvKVw/plan.json) · [SSE 记录](ui-GQvKVw/sse.json) · [界面文字与两次 SQL](ui-GQvKVw/ui-text.txt) · [模型复测](model-recheck.json) · [元数据初始化](fixture-schema-init.json) · [数据库对照](mysql-init.txt)

## 构建与运行

| 实际操作 | 退出状态与结果 |
|---|---|
| Windows JDK 21.0.11，mvn -B -ntp -U -Dmaven.repo.local=D:/maven_repository_gorson -pl data-agent-management -am clean verify | 1。1,712 项中 6 项断言失败，详见 windows-verify.txt。首次沙箱内解析依赖也返回 1。 |
| WSL 原生 Git 克隆，在固定 SHA 使用 JDK 21.0.13.1 和 Maven 3.9.15，mvn -B -ntp -s /mnt/d/apache-maven-3.9.15/conf/settings-gorson.xml -Dmaven.repo.local=/mnt/d/maven_repository_gorson -pl data-agent-management -am clean verify | 0。1,712 项全部通过，JaCoCo 门禁通过，构建结束 Git 状态为空。挂载盘源码副本在 WSL 运行相同目标也为 0。 |
| WSL 构建准备中的失败尝试 | 参数跨 shell 被拆分、临时归档目录缺 Git 元数据、临时 Git 克隆缺 Spotless 要求的 origin/main，分别返回 1。补齐构建上下文后完整重跑。 |
| mvn -pl data-agent-management help:effective-pom 和 dependency:tree | 离线尝试各 1，允许解析插件后各 0。报告已附。 |
| pnpm install --frozen-lockfile | 沙箱存储链接失败，退出 -4048。使用同一锁文件在主机重试退出 0。pnpm 11.9.0。 |
| mvn -pl data-agent-management spring-boot:run 和 pnpm dev --host 127.0.0.1 --port 3000 | 两个常驻进程已启动，以 HTTP 和启动日志核实。后端 8065，前端 3000。前置启动曾因离线插件、checkpoint 建表、外键和索引权限失败。 |
| 归档版源码核对 | Windows Git 的自动行尾转换影响 712 个文件，其余 23 个逐字节一致，无其他跟踪文件差异。WSL 原生克隆检出同一 SHA。 |

## 现有中间件

mysql8、spring-ai-redis 的容器健康状态均为 healthy。MySQL 8.0.46 的账号登录和实际 SELECT 已验证。Redis 未认证 PING 返回 NOAUTH。Elasticsearch 7.17.20 单节点报告 yellow，11 个活动主分片，3 个未分配分片，插件 analysis-ik 为 7.17.20。Windows 回环到 3306、6379、9200 的 TCP 握手均成功。Windows 回环的 ES HTTP 版本查询成功。hostname -I 首地址的直连探测均失败，本次应用走回环。上游客户端 8.18.0，未启用 Elasticsearch profile，向量存储采用原版默认 simple/local。

## 原版数据库及 UI

新建 dataagent_poc_mgmt 与 dataagent_poc_demo。管理账号仅在专用管理库持有 SELECT、INSERT、UPDATE、DELETE、CREATE、REFERENCES、INDEX。最后三项供原版 MySQL checkpoint 表使用。分析账号仅对 dataagent_poc_demo.poc_transaction 有 SELECT。应用的自动 SQL 初始化关闭。fixture 数据库实测 5 行，收入 1500000.00，支出 400000.00。

通过原版页面对应的本机 API 配置 Agent 5 与数据源 3，连接成功，可见及已选表均仅 poc_transaction。模型配置页面 HTTP 200，前端代理和后端直接查询的就绪结果一致。首次预检时 Chat 和 Embedding 均未激活。此时真实 UI 问答为 NOT_RUN，后续验证结果见本报告的 S2 最终验收。

原始构建日志、Windows Surefire 报告和 WSL 原生 Surefire 报告分别保留在工作区 target/s2-27e7baa/evidence/、target/s2-27e7baa/source/data-agent-management/target/surefire-reports/ 和 target/s2-27e7baa/evidence/surefire-linux-lf/。本目录保留精选证据，根目录 Maven clean 会清理 target 中的临时副本、运行环境和本机加密凭据。

