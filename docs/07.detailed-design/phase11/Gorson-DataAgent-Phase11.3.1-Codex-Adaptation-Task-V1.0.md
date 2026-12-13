---
title: Gorson-DataAgent 第11.3.1阶段 C适配与门禁补验任务书
type: task
topic: phase11
status: PROPOSED
created: 2026-12-11
version: '1.0'
tags: [DataAgent, SpringAI, Migration, TechnicalValidation]
---
# 第11.3.1阶段 C适配与门禁补验任务书 V1.0

## 1. 授权、目标及禁止事项

用户明确发送执行指令后，才开始限额内C语义适配实验。本轮不锁定生产版本，不执行B/D，不改变业务架构。固定dev `e7ffa0ab2851cfa273dca4e65de5769f2cc066af`，POC `poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`。C仍为JDK21 / Boot4.1.3 / AI2.0.3 / Alibaba2.0.3.0；依赖收敛变更按官方兼容约束取证，非授权任意升级。MySQL8.4.13 / 独立Flyway12.4.0为已测候选。先读11.3原任务书及本次Review，既有11.3原始报告不可改。

本轮允许在全新实验副本内下载可信依赖、修改适配代码/配置、运行测试和实验容器/数据库、安装隔离扫描工具。禁止正式工程及POC工程写入、Git写操作、外部真实模型请求、真实业务数据、修改既有容器/数据库、重新使用敏感凭证、全局关闭校验、删除原测试或改断言制造PASS。正式工程内仅新增 `evidence/Phase11/11.3.1/`；任务书由用户预先放入原目录。保持全部11.3 evidence与原实验失败状态。新RUN_ID，同级lab新子目录；旧C复制后校验来源或重新从固定dev导出重现POM改动。不要覆盖旧RUN。

## 2. S01 隔离与证据复查

固定所有Git命令在同一工具链与换行配置，记录HEAD/index逻辑条目、staged/unstaged diff、实际文件SHA256；记录正式工程全部受保护文件（含ignored历史evidence/参考资料）及冻结POC实际工作区前后清单，排除.git/再生构建目录和本次输出，列排除规则与解释IDE自动变化。保存容器ID、镜像digest、卷/网、启动时间；只新建标记明确的回环实验资源。确认不暴露凭证（临时密码通过受控注入，不写可分享脚本/日志），不复用原实验账号。旧证据先验hash比对。按11.3缺失清单补归档可取得的原POM和真实API探针；找不到注明NOT_VERIFIED，禁止补造历史。

## 3. S02 C框架适配：先设计后实现

先读实际C依赖JAR API、官方对应版本迁移说明、固定源码及现有测试。输出逐项旧→新契约/影响/测试方案与估算，预计累计生产源码超过20文件或500行（相对固定dev增删总计，POM/配置/测试独立统计）则STOP，提交方案、成本与选择，不自行放宽。即使在限额内，也禁止重写Planner/Executor/Report/SSE、替换Agent框架或改变业务接口/安全语义。以下候选思路须以真实API验证为准，不假设报告中的方法签名正确。

