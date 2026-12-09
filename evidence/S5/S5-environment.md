---
title: S5 真实模型与浏览器验收 — 环境基线
stage: S5
date: 2026-12-07
baseline_sha: 27e7baa85db868a7364a977031f8f705d5988f1c
workspace: D:\workspace\self_study\Gorson-DataAgent-poc
author: S5 execution agent
---

# S5 环境基线

## 1. 代码与工作区

| 项 | 值 |
| --- | --- |
| 官方基线 SHA | `27e7baa85db868a7364a977031f8f705d5988f1c` |
| POC 工程 | `D:\workspace\self_study\Gorson-DataAgent-poc` |
| 分支 | `poc/financial-node-integration`（基线 + S4/S4.9 全部补丁，未提交） |
| 正式工作区 | `D:\workspace\self_study\Gorson-DataAgent`（tracked 文件未改动；`evidence/` 为交付目录） |
| 后端产物 | `data-agent-management/target/spring-ai-alibaba-data-agent-management-1.0.0-SNAPSHOT.jar` |

## 2. 构建与运行时

| 组件 | 版本 / 路径 |
| --- | --- |
| JDK（WSL 构建） | OpenJDK 21.0.13.1（`/usr/lib/jvm/java-21-openjdk-amd64`） |
| Maven（WSL） | Apache Maven 3.9.15，`/mnt/d/apache-maven-3.9.15`，`settings-gorson.xml`，本地仓库 `/mnt/d/maven_repository_gorson` |
| JDK（Windows 运行后端） | `C:\Program Files\Java\jdk-21.0.11` |
| MySQL | WSL docker 容器 `mysql8`，`mysql:8.x`，端口 3306 |
| Redis | WSL docker 容器 `redis`，端口 6379 |
| Elasticsearch | WSL docker 容器 `es717`，端口 9200 |
| 后端端口 | 8065（金融能力启用实例） |
| 前端 | `data-agent-frontend-nuxt`（Nuxt 4.3.0 / Nitro 2.13.1 / Vite 7.3.1 / Vue 3.5.27），端口 3000，代理 `/api/**`、`/nl2sql/**` → `localhost:8065` |
| Node / pnpm | Node v24.15.0、pnpm 11.9.0（`D:\nodejs`） |
| 浏览器 | Microsoft Edge 158.0.4370.61（headless=new + CDP 9223） |

## 3. 数据库与账号

- 库：`dataagent_poc_mgmt`（管理库：模型配置、数据源、Checkpoint、会话）、`dataagent_poc_demo`（演示库：`poc_transaction`）。
- 应用账号（仅本机 POC，密码不入库文档）：
  - `s5_dataagent_app`：`dataagent_poc_mgmt` 全权限（`GRAPH_THREAD` / `GRAPH_CHECKPOINT` / 会话表）。
  - `s2_dataagent_ro`：`dataagent_poc_demo` 只读（数据源 3 授权账号，与 `financial-poc.allowed-jdbc-username` 一致）。
- 后端环境变量（启动命令见 `S5-test-results.md`）：`DATA_AGENT_DATASOURCE_URL`（mgmt 库）、`DATA_AGENT_DATASOURCE_USERNAME=s5_dataagent_app`、`DATA_AGENT_DATASOURCE_PASSWORD`、`SPRING_DATA_REDIS_PASSWORD`、`FINANCIAL_POC_ENABLED=true`。

## 4. 模型配置（`model_config`）

| id | 模型 | provider | 状态 |
| --- | --- | --- | --- |
| 2 | `BAAI/bge-m3` | siliconflow | active（embedding） |
| 4 | `deepseek-ai/DeepSeek-V3.2` | siliconflow | active（chat，本次 S5 使用） |
| 1/3 | `Qwen3.5-35B` / `deepseek-ai/DeepSeek-V4.1-Flash` | dashscope / siliconflow | inactive |

API Key 存于管理库 `model_config`（本轮未输出、未写入任何文档）。

## 5. Fixture（`poc_transaction`，fixture `POC-202601-v1`）

| transaction_id | amount | direction | cash_flow_type | transaction_date |
| --- | --- | --- | --- | --- |
| T001 | 800000.00 | IN | OPERATING | 2026-01-05 |
| T002 | 200000.00 | IN | OPERATING | 2026-01-12 |
| T003 | 500000.00 | IN | FINANCING | 2026-01-18 |
| T004 | 300000.00 | OUT | OPERATING | 2026-01-22 |
| T005 | 100000.00 | OUT | OPERATING | 2026-01-28 |

固定范围：表 `poc_transaction`、账户 `POC_ACCOUNT_01`、期间 `2026-01`、口径 `GROSS`、币种 `CNY`、指标 M001/M002/M011/M012/M013/M028。

## 6. 金融授权配置（服务端 `application.yml`，环境变量可覆盖）

```yaml
financial-poc:
  enabled: ${FINANCIAL_POC_ENABLED:false}
  allowed-agents: [5]
  allowed-datasource-ids: [3]
  allowed-jdbc-hosts: [127.0.0.1, localhost]
  allowed-jdbc-port: 3306
  allowed-jdbc-database: dataagent_poc_demo
  allowed-jdbc-username: s2_dataagent_ro
  table: poc_transaction
  account-id: POC_ACCOUNT_01
  period: 2026-01
  scope: GROSS
  currency: CNY
  fixture-id: POC-202601-v1
  metric-codes: [M001, M002, M011, M012, M013, M028]
```

## 7. 验收环境结论

- 环境与 S2/S4 一致，未升级依赖、未新增中间件、未改动正式 dev 工作区。
- S5 回归 build 使用 POC 工程全量 `mvn clean verify`（见 `S5-test-results.md`）。
