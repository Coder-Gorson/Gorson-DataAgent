/*
 * Copyright 2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.cloud.ai.dataagent.workflow;

import static com.alibaba.cloud.ai.dataagent.constant.Constant.FINANCIAL_METRIC_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_CURRENT_STEP;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.REPORT_GENERATOR_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.RESULT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SEMANTIC_CONSISTENCY_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_EXECUTE_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_EXECUTE_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_GENERATE_COUNT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_GENERATE_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_GENERATE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_REGENERATE_REASON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.alibaba.cloud.ai.dataagent.bo.schema.ResultSetBO;
import com.alibaba.cloud.ai.dataagent.dto.datasource.SqlRetryDto;
import com.alibaba.cloud.ai.dataagent.mock.MockLlmService;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.service.financial.FinancialMetricService;
import com.alibaba.cloud.ai.dataagent.service.prompt.UserPromptService;
import com.alibaba.cloud.ai.dataagent.util.JsonUtil;
import com.alibaba.cloud.ai.dataagent.util.PlanProcessUtil;
import com.alibaba.cloud.ai.dataagent.util.StateUtil;
import com.alibaba.cloud.ai.dataagent.workflow.node.SemanticConsistencyNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.SqlExecuteNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.SqlGenerateNode;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.CompileConfig;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.alibaba.cloud.ai.graph.checkpoint.Checkpoint;
import com.alibaba.cloud.ai.graph.checkpoint.config.SaverConfig;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Controlled integration test for the mixed SQL and financial plans of S4.9-06.
 *
 * <p>
 * The production graph assembly ({@code DataAgentConfiguration}), the original planner,
 * the original plan executor, the real financial node and the original report generator
 * are used unchanged. The mock boundary is limited to:
 * <ul>
 * <li>{@code MockLlmService}: deterministic plan / report drafts instead of a real model.</li>
 * <li>{@code SQL_GENERATE_NODE}, {@code SEMANTIC_CONSISTENCY_NODE} and
 * {@code SQL_EXECUTE_NODE}: deterministic state machines that complete the SQL step with
 * the controlled POC fixture, or explicitly fail it. Their state transitions reproduce the
 * keys written by the real SQL nodes so the production dispatchers and router keep working
 * unchanged.</li>
 * <li>the read-only database accessor: returns the controlled fixture result set.</li>
 * </ul>
 *
 * <p>
 * This is not a real-model end-to-end acceptance. It proves the mixed-plan integration
 * contract (routing, step result isolation, no fake success on SQL failure and the
 * unchanged SQL path while the financial capability is disabled); the real model and
 * browser acceptance are left to S5.
 *
 * @author Gorson POC
 */
class FinancialMixedPlanIntegrationTest {

	private static final String SQL_TEXT = "SELECT transaction_id, transaction_date, account_id, direction, "
			+ "cash_flow_type, amount, description FROM poc_transaction "
			+ "WHERE account_id = 'POC_ACCOUNT_01' AND transaction_date LIKE '2026-01%'";

	private static final String SQL_THEN_FINANCIAL_PLAN_JSON = """
			{
			  "thought_process": "先查询 2026-01 交易流水，再计算经营现金流指标，最后生成报告",
			  "execution_plan": [
			    {
			      "step": 1,
			      "tool_to_use": "SQL_GENERATE_NODE",
			      "tool_parameters": {
			        "instruction": "查询 POC_ACCOUNT_01 账户 2026-01 的交易流水"
			      }
			    },
			    {
			      "step": 2,
			      "tool_to_use": "FINANCIAL_METRIC_NODE",
			      "tool_parameters": {
			        "instruction": "计算 2026-01 经营现金流指标",
			        "financial_metrics": {
			          "metric_codes": ["M011", "M012", "M013"],
			          "period": "2026-01",
			          "scope": "GROSS",
			          "currency": "CNY",
			          "fixture_id": "POC-202601-v1"
			        }
			      }
			    },
			    {
			      "step": 3,
			      "tool_to_use": "REPORT_GENERATOR_NODE",
			      "tool_parameters": {
			        "instruction": "生成金融分析报告",
			        "summary_and_recommendations": "结合 SQL 流水与已校验金融指标输出报告"
			      }
			    }
			  ]
			}
			""";