| 适配面 | 关键任务 | 可执行验收 |
|---|---|---|
| DynamicModelFactory | 旧OpenAiApi迁移目标SDK；Chat和Embedding双路径；动态model/base URL、API key、同步/流式、超时、代理及代理认证、重试、模型配置更新；不关闭TLS校验、不泄露key | 本地OpenAI兼容HTTP fixture验证请求路径/header/body、模型参数、embedding维度、SSE分块、超时/代理、401/429/5xx、配置切换；真实SDK路径，不用mock工厂代替 |
| MetadataAwareSimpleVectorStore | 迁移旧converter/过滤实现，保留findByFilter及筛选后ID删除语义；核对所有调用方，不因升级去掉metadata过滤 | 双租户/项目夹具；精确匹配、组合条件、缺失/错误字段、空过滤、limit、分页/删除；非法/不支持条件fail closed，不误删另一租户；结果与A对照 |
| DataAgentConfiguration | 迁移RestClientCustomizer等Boot包及HTTP配置；按实际目标API构造resolver，保留静态与Bean工具发现/优先级、MCP server tool排除及重复名策略；Graph初始化模式可配置 | Spring容器实际注入；工具名解析/调用/冲突/未知、MCP关闭负例；连接/读超时实际生效；非DDL运行配置验证 |
| 依赖收敛 | Effective POM + verbose tree + runtime classpath；查Netty native/handler、Jackson2/3序列化边界、MyBatis starter、MCP、ES8.18实际解析和BOM、测试插件 | 版本/制品/来源/SHA与依赖理由；无关键NoSuchMethodError/ClassNotFoundException，重复包扫描及针对性运行回归；不得仅凭0 conflict放行 |

逐次保留完整错误日志和diff，先main compile（release21/class major65）再test compile及现有测试、必要集成verify（明确外部依赖跳过；静态校验不能永久关闭）。记录真实失败数、跳过、命令、退出码；初次8个唯一诊断位置不代表全量。若编译/装配失败或超限，停止依赖C的任务，保留独立验证，报告BLOCKED，不自行转B。

## 4. S03 真实应用与业务路径门禁

启动真实DataAgent，使用合成数据及本地确定性模型/HTTP fixture，核心Graph、数据库、Planner/Executor/Report/SSE不mock。A对照保留11.3 1712 Surefire通过记录，补必要启动/同一输入对照，不重复全量A测试。检查16节点/37边和状态契约，普通SQL路径、结构化计划、失败传播、SSE增量/完成/取消/重连；工具与MCP/沙箱关闭门禁。另行导出冻结POC，仅在实验探针验证金融扩展契约及六指标T001–T005（M001 1500000、M002 400000、M011 1000000、M012 400000、M013 600000、M028 500000，先核对fixture原件）；不得把POC代码合并dev、不能声称历史S5全量新跑。无法验证明确阻断/风险，不用微型demo替代真实平台。

## 5. S04 数据库迁移和运行权限补验

复用11.3金融DDL拆分与24权限断言成果，不重做已通过的单纯计数；对最终C新库用固定上游13表/145列/10FK、真实目标JAR的Graph/ChatMemory三表（若实际不同则重新统计）、45金融表分期初始化及6表增量，history单独计数（如13+3+45=61，V0.2=67）。新增基础运行DDL迁移脚本，不把基础设施迁移号绑定产品V0.3；新库直接创建目标结构。Flyway独立执行器实际驱动9.3.0是已有探针，不冒充C 26.10.0；记录目标驱动与迁移执行器最终组合、许可、digest。逐表DDL核验；完整执行DB02–DB06（复跑/validate/checksum负例；04全120和03全138审计语法与合法/孤儿夹具；PK/UK/CHECK真实负例；45→51保数据；失败恢复），仅废弃实验库测试失败。按原任务书验证。

迁移账号、运行账号、投影账号分离；禁止schema级DML覆盖history，运行表授权细化到实际用途，投影读隔离授权不等于租户行隔离。真实C进程使用非DDL账号启动及必要读写，Graph CREATE_NONE、ChatMemory initialize-schema=never（核对实际配置和SQL），禁上游重复初始化；缺表/错误结构负例明确失败不自动建表。迁移/应用权限负例含GRANT和history删除。若必须DDL则BLOCKED，禁止临时全权后称成功。合成凭证注入并脱敏；不连接旧业务库。

## 6. S05 持久化恢复、并发与授权补验

