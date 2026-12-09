---
title: Gorson-DataAgent 数据版本与任务持久化设计
type: version-task-design
topic: 企业智能流水分析与现金流尽调
status: review-ready
created: '2026-12-09'
version: '2.1'
phase: '10.2.1'
tags:
- DataAgent
- 金融科技
- 架构设计
---

# Gorson-DataAgent 数据版本与任务持久化设计 V2.1

> 第09阶段 V2.1；保留原 D/S/A/R/C、事务与状态机，增加原 Graph 技术恢复的业务协调。

## 1. 四层版本与发布指针

沿用HLD的D/S/A/R/C。物理选择：不可变交易/分类版本 + 草稿和快照成员完整引用清单；不复制原文件。项目head单独一行，latest_snapshot_id和current_analysis_id独立。generation仅由新的分析目标推进，不由普通任务重试推进。A候选允许分批暂存，但任何读接口必须先验证A已COMPLETE及授权。

![ST-01 分析发布状态与旧版保留](diagrams/ST-01.svg)

[绘图源文件](diagrams/ST-01.dot) · [SVG](diagrams/ST-01.svg)

| 变更 | 持久化行为 |
|---|---|
| 分类人工修订 | 新版本、D成员替换、revision+1、审计；旧分类不变 |
| D核验 | 按revision和manifest哈希生成DQ run；旧核验结果不得复用到不同输入 |
| 发布S | 锁D及head，验证当前DQ与草稿一致，复制全部成员、账户覆盖、文件选择和互转，验证引用，S PUBLISHED，旧S SUPERSEDED仅状态变化，创建A和任务 |
| 规则变化 | 同S新A，固定已发布配置与计算器版本，generation+1 |
| A失败 | 旧current A不变，任务FAILED，候选部分结果不可读 |
| A迟到 | 只有当前合法lease才能完成A；若目标generation已更新，可保留COMPLETE历史A但不得更新指针 |
| 首次分析 | current A为空时显示未就绪，不返回D或部分A的正式指标 |

### 1.1 快照发布与一致性门禁

项目创建时同事务建立空head；同D/revision重复发布按唯一键返回已存在的S与目标任务，禁止重复推进generation。固定草稿revision，选择所有原始批次、账户版本及覆盖、交易版本、分类版本和关系；快照成员引用只能来自清单内已核验记录。核验 run的输入哈希须与待发布数据输入清单相同（复核意见单独固化）；S.dq_review_manifest记录具体复核记录ID与哈希，后续追加意见不改变旧S。WARNING有复核意见，BLOCKING未解决或技术ERROR拒绝。状态OPEN/IN_REVIEW/RESOLVED是核验事项生命周期，不与风险PENDING/CONFIRMED/DISMISSED混用。未确认分类以UNKNOWN统计，不因为候选为经营性而计入M011。V0.1默认GROSS，V0.2才在双方都在同一选定期间/账户范围内剔除已确认互转。

### 1.2 原子提交伪代码

以下为事务伪代码而非已执行SQL。统一锁顺序：项目head → D（如需）→ task（如需）→ A，任务领取事务只锁任务且不再获取head；所有写入侧遵循同序。授权重新读取由应用层实现，撤权与发布竞争须同步检查授权版本。

```text
BEGIN
  lock project_head by (tenant, project)
  lock draft by scope and expectedRevision
  assert authorized && project ACTIVE
  assert DQ completed and input hash matches D revision
  assert no blocking issue / error, warnings acknowledged
  insert S header and immutable manifest members
  assert all references inside S, compute manifest hash
  mark S PUBLISHED; supersede previous S
  increment targetGeneration
  insert A(BUILDING, S, targetGeneration, config/expected manifest)
  insert task(PENDING, A, targetGeneration, idempotency key)
  update latestSnapshot only
  append audit
COMMIT
```

10万成员复制仍可能造成较大事务；先用批量INSERT SELECT测试。若事务过长，后续改为预构建不可见候选清单 + 锁定revision/哈希后短事务发布，任何失败不暴露候选。

```text
BEGIN
  lock project_head; lock task; lock A
  assert authorization still valid, task RUNNING
  assert owner/token match and lease_until > db_now and !cancel_requested
  assert A input/config matches task; expected outputs complete
  assert all metric results OK/PARTIAL/NA, risk runs no ERROR
  assert evidence membership/version consistency
  mark A COMPLETE, task SUCCEEDED
  if head.target_generation == A.generation and
     head.latest_snapshot_id == A.snapshot_id:
       update current_analysis_id = A.id
  append event/audit
COMMIT
```