	private static final String FINANCIAL_THEN_SQL_PLAN_JSON = """
			{
			  "thought_process": "先计算经营现金流指标，再查询交易流水做交叉核对，最后生成报告",
			  "execution_plan": [
			    {
			      "step": 1,
			      "tool_to_use": "FINANCIAL_METRIC_NODE",
			      "tool_parameters": {
			        "instruction": "计算 2026-01 经营现金流指标",
			        "financial_metrics": {
			          "metric_codes": ["M011", "M012", "M013"],
			          "period": "2026-01",
			          "scope": "GROSS",
			          "currency": "CNY",
			          "fixture_id": "POC-202601-v1"
			        }
			      }
			    },
			    {
			      "step": 2,
			      "tool_to_use": "SQL_GENERATE_NODE",
			      "tool_parameters": {
			        "instruction": "查询 POC_ACCOUNT_01 账户 2026-01 的交易流水做交叉核对"
			      }
			    },
			    {
			      "step": 3,
			      "tool_to_use": "REPORT_GENERATOR_NODE",
			      "tool_parameters": {
			        "instruction": "生成金融分析报告",
			        "summary_and_recommendations": "结合已校验金融指标与 SQL 流水输出报告"
			      }
			    }
			  ]
			}
			""";

	private static final String SQL_THEN_REPORT_PLAN_JSON = """
			{
			  "thought_process": "先查询交易流水，再生成报告",
			  "execution_plan": [
			    {
			      "step": 1,
			      "tool_to_use": "SQL_GENERATE_NODE",
			      "tool_parameters": {
			        "instruction": "查询 POC_ACCOUNT_01 账户 2026-01 的交易流水"
			      }
			    },
			    {
			      "step": 2,
			      "tool_to_use": "REPORT_GENERATOR_NODE",
			      "tool_parameters": {
			        "instruction": "生成 SQL 数据分析报告",
			        "summary_and_recommendations": "基于 SQL 查询结果生成报告"
			      }
			    }
			  ]
			}
			""";

	private static final String FINANCIAL_REPORT_DRAFT = """
			## 混合计划分析报告

			本报告基于 Java 已验证的金融指标生成。经营现金流入为 {{metric:M011}}，经营现金流出为 {{metric:M012}}，经营净现金流为 {{metric:M013}}。

			结论：所有金融金额均来自证据交易编号，SQL 结果仅用于交叉核对。
			""";

	private static final String PLAIN_REPORT = "## 数据分析报告\n\nSQL 查询已完成，交易流水如执行结果所示。";

	private static final String PLANNER_PROMPT_MARKER = "规划规则";

	private static final String REPORT_PROMPT_MARKER = "分析步骤与真实数据";

	private static final List<String> CSV_COLUMNS = List.of("transaction_id", "transaction_date", "account_id",
			"direction", "cash_flow_type", "amount", "description");

	private FinancialPocProperties properties;

	private FinancialMetricService financialMetricService;

	private UserPromptService userPromptService;

	@BeforeEach
	void setUp() {
		this.properties = FinancialGraphTestSupport.authorizedProperties();
		this.financialMetricService = FinancialGraphTestSupport.realFinancialMetricService(properties);
		this.userPromptService = FinancialGraphTestSupport.mockPromptService();
	}