保留11.3 JAR探针作为已通过的子项，不冒充完整Graph应用。真实服务暂停→停进程→同库重启→恢复完成，记录两进程PID和checkpoint、反馈一次有效，重复/过期拒绝；采用业务绑定(C/task/tenant/project/A)与不复用的逻辑ID，校验实际逻辑thread_name→物理UUID映射，旧线程不可越权恢复。实验封装需验证租户B/不同项目持有真实ID仍无法访问/恢复/反馈/取消；未绑定和撤销拒绝。并发同名首建用屏障及独立连接/实例，记录唯一键冲突/幂等重试；同C非终态任务争用与feedback CAS/epoch只有一个有效推进；未实现正式业务门禁不得称TD关闭。1.x同名二次释放对照若未测须补测或记录不影响C的历史风险。ChatMemory同秒排序反复/重启、同会话并发saveAll、不同会话隔离与回滚；业务记录独立保存，不以memory作为事实源。若无法做真实进程/隔离关键路径，P0不通过。

## 7. S06 ES及前端缺口

复用独立ES8.19.0已取得的探针证据；记录实际目标客户端和支持组合，用真实Spring AI VectorStore/DataAgent检索路径、本地固定向量（记录维度）、跨租户metadata过滤、错误维度负例、topK、删改、重启持久化。IK仅在确需时按可信版本验证；7.17旧数据仅评估迁移需求、不动旧实例，合成数据可重建需说明；未验证明确PARTIAL。前端记录lockfile实际安装前后SHA，明确执行`pnpm install --frozen-lockfile`及退出码，`pnpm test:unit`、`pnpm build`、preview真实进程、同源代理和SSE增量/完成/重连/取消、错误/XSS负例。无C实例时仅独立mock契约，不把它冒充真实联调。保留旧成功build的证据，不覆盖。

## 8. S07 供应链门禁（P0）

对A基线及本轮最终可运行C，使用可信隔离工具生成CycloneDX/SPDX SBOM（Maven resolved runtime/test/build、前端lockfile、镜像分别明确范围）；与实际依赖/锁定清单对账。记录工具版本、来源、扫描时点/漏洞库更新时间/失败、CVE/GHSA版本适用性、可达性与补救，许可证逐项/等价组与NOTICE义务，Flyway edition和第三方许可证。未知不视为无漏洞；高危可达问题未处理、数据源不可用或缺SBOM/许可证评审不能锁定生产版本。不得为扫描绿灯擅自升降主框架；例外由人工评审。安全清单与实验文件凭证扫描，仅输出脱敏证据。

## 9. S08 退出门禁、交付与停止

| 组别 | 退出要求 |
|---|---|
| G1 保护 | 正式、POC实际文件与历史evidence无未解释差异，Git逻辑指纹不变，现有资源不操作 |
| G2 C平台 | S02/S03真实平台编译、关键测试、实际启动与工作流回归；限额内且无未解释核心兼容问题 |
| G3 DB权限 | S04原任务DB01–06及真实非DDL进程验证；目标依赖运行DDL来源清楚 |
| G4 持久化 | S05真实应用重启恢复及关键授权、并发门禁；未完成不能标PASS |
| G5 供应链 | S07实际扫描/SBOM/许可评审，未知/例外显式登记 |
| P1 | S06部分通过可提交评审，未验证能力不得启用或宣称支持 |

输出至 `evidence/Phase11/11.3.1/`：`adaptation-report.md`、`platform-migration-assessment.md`、`candidate-version-matrix.json`、`verification-result.json`、`protected-workspace-check.md`、`migration-diff.patch`（脱敏、基线/目标SHA说明）、`manifest.sha256`（除自身外全覆盖）、`logs/`、`experiments/`（最小可复现POM/配置、测试和脚本、SBOM及扫描报告）。至少列出S01–S08状态、原V11-01–08的增量覆盖、实际版本、失败与未验证、限额统计、证据路径和责任阶段。只发送脱敏副本；原始完整证据本地保留。核验前后清单并停止。不得进入11.4，不提交代码，不移动标签，不创建新的正式技术版本。若C再次BLOCKED，输出真实累计适配成本和后续B/独立迁移建议，等待人工裁决。