不允许在完整A写入后修改指标或证据；重试同A时仅在未完成状态按稳定键清理或替换暂存产物，必须验证fencing。

## 2. 任务持久化

![ST-02 持久化任务状态机](diagrams/ST-02.svg)

[绘图源文件](diagrams/ST-02.dot) · [SVG](diagrams/ST-02.svg)

| 机制 | 实现约束 |
|---|---|
| 幂等 | (tenant,project,type,idempotency_key) 唯一；请求哈希不同返回冲突；同键同参数返回原task |
| 领取 | 候选扫描后短事务CAS；PENDING到期或RUNNING租约过期可领取；attempt+1、token+1 |
| 续租 | 仅当前owner/token且租约未过期可续；DB时间为准 |
| 步骤提交 | 在事务内锁task、核验token/取消/授权；按step_key去重；同输入不同产物需显式冲突处理 |
| 重试 | 固定输入与规则版本，退避、maxAttempts；已完成任务不重新执行 |
| 取消 | 持久化标志，阻止后续提交；已完成副作用不假定可回滚 |
| 人工等待 | WAITING_REVIEW无运行租约；复核后重新授权并重领 |
| SSE | task_event按seq单调递增；订阅重授权，客户端去重；不凭eventId授权 |

示例领取SQL（参数占位供应用层绑定，需MySQL实测）：

```sql
UPDATE fin_task
SET status='RUNNING', lease_owner=:owner,
    lease_until=TIMESTAMPADD(SECOND,:lease_seconds,UTC_TIMESTAMP(6)),
    fencing_token=fencing_token+1, attempt=attempt+1
WHERE tenant_id=:tenant AND project_id=:project AND id=:task
  AND cancel_requested=0 AND attempt<max_attempts
  AND ((status='PENDING' AND next_run_at<=UTC_TIMESTAMP(6))
       OR (status='RUNNING' AND lease_until<=UTC_TIMESTAMP(6)));
```

应用检查更新行数为1再读取当前token，整个领取操作在同事务完成。超过重试上限的过期任务由回收器标记FAILED，并保留当前A。所有阶段的外部文件/模型请求在事务外执行，稳定对象键与对账处理外部成功但DB失败；不承诺外部调用exactly-once。

### 2.1 原 Graph 恢复与业务租约

![ST-04 恢复门禁](diagrams/ST-04.svg)

[绘图源](diagrams/ST-04.dot) · [SVG](diagrams/ST-04.svg)

`fin_task` 保存 conversation_id、graph_namespace、graph_thread_ref、checkpoint_ref、feedback_epoch。原 MysqlSaver 保存技术状态；任务恢复不靠 checkpoint 判定业务完成。每个C同一时间只允许一个非终态Agent任务：通过锁定C行检查PENDING/RUNNING/WAITING_REVIEW再登记；所有入口统一走该门禁，不能绕开原Graph API。锁顺序：项目head（需要时）→ D（需要时）→ C（需要时）→ task → A，任务领取仅锁task，之后不反向获取C/head。任务恢复/反馈在短事务消费唯一 epoch 与 pause ref、验证当前权限及版本并领取新 token；外部 Graph 恢复在事务外执行，失败/歧义不回退到“最新checkpoint”。续租和最终产物提交校验 token；无有效 token 的节点结果不进入正式报告或业务成功事件。

Checkpoint 与业务库不是同一事务资源。恢复点写入后若业务等待状态更新失败，必须对账；不确定恢复状态时保守终止旧task，记录原因，从固定A以新任务重跑。旧thread不与新task混用。重复反馈、取消、撤权、重启、过期、并发必须有回归；多实例方案验证前仅开放单实例金融Graph执行。原SSE保持交互事件，fin_task_event只保存可重放业务进度和已验证终态，不镜像原token流。

### 2.2 幂等、绑定与并发验收补充

业务唯一键 `(tenant_id, project_id, task_type, idempotency_key)` 与 Graph 绑定唯一键 `(graph_namespace, graph_thread_ref)` 职责不同。未绑定的不同任务允许两列同 NULL；半绑定拒绝；绑定后禁止两个 task 共享同一 namespace/thread。幂等键相同且 request_sha256 不同必须冲突。同 C 多入口创建任务必须统一锁定 C 并检查活跃任务；授权在创建、领取、恢复及提交时重新验证，锁与 token/epoch 不可互相替代。Graph threadName、技术 thread_id 与 request threadId 的映射在第11阶段核对真实依赖，不以猜测写上游DDL。

