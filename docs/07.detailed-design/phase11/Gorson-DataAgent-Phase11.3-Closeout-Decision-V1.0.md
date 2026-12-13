---
title: Gorson-DataAgent 第11阶段专项验证收尾裁决
type: review
topic: 技术选型与研发基线
status: reviewed
created: 2026-12-13
version: '1.0'
tags: [DataAgent, SpringAI, 技术选型, 供应链]
---
# Gorson-DataAgent 第11阶段专项验证收尾裁决 V1.0

## 1. 结论与边界

实验阶段结束：`PARTIAL`。方案 C 平台迁移可行性通过，推荐作为第11.4阶段的**有条件研发候选基线**；允许进入技术决策固化，不批准生产版本冻结、发布或接入真实金融数据。不再安排11.3.3或新的默认补验轮次。不实施 B/D。500行实验预算耗尽，后续实际修改走正式研发变更控制，不继承或重置实验额度。

证据范围：2026-12-13提交的 `11.3.2-closeout.zip`，以及此前11.3系列实验结论。对本 ZIP 实际解析及哈希复算，不重跑本地应用、不复扫 OSV、不读取实际运行 JAR、不修改仓库。原始证据保持不变；本文件作为评审勘误及阶段移交依据，不替代原始报告。

固定参考：dev `e7ffa0ab2851cfa273dca4e65de5769f2cc066af`；POC `poc-v1.0` → `8093bd6a518f3f96aa6ff77141f3345c7e2a344c`（依报告）；候选补丁 `6989f20f4949dc8c6ff286fe150e558d09d6b87e6166fa3a3a3238f17ffb9858`；运行 JAR 报告 SHA256 `fa45439b6be78c5e8388a323fa82545e80fd6233db5034bc7b037e7bfc3cd178`，未随包交付，不能独立验证二进制。

## 2. 独立核验与门禁

| 对象 | 评审结果 |
|---|---|
| ZIP | 38个文件（含manifest），CRC通过，37/37 SHA256一致 |
| JSON及引用 | 8个JSON可解析；26条门禁文件引用均存在，存在不等于充分 |
| 保护清单 | 1394行正式工程前后清单逐字节相同；历史K01原始清单不可恢复 |
| 补丁 | 7文件，生产Java 3文件 +378/-122 = 500；POM 2、测试2；累计零余量 |
| G1 工程保护 | PASS_WITH_NOTES（本轮保护通过，历史K01保持NOT_VERIFIED；git write-tree可能写对象，不等同于修改分支/索引内容） |
| G2 平台测试与质量 | PARTIAL（真实编译及启动通过，verify失败） |
| G3 迁移与权限 | PARTIAL（分期建表、重复校验及专用账号通过，完整逻辑审计、约束负例、失败恢复缺口） |
| G4 持久化与隔离 | PARTIAL（同线程恢复沿用既有证据；并发失败，业务租户授权未证明） |
| G5 供应链 | FAIL（71条漏洞ID记录，坐标和许可仍有缺陷，发布阻断） |
| P1-ES | 独立客户端探针PASS；应用集成PARTIAL |
| P1-前端 | frozen生产构建PASS；浏览器端到端、依赖安全未通过验收 |

## 3. 重点勘误及处置决策

### 3.1 G2：不得把9个错误归结为JDK21不兼容

`logs/50b-mvn-verify.log`：1713 tests，11 failures、9 errors、0 skipped，BUILD FAILURE；1693通过。模型工厂9项断言失败，SQL节点2项断言失败。9 errors为ES相关8项及ToolCallback探针1项。实际异常链含 `NoClassDefFoundError: co/elastic/clients/transport/rest5_client/low_level/Rest5Client` 及ClassNotFoundException。首先排查 Spring AI ES store、Elastic Java client 和transport依赖组合；不能仅升级 Mockito/Byte Buddy 或跳过测试。当前JAR清单是ES client 8.18.0，而报告对独立探针的client版本有8.19表述，须区分实际包与探针。

探针最后一版补丁包含wrapper JSON修复，但`62-test-triage.log`末尾仍是nl2SqlRequest为空、BUILD FAILURE。单独成功日志未归档，不将探针PASS升级为完整证据。该测试使用模拟Mapper/GraphService，不能证明完整MCP网络或真实Graph内工具执行。默认 `/v1` 路径、自定义路径、代理与图表流式输出属于产品兼容风险，不能因断言漂移就认定非缺陷。Spotless日志显示skipped，Checkstyle零违规，JaCoCo无HTML；完整verify未绿，Failsafe未执行。报告§3.4的“剩余30行”、JSON total_files=6及manifest中旧逐文件统计保留为勘误，实际预算零余量。

### 3.2 G3：区分120个SQL检查与138条逻辑引用

V0.1 45金融表+13管理表+3运行表=61；V0.2 51+13+3=67；另计Flyway历史表为62/68。`95-k05-db04.log`为V0.1的118条逻辑引用加2条实体为空检查，不能算成120/138；V0.2全量仍有20条引用未覆盖。零违规不代表测试已覆盖非空样本、反例、checksum篡改或迁移中途失败恢复。专用迁移账号12/12权限通过及checksum正常复跑作为已验证子项保留。

### 3.3 G4：会话窗口不是完整聊天历史