	@Test
	void sqlThenFinancialThenReportRunsThroughTheOriginalGraph() throws Exception {
		AtomicInteger generateCalls = new AtomicInteger();
		AtomicInteger executeCalls = new AtomicInteger();
		Map<Class<?>, NodeAction> overrides = sqlSimulationOverrides(generateCalls, executeCalls, false);

		MockLlmService llm = new MockLlmService().withDefault("{}")
			.when(PLANNER_PROMPT_MARKER, SQL_THEN_FINANCIAL_PLAN_JSON)
			.when(REPORT_PROMPT_MARKER, FINANCIAL_REPORT_DRAFT);
		MemorySaver checkpointSaver = new MemorySaver();
		CompiledGraph compiledGraph = FinancialGraphTestSupport.compileGraph(financialMetricService, properties, llm,
				userPromptService, memoryCompileConfig(checkpointSaver), overrides);

		RunnableConfig config = RunnableConfig.builder().threadId("s49-mixed-sql-financial-report").build();
		List<NodeOutput> outputs = run(compiledGraph, config);
		List<String> nodeNames = nodeNames(outputs);
		assertTrue(executed(nodeNames, SQL_GENERATE_NODE), "SQL generation must run: " + nodeNames);
		assertTrue(executed(nodeNames, SQL_EXECUTE_NODE), "SQL execution must run: " + nodeNames);
		assertTrue(executed(nodeNames, FINANCIAL_METRIC_NODE), "financial node must run: " + nodeNames);
		assertTrue(executed(nodeNames, REPORT_GENERATOR_NODE), "report node must run: " + nodeNames);
		assertTrue(indexOfNode(nodeNames, SQL_EXECUTE_NODE) < indexOfNode(nodeNames, FINANCIAL_METRIC_NODE),
				"SQL step must complete before the financial step: " + nodeNames);
		assertTrue(indexOfNode(nodeNames, FINANCIAL_METRIC_NODE) < indexOfNode(nodeNames, REPORT_GENERATOR_NODE),
				"financial step must complete before the report: " + nodeNames);
		assertTrue(generateCalls.get() >= 1 && executeCalls.get() >= 1);

		OverAllState finalState = lastState(outputs);
		assertVerifiedFinancialReport(finalState);
		assertStepResultsDoNotOverwriteEachOther(checkpointStateBeforeReport(checkpointSaver, config), 2);
	}

	@Test
	void financialThenSqlThenReportRunsThroughTheOriginalGraph() throws Exception {
		AtomicInteger generateCalls = new AtomicInteger();
		AtomicInteger executeCalls = new AtomicInteger();
		Map<Class<?>, NodeAction> overrides = sqlSimulationOverrides(generateCalls, executeCalls, false);

		MockLlmService llm = new MockLlmService().withDefault("{}")
			.when(PLANNER_PROMPT_MARKER, FINANCIAL_THEN_SQL_PLAN_JSON)
			.when(REPORT_PROMPT_MARKER, FINANCIAL_REPORT_DRAFT);
		MemorySaver checkpointSaver = new MemorySaver();
		CompiledGraph compiledGraph = FinancialGraphTestSupport.compileGraph(financialMetricService, properties, llm,
				userPromptService, memoryCompileConfig(checkpointSaver), overrides);

		RunnableConfig config = RunnableConfig.builder().threadId("s49-mixed-financial-sql-report").build();
		List<NodeOutput> outputs = run(compiledGraph, config);
		List<String> nodeNames = nodeNames(outputs);
		assertTrue(executed(nodeNames, FINANCIAL_METRIC_NODE), "financial node must run: " + nodeNames);
		assertTrue(executed(nodeNames, SQL_EXECUTE_NODE), "SQL execution must run: " + nodeNames);
		assertTrue(executed(nodeNames, REPORT_GENERATOR_NODE), "report node must run: " + nodeNames);
		assertTrue(indexOfNode(nodeNames, FINANCIAL_METRIC_NODE) < indexOfNode(nodeNames, SQL_EXECUTE_NODE),
				"financial step must complete before the SQL step: " + nodeNames);
		assertTrue(indexOfNode(nodeNames, SQL_EXECUTE_NODE) < indexOfNode(nodeNames, REPORT_GENERATOR_NODE),
				"SQL step must complete before the report: " + nodeNames);

		OverAllState finalState = lastState(outputs);
		assertVerifiedFinancialReport(finalState);
		Map<String, String> stepResults = checkpointStateBeforeReport(checkpointSaver, config);
		assertStepResultsDoNotOverwriteEachOther(stepResults, 2);
		assertTrue(stepResults.get("step_1").contains("M011"),
				"step_1 must hold the financial result (financial step is first): " + stepResults.get("step_1"));
		assertTrue(stepResults.get("step_2").contains("transaction_id"),
				"step_2 must hold the SQL result: " + stepResults.get("step_2"));
	}