| 补充用例 | 预期 |
|---|---|
| V14 不同业务键、尚未绑定 Graph | 两个独立任务合法；同C活跃任务限制仍成立 |
| V15 相同非空 Graph namespace/thread | 仅一个绑定成功；另一任务失败或对账 |
| V16 一列 NULL、另一列非 NULL | CHECK 拒绝 |
| V17 同D/S同T插入第二记录版本 | 主键冲突；不同D/S允许 |
| V18 45表部署下写入实体引用 | 应用拒绝；对账非空计数须为0 |
| V19 版本类型错误或未发布配置 | 拒绝执行/发布，历史已固定结果不覆盖 |

V14–V19是 V2.1 技术验收补充，不新增产品功能编号，不替代原 V01–V13。

## 3. 业务状态与报告

![ST-03 报告修订与审批状态](diagrams/ST-03.svg)

[绘图源文件](diagrams/ST-03.dot) · [SVG](diagrams/ST-03.svg)

| 对象 | 状态约定 |
|---|---|
| 项目 | DRAFT / ACTIVE / ARCHIVED；归档后仅授权只读 |
| 文件 | UPLOADED / PARSING / PARSED / FAILED / SUPERSEDED |
| 批次 | PENDING / RUNNING / REVIEW_REQUIRED / READY / FAILED / CANCELLED |
| 草稿 | DRAFT / READY / PUBLISHED；后续编辑另建D |
| S | DRAFT / PUBLISHED / SUPERSEDED |
| A（新增物理枚举） | BUILDING / COMPLETE / FAILED / CANCELLED；是否current由head决定 |
| DQ事项 | OPEN / IN_REVIEW / RESOLVED；规则结果独立 |
| 分类复核 | PENDING / CONFIRMED / REJECTED |
| 风险复核 | PENDING / CONFIRMED / DISMISSED；追加意见 |
| 报告 | DRAFT / IN_REVIEW / REJECTED / APPROVED / PUBLISHED / SUPERSEDED |

V0.1报告仅DRAFT/导出；V0.2启用审批。07-06 RETURNED映射为REJECTED。报告编辑新增修订；审批状态更新不改正文。本人提交本人审批拒绝；若出现新版A，必须明确保留旧版理由或退回新修订。会话换版创建新分支；历史消息不重解释。

## 4. 回归场景与验收

| 编号 | 测试步骤 | 期望 |
|---|---|---|
| V01 | S1/A1完成后发布S2，A2失败 | latest=S2,current=A1 |
| V02 | S2后又发布S3；A2迟到 | A2不覆盖当前指针；A3成功才切换 |
| V03 | worker1租约过期，worker2领任务，worker1提交 | 旧token被拒绝 |
| V04 | 同幂等键同参数/不同参数 | 前者复用，后者冲突 |
| V05 | 分类修订时核验仍在运行 | 旧revision核验不得发布新D |
| V06 | 同S新指标版本重算 | 新generation和A，旧报告不变 |
| V07 | 撤权后旧会话/原件/投影查询 | 全部拒绝，缓存不可绕过 |
| V08 | 新A完成时报告正在审核 | 提示版本滞后，显式决定 |
| V09 | 首次分析失败 | current为空，未就绪 |
| V10 | 业务NA与技术ERROR | NA允许完整A；ERROR阻断 |
| V11 | 同C并发启动、重复反馈、旧epoch | 仅一个有效任务或恢复；其余拒绝 |
| V12 | checkpoint已写但业务状态未提交 | 对账或终止后新任务重跑，不伪成功 |
| V13 | 已取消或撤权后原SSE迟到 | 拒绝业务提交/输出，保留最小审计 |

07-04/08 AC07 模拟金额（元）：M001 12,860,000、M002 8,350,000、M003 4,510,000 均不变；M011 9,860,000 → 9,360,000；M013 2,560,000 → 2,060,000；M028 1,800,000 → 2,300,000（V0.2才正式交付）。该样本与第06原型展示数据、S5 POC 五行样本均不同，不能混用。S5 POC：M001 1,500,000、M002 400,000、M011 1,000,000、M012 400,000、M013 600,000、M028 500,000；只证明技术链路，不替代正式 AC07（含换版）。

## 参考基线

- PRD V1.0：F01–F12、AC01–AC12。
- Functional-Specification-V1.0：108项功能与版本交付边界。
- Interaction-Design-V1.0：工作区、版本联动与审批。
- Phase07：Transaction-Standard、Transaction-Classification、Data-Quality-Rules、Financial-Metrics、Risk-Rules、Due-Diligence-Report V1.0。
- System-Architecture-V2.1：ADR-01–08，第6、7、10、11、12节及 A01–A03 待决策项。

本文的类名、表名、索引、状态映射及物理实现为新设计，须评审后方可冻结；未进行真实系统或数据库验收。