`98-k06-chatmemory.txt`和`98-k06b-sweep.txt`证明并发死锁（8线程160次尝试，153成功、7异常）。但最终20条与窗口上限一致，不能仅凭20/160推导丢失140条本应保留的消息；应以大于写入量的窗口和唯一消息ID验证丢更新，以正常窗口验证正确保留集及顺序。不同conversation可见性不等于租户/项目授权隔离。保留并发FAIL，不修改第三方DDL。采用会话级完整读改写保护（所有写入入口）、独立业务请求幂等、有限事务重试、业务聊天历史独立持久化；单实例先行，多实例必须具备共享所有权与fencing后开放。

### 3.4 G5：真实风险已发现，构件清单仍需规范化

`osv-details.json`内71条ID，CRITICAL 10/HIGH 32/MODERATE 28/LOW 1。是实验扫描命中记录，不是已经验证的71个独立可利用漏洞；没有完整逐构件查询及批响应，不能确认460/462或462/462的扫描覆盖。按漏洞适用版本、别名归并、可达性和部署场景逐项核实；严重度不得靠自定义降级消除。

实际运行清单467 JAR，466条有GAV、462种不同GAV，1条未解析（jarmode-tools）。146条将compile/runtime误写成classifier，5个Netty QUIC平台JAR却共用同一bom-ref（467组件仅463个唯一bom-ref），所谓4个非Maven构件不能由差值推出。SBOM仅一条根依赖记录，不是完整传递依赖图。须保留真实classifier、scope独立字段、唯一bom-ref、完整依赖边、哈希，并重新生成及校验CycloneDX。按正确坐标保存查询/响应/覆盖率及控制组。

许可证实际清单241可判、226 UNKNOWN；旧vulnerability-summary.json仍为206 UNKNOWN。已知分类也不能直接视为合规裁定：例如jakarta.annotation-api的EPL 2.0/GPL with classpath exception、javax.servlet.jsp-api的CDDL/GPL带例外、JNA的LGPL-or-later/Apache候选被简化为单许可证。需核实许可表达式、双许可选择、例外及NOTICE义务。UNKNOWN不等于违规，但对拟分发产物须裁定或排除。前端lockfile、镜像未扫描，安全状态未知。

参考：Spring AI 2.0 Chat Memory 文档 https://docs.spring.io/spring-ai/reference/2.0/api/chat-memory.html；Maven PURL classifier规范 https://github.com/package-url/purl-spec/blob/main/docs/types/definitions/maven-definition.md 。本轮不提供未经验证的具体依赖升级版本。

## 4. 技术路线与责任移交

| ID | 约束/责任 | 执行阶段 | 门禁 |
|---|---|---|---|
| TR-01 | C候选版本与原补丁冻结为实验参考，确定JDK21、MySQL8.4、Flyway、45→51分期、Graph/JDBC持久化原则 | 11.4/11.5 | 研发候选基线可确定；生产版本仍开放 |
| TR-02 | 纠正依赖清单、漏洞映射和许可证；对不使用的数据库驱动/解析组件等评估排除，先受控验证再调整 | 11.4列治理清单；17基础工程先执行 | 关键依赖风险清楚、适用CRITICAL/HIGH整改；未经安全审查不对外部署、不用真实数据 |
| TR-03 | ES transport缺类、11项断言及工具探针修复；恢复完整verify和覆盖率/格式门禁 | 13/14明确契约；17基础工程先执行 | 完整测试及质量门禁通过后才开展正式功能实现；不可通过跳测或降低阈值解决 |
| TR-04 | 默认模型路径、代理、自定义路径明确支持/拒绝策略；Mock不替代真实契约；图表流式语义 | 13/14设计，17/18实现与验证 | 模型及工具启用前通过；MCP完整能力仍按V0.3 |
| TR-05 | ChatMemory串行化、请求幂等、事务重试、隔离及fencing | 13/14设计，16测试设计，17/18实施 | 未实现禁止同会话并发写；真实数据与功能启用前验证；多实例单列门禁 |
| TR-06 | 全量138引用审计、约束负例、迁移失败恢复与授权 | 12/13/16设计，17/18实现与验证 | 对应数据库版本迁移和正式数据接入前通过 |
| TR-07 | ES Spring AI应用集成、生产向量实现、前端SSE联调 | 13/14/16设计，17/18验证 | 对应功能启用前通过；实验内存适配器非生产实现 |
| TR-08 | 对最终构建产物、前端及镜像重新生成SBOM、扫描和许可归档 | 17治理，18发布验收 | 发布时G5必须通过；未验证或未处置风险不得被标成PASS |

在11.4继续采用方案C候选：Boot4.1.3、AI2.0.3、Alibaba2.0.3.0、JDK21、Maven3.9.15、MySQL8.4.13、Flyway12.4.0等为本轮实测参考版本，不是安全整改后的生产锁定值。ES应用依赖版本保留待治理，不仅按独立探针选型。TD-001～019不因移交自动关闭，TR为现有技术债务及工程门禁的补充执行约束。

## 5. 阶段退出裁决

- 11.3专项验证及有限收尾完成，实验验收结论维持PARTIAL，G5 FAIL保留。
- 允许11.4编制有条件研发技术基线、候选版本矩阵、ADR和治理清单；11.5验收的是研发设计基线而非生产安全验收。
- 不将实验补丁直接合并正式dev，不修改冻结POC，不发布实验JAR，不额外增加验证子阶段。
- 先开展12–16详细设计。第17阶段先完成基础工程适配、关键依赖治理和完整回归；未满足相应门禁不进入正式金融功能开发。第18阶段按功能与发布门禁验收。
- 若依赖治理要求切换核心框架版本或改变架构，另行ADR评审；不默认退回B/D。