	@Test
	void sqlFailureNeverProducesAFakeFinancialSuccess() throws Exception {
		AtomicInteger generateCalls = new AtomicInteger();
		AtomicInteger executeCalls = new AtomicInteger();
		Map<Class<?>, NodeAction> overrides = sqlSimulationOverrides(generateCalls, executeCalls, true);

		MockLlmService llm = new MockLlmService().withDefault("{}")
			.when(PLANNER_PROMPT_MARKER, SQL_THEN_REPORT_PLAN_JSON)
			.when(REPORT_PROMPT_MARKER, PLAIN_REPORT);
		MemorySaver checkpointSaver = new MemorySaver();
		CompiledGraph compiledGraph = FinancialGraphTestSupport.compileGraph(financialMetricService, properties, llm,
				userPromptService, memoryCompileConfig(checkpointSaver), overrides);

		RunnableConfig config = RunnableConfig.builder().threadId("s49-mixed-sql-failure").build();
		List<NodeOutput> outputs = run(compiledGraph, config);
		List<String> nodeNames = nodeNames(outputs);
		assertTrue(executed(nodeNames, SQL_EXECUTE_NODE), "the failing SQL step must be attempted: " + nodeNames);
		assertFalse(executed(nodeNames, FINANCIAL_METRIC_NODE), "no financial step was planned: " + nodeNames);
		assertFalse(executed(nodeNames, REPORT_GENERATOR_NODE), "a failed SQL step must not reach the report: " + nodeNames);

		OverAllState finalState = lastState(outputs);
		assertFalse(finalState.value(RESULT).isPresent(),
				"a failed analysis must not publish a report result: " + finalState.value(RESULT));
		assertFalse(hasAnyStepResult(checkpointSaver, config),
				"no half-written step result may be stored for the failed SQL step");
	}

	@Test
	void disabledCapabilityKeepsTheOriginalSqlReportPathWorking() throws Exception {
		FinancialPocProperties disabled = FinancialGraphTestSupport.authorizedProperties();
		disabled.setEnabled(false);
		FinancialMetricService disabledService = FinancialGraphTestSupport.realFinancialMetricService(disabled);

		AtomicInteger generateCalls = new AtomicInteger();
		AtomicInteger executeCalls = new AtomicInteger();
		Map<Class<?>, NodeAction> overrides = sqlSimulationOverrides(generateCalls, executeCalls, false);

		MockLlmService llm = new MockLlmService().withDefault("{}")
			.when(PLANNER_PROMPT_MARKER, SQL_THEN_REPORT_PLAN_JSON)
			.when(REPORT_PROMPT_MARKER, PLAIN_REPORT);
		MemorySaver checkpointSaver = new MemorySaver();
		CompiledGraph compiledGraph = FinancialGraphTestSupport.compileGraph(disabledService, disabled, llm,
				userPromptService, memoryCompileConfig(checkpointSaver), overrides);

		RunnableConfig config = RunnableConfig.builder().threadId("s49-mixed-sql-only-disabled").build();
		List<NodeOutput> outputs = run(compiledGraph, config);
		List<String> nodeNames = nodeNames(outputs);
		assertTrue(executed(nodeNames, SQL_GENERATE_NODE), "original SQL path must run: " + nodeNames);
		assertTrue(executed(nodeNames, SQL_EXECUTE_NODE), "original SQL path must run: " + nodeNames);
		assertFalse(executed(nodeNames, FINANCIAL_METRIC_NODE), "disabled capability must not run: " + nodeNames);
		assertTrue(executed(nodeNames, REPORT_GENERATOR_NODE), "original report path must still run: " + nodeNames);

		OverAllState finalState = lastState(outputs);
		assertTrue(finalState.value(RESULT).isPresent(), "original SQL report must still be produced");
		String report = String.valueOf(finalState.value(RESULT).get());
		assertFalse(report.contains("{{metric:"), "ordinary report must not contain metric placeholders: " + report);
		assertTrue(checkpointStateBeforeReport(checkpointSaver, config).containsKey("step_1"),
				"SQL step result must be stored");
	}

