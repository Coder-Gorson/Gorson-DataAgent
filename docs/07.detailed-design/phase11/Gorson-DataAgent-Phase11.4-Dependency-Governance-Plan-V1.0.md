---
title: 第11.4阶段依赖治理及供应链规划
type: engineering-plan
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

# 第11.4阶段依赖治理及供应链规划 V1.0

## 1. 当前阻断及处置原则

G5 = FAIL。467个运行JAR，466条有GAV、462种不同GAV；146条scope被写为classifier、463个唯一bom-ref、5个平台Netty QUIC JAR共用bom-ref；依赖图不完整。71条扫描ID（10 CRITICAL、32 HIGH、28 MODERATE、1 LOW），不是71个已确认独立可利用漏洞；无逐构件完整查询/响应，覆盖率不能确认。许可241已分类、226 UNKNOWN；已分类不等于合规。前端/镜像尚未扫。依据S07/S09/S10/S11。风险登记不等于关闭。

## 2. 第17基础工程治理顺序

| 序号 | 行动 | 验收产物 | 门禁 |
|---|---|---|---|
| SC01 | 固定C实验与正式源码起点；建立隔离研发构建环境 | 原补丁SHA、实际POM、解析依赖、工具链、制品关联 | 禁止直接发布实验JAR |
| SC02 | 修正真实GAV/type/classifier/scope，提取pom.properties/解析树/哈希；核对嵌套JAR和平台包 | 运行/测试/构建依赖分层，唯一bom-ref，完整依赖边；CycloneDX schema验证 | 未识别构件保留UNKNOWN，不从文件名猜groupId |
| SC03 | 建立使用路径及可达性清单，按V0.1业务范围裁剪不使用能力 | 直接/传递依赖树、裁剪前后差异、启动/反射/自动配置回归 | 不能仅通过关闭开关证明漏洞不可达 |
| SC04 | 逐项审查漏洞版本范围/别名/可达性；按BOM对齐或最小升级/替换 | 完整查询/响应、时点、失败清单、处置/回归记录 | 适用CRITICAL/HIGH必须治理；不能以自定义严重度降级 |
| SC05 | 核实许可证表达式、双许可选择、例外及分发义务 | SPDX表达式或LicenseRef、原文来源、NOTICE与分发义务清单 | UNKNOWN拟分发组件须裁定或排除；不默认Apache-2.0 |
| SC06 | 解决ES transport缺类及测试失败；恢复质量门禁 | 实际verify成功、测试报告、覆盖率/格式结果 | 基础工程未通过不进入正式金融功能实现 |
| SC07 | 前端frozen lockfile、镜像digest及OS包扫描，最终产物重建SBOM | 后端/前端/镜像独立覆盖率与制品SHA | 生产发布前G5通过；未扫描不计覆盖 |

## 3. 优先依赖治理工作包

| 工作包 | 已观察问题 | 处理要求 | 回归范围 |
|---|---|---|---|
| DEP-01 | Spring AI ES store2.0.3 / Elastic8.18 transport缺Rest5Client | 检查目标POM、依赖路径和实际class；按受支持组合对齐，禁止只升级Mockito | ES相关8个测试、应用检索/过滤/删除 |
| DEP-02 | 多种数据库驱动（PostgreSQL、Dameng、Hive等） | 按V0.1仅MySQL业务需求评估排除；确认上游数据源插件/API仍能安全失败 | MySQL数据源、动态驱动发现、禁用能力 |
| DEP-03 | Jackson 1/2/3及native Netty多平台包 | 定位序列化使用路径、BOM与真实classifier；排除须验证 | Graph恢复、JSON、HTTP/SSE、工具 |
| DEP-04 | POI 4.1.2/5.5.1混用、Tika多解析模块 | 显式声明Excel/CSV所需库，收敛；V0.2/0.3组件按需保留 | 恶意文档、公式/编码/大文件/异常清理 |
| DEP-05 | MCP、Sandbox、Milvus、DashScope等非V0.1必需路径 | 依赖与外部入口分开治理；按使用证据裁剪或限定profile | 模型、工具、启动/禁用负例 |
| DEP-06 | 测试工具与运行包可见Mockito/ByteBuddy | 核查scope；测试库不得无理由进入发布运行包 | 编译、全量测试、打包清单 |
| DEP-07 | 前端及镜像未扫 | 精确lockfile、npm解析、镜像digest、OS包；检查实际分发范围 | 生产构建、SSR、浏览器SSE及安全扫描 |

## 4. 漏洞处置登记契约

本包 `supply-chain-risk-register.json` 保留71条原始ID、报告严重度及别名；affected_gav=null、applicability=NOT_VERIFIED，不伪造映射、不承诺修复版本。第17对每个ID补充实际构件/PURL/SHA、影响版本范围、依赖路径、使用及部署场景、处置决策、修复版本、复扫证据、负责人和批准记录；去重保留别名关联。第18复核最终制品，例外须具备独立批准、到期及补救计划；适用且未处置的高危不得发布。扫描失败、未覆盖、无命中单列。许可证应逐构件核实原始文本而非只检查MANIFEST。

## 5. 构建质量与测试治理

S08实际1713测试：1693通过、11失败、9错误；9错误包含8个ES缺类和1个工具探针。模型工厂9失败、SQL节点2失败；不接受“断言漂移”直接豁免。Checkstyle 0违规，Spotless跳过、Failsafe未执行、JaCoCo只有exec未验覆盖率。第17使用最终目标BOM修复后实际执行完整verify并保存Surefire/Failsafe、Checkstyle/Spotless/JaCoCo及退出码；原检查阈值不得降低。若插件不兼容，先提出等价检查ADR再实施。内部ToolCallback测试必须保存实际发现、参数、执行与返回；不以MCP发现替代调用。实验500行预算耗尽，后续走正式变更评审，不再增加11.3.x。

## 6. 生产发布判定

仅当实际发布包/lockfile/镜像构件身份准确、覆盖明确、许可义务满足、适用风险处置且全量回归/安全验收完成，才可批准生产锁定与发布。未经治理的C实验仅可在隔离本地用合成数据，不允许真实数据、真实凭证或公开部署。