	private Map<Class<?>, NodeAction> sqlSimulationOverrides(AtomicInteger generateCalls, AtomicInteger executeCalls,
			boolean failExecution) {
		Map<Class<?>, NodeAction> overrides = new LinkedHashMap<>();
		overrides.put(SqlGenerateNode.class, state -> {
			int calls = generateCalls.incrementAndGet();
			Map<String, Object> output = new HashMap<>();
			if (failExecution && calls > 1) {
				// Simulate the bounded SQL generate retry: the second generation ends the
				// plan instead of looping forever.
				output.put(SQL_GENERATE_OUTPUT, "END");
			}
			else {
				output.put(SQL_GENERATE_OUTPUT, SQL_TEXT);
				output.put(SQL_GENERATE_COUNT, 0);
			}
			return output;
		});
		overrides.put(SemanticConsistencyNode.class, state -> {
			Map<String, Object> output = new HashMap<>();
			output.put(SEMANTIC_CONSISTENCY_NODE_OUTPUT, true);
			return output;
		});
		overrides.put(SqlExecuteNode.class, state -> {
			executeCalls.incrementAndGet();
			if (failExecution) {
				Map<String, Object> failure = new HashMap<>();
				failure.put(SQL_REGENERATE_REASON, SqlRetryDto.sqlExecute("模拟 SQL 执行失败"));
				return failure;
			}
			int step = PlanProcessUtil.getCurrentStepNumber(state);
			ResultSetBO resultSet = ResultSetBO.builder()
				.column(CSV_COLUMNS)
				.data(FinancialGraphTestSupport.fixtureRows())
				.errorMsg(null)
				.build();
			String resultJson;
			try {
				resultJson = JsonUtil.getObjectMapper().writeValueAsString(resultSet);
			}
			catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
			Map<String, String> existingResults = StateUtil.getObjectValue(state, SQL_EXECUTE_NODE_OUTPUT,
					Map.class, new HashMap<>());
			Map<String, Object> output = new HashMap<>();
			output.put(SQL_EXECUTE_NODE_OUTPUT, PlanProcessUtil.addStepResult(existingResults, step, resultJson));
			output.put(PLAN_CURRENT_STEP, step + 1);
			output.put(SQL_REGENERATE_REASON, SqlRetryDto.empty());
			return output;
		});
		return overrides;
	}

	private static CompileConfig memoryCompileConfig(MemorySaver checkpointSaver) {
		return CompileConfig.builder().saverConfig(SaverConfig.builder().register(checkpointSaver).build()).build();
	}

	private List<NodeOutput> run(CompiledGraph compiledGraph, RunnableConfig config) {
		List<NodeOutput> outputs = compiledGraph.stream(FinancialGraphTestSupport.initialState(false), config)
			.collectList()
			.block(Duration.ofSeconds(90));
		assertNotNull(outputs, "graph stream must complete");
		assertFalse(outputs.isEmpty(), "graph must emit node outputs");
		return outputs;
	}

	private void assertVerifiedFinancialReport(OverAllState finalState) {
		assertTrue(finalState.value(RESULT).isPresent(), "final result must be written into the graph state");
		String report = String.valueOf(finalState.value(RESULT).get());
		assertTrue(report.contains("### 金融指标结果"), "deterministic metric section must be appended: " + report);
		assertTrue(report.contains("1000000.00"), "M011 amount must be rendered by Java: " + report);
		assertTrue(report.contains("400000.00"), "M012 amount must be rendered by Java: " + report);
		assertTrue(report.contains("600000.00"), "M013 amount must be rendered by Java: " + report);
		assertTrue(report.contains("T001") && report.contains("T004"), "evidence ids must be rendered: " + report);
		assertFalse(report.contains("{{metric:") || report.contains("{{"),
				"no unresolved placeholder may be published: " + report);
	}

	private void assertStepResultsDoNotOverwriteEachOther(Map<String, String> stepResults, int expectedStepCount) {
		assertEquals(expectedStepCount, stepResults.size(),
				"SQL and financial steps must both be stored: " + stepResults.keySet());
		String financialStepJson = null;
		String sqlStepJson = null;
		for (Map.Entry<String, String> entry : stepResults.entrySet()) {
			if (entry.getValue().contains("metric_code")) {
				financialStepJson = entry.getValue();
			}
			if (entry.getValue().contains("transaction_id")) {
				sqlStepJson = entry.getValue();
			}
		}
		assertNotNull(sqlStepJson, "SQL step result must be stored: " + stepResults);
		assertNotNull(financialStepJson, "financial step result must be stored: " + stepResults);
		assertNotEquals(sqlStepJson, financialStepJson, "the two step results must not overwrite each other");
	}

	/**
	 * The report node clears the transient {@code step_N} results from its output by design
	 * (they must not be persisted as part of the public report state) and intermediate
	 * {@link NodeOutput} snapshots share the live graph state, so mixed-plan step isolation
	 * is asserted on the persisted checkpoint that was written by the last analysis step
	 * right before report generation.
	 * @param checkpointSaver the saver used for the run
	 * @param config the runnable config of the run
	 * @return the {@code step_N} map stored right before the report node executed
	 */
	private static Map<String, String> checkpointStateBeforeReport(MemorySaver checkpointSaver, RunnableConfig config) {
		for (Checkpoint checkpoint : checkpointSaver.list(config)) {
			String nextNodeId = checkpoint.getNextNodeId();
			if (nextNodeId != null
					&& normalizeNodeName(REPORT_GENERATOR_NODE).equals(normalizeNodeName(nextNodeId))) {
				return toStringMap(checkpoint.getState().get(SQL_EXECUTE_NODE_OUTPUT));
			}
		}
		fail("a checkpoint right before report generation must exist");
		return new HashMap<>();
	}

	private static boolean hasAnyStepResult(MemorySaver checkpointSaver, RunnableConfig config) {
		for (Checkpoint checkpoint : checkpointSaver.list(config)) {
			if (!toStringMap(checkpoint.getState().get(SQL_EXECUTE_NODE_OUTPUT)).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private static Map<String, String> toStringMap(Object rawValue) {
		Map<String, String> result = new LinkedHashMap<>();
		if (rawValue instanceof Map<?, ?> map) {
			map.forEach((key, value) -> result.put(String.valueOf(key), String.valueOf(value)));
		}
		return result;
	}

	private static OverAllState lastState(List<NodeOutput> outputs) {
		return outputs.get(outputs.size() - 1).state();
	}

	private static List<String> nodeNames(List<NodeOutput> outputs) {
		return outputs.stream()
			.map(NodeOutput::node)
			.filter(java.util.Objects::nonNull)
			.collect(Collectors.toList());
	}

	private static boolean executed(List<String> nodeNames, String nodeId) {
		return indexOfNode(nodeNames, nodeId) >= 0;
	}

	private static int indexOfNode(List<String> nodeNames, String nodeId) {
		String wanted = normalizeNodeName(nodeId);
		for (int index = 0; index < nodeNames.size(); index++) {
			if (wanted.equals(normalizeNodeName(nodeNames.get(index)))) {
				return index;
			}
		}
		return -1;
	}

	private static String normalizeNodeName(String name) {
		return name == null ? "" : name.replace("_", "").replace("-", "").toLowerCase(java.util.Locale.ROOT);
	}

}
