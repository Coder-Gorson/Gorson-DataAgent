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

import static com.alibaba.cloud.ai.dataagent.constant.Constant.AGENT_ID;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.FINANCIAL_METRIC_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.HUMAN_FEEDBACK_DATA;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.HUMAN_FEEDBACK_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.INPUT_KEY;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.MULTI_TURN_CONTEXT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLANNER_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_CURRENT_STEP;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_VALIDATION_STATUS;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_EXECUTOR_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLANNER_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.REPORT_GENERATOR_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.RESULT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_EXECUTE_NODE_OUTPUT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricResult;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.service.financial.FinancialMetricService;
import com.alibaba.cloud.ai.dataagent.service.llm.LlmService;
import com.alibaba.cloud.ai.dataagent.service.prompt.UserPromptService;
import com.alibaba.cloud.ai.dataagent.util.FinancialResultAdapter;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.alibaba.cloud.ai.graph.checkpoint.Checkpoint;
import com.alibaba.cloud.ai.graph.checkpoint.savers.mysql.CreateOption;
import com.alibaba.cloud.ai.graph.checkpoint.savers.mysql.MysqlSaver;
import com.alibaba.cloud.ai.graph.StateGraph;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.util.StringUtils;

/**
 * S4.7 checkpoint and replay verification against the real {@link MysqlSaver} used by the
 * production graph. The database connection is provided by the environment variables
 * {@code S4_CHECKPOINT_DB_URL}, {@code S4_CHECKPOINT_DB_USER} and
 * {@code S4_CHECKPOINT_DB_PASSWORD}; when they are absent the class is skipped instead of
 * failing. The test covers state serialization/deserialization, human review pause/resume,
 * restart recovery, repeated checkpoint writes, decimal precision, step index progression and
 * explicit release semantics.
 *
 * @author Gorson POC
 */
class FinancialCheckpointIntegrationTest {

	private static final String DB_URL = System.getenv("S4_CHECKPOINT_DB_URL");

	private static final String DB_USER = System.getenv("S4_CHECKPOINT_DB_USER");

	private static final String DB_PASSWORD = System.getenv("S4_CHECKPOINT_DB_PASSWORD");

	private static final Duration TIMEOUT = Duration.ofSeconds(60);

	private DataSource dataSource;

	private JdbcTemplate jdbcTemplate;

	@BeforeAll
	static void requireCheckpointDatabase() {
		Assumptions.assumeTrue(StringUtils.hasText(DB_URL),
				"S4 checkpoint database is not configured (S4_CHECKPOINT_DB_URL)");
	}

	@BeforeEach
	void setUp() {
		DriverManagerDataSource driverManagerDataSource = new DriverManagerDataSource();
		driverManagerDataSource.setUrl(DB_URL);
		driverManagerDataSource.setUsername(DB_USER);
		driverManagerDataSource.setPassword(DB_PASSWORD);
		this.dataSource = driverManagerDataSource;
		this.jdbcTemplate = new JdbcTemplate(dataSource);
	}

	@AfterEach
	void cleanUpTestRows() {
		if (jdbcTemplate == null) {
			return;
		}
		try {
			jdbcTemplate.update("DELETE FROM GRAPH_CHECKPOINT WHERE thread_id IN (SELECT thread_id FROM GRAPH_THREAD WHERE thread_name LIKE 's4-cp-%')");
			jdbcTemplate.update("DELETE FROM GRAPH_THREAD WHERE thread_name LIKE 's4-cp-%'");
		}
		catch (Exception ignore) {
			// The saver creates the tables lazily; a failing cleanup must not hide test results.
		}
	}

	@Test
	void stateRoundTripSurvivesRestartWithExactDecimalStrings() throws Exception {
		MysqlSaver saver = newSaver();
		String threadId = newThreadId();
		RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();

		String stepJson = financialStepJson("plan-hash-stable", "input-hash-stable");
		Map<String, Object> state = new HashMap<>();
		state.put(PLANNER_NODE_OUTPUT, FinancialGraphTestSupport.FINANCIAL_PLAN_JSON);
		state.put(PLAN_CURRENT_STEP, 2);
		state.put(SQL_EXECUTE_NODE_OUTPUT, Map.of("step_1", stepJson));
		state.put(AGENT_ID, "5");
		state.put(INPUT_KEY, "checkpoint round trip");

		saver.put(config,
				Checkpoint.builder().nodeId(PLANNER_NODE).nextNodeId(REPORT_GENERATOR_NODE).state(state).build());

		// A brand new saver instance simulates a process restart.
		MysqlSaver restartedSaver = newSaver();
		Checkpoint restored = restartedSaver.get(config).orElseThrow();

		assertEquals(REPORT_GENERATOR_NODE, restored.getNextNodeId());
		assertEquals(2, restored.getState().get(PLAN_CURRENT_STEP));
		assertEquals(stepJson, ((Map<?, ?>) restored.getState().get(SQL_EXECUTE_NODE_OUTPUT)).get("step_1"));
		assertEquals("5", restored.getState().get(AGENT_ID));

		List<Map<String, String>> rows = FinancialResultAdapter.extractRows(stepJson);
		assertEquals(3, rows.size());
		Map<String, Map<String, String>> byCode = rows.stream()
			.collect(Collectors.toMap(row -> row.get(FinancialResultAdapter.COLUMN_METRIC_CODE), row -> row));
		assertEquals("1000000.00", byCode.get("M011").get(FinancialResultAdapter.COLUMN_VALUE));
		assertEquals("400000.00", byCode.get("M012").get(FinancialResultAdapter.COLUMN_VALUE));
		assertEquals("600000.00", byCode.get("M013").get(FinancialResultAdapter.COLUMN_VALUE));
		assertFalse(stepJson.contains("1.0E"), "amounts must never be serialized in scientific notation");
	}

	@Test
	void graphPausesForHumanReviewAndResumesAfterRestart() throws Exception {
		FinancialPocProperties props = FinancialGraphTestSupport.authorizedProperties();
		FinancialMetricService financialMetricService = FinancialGraphTestSupport.realFinancialMetricService(props);
		LlmService llmService = FinancialGraphTestSupport.mockLlmService();
		UserPromptService userPromptService = FinancialGraphTestSupport.mockPromptService();

		String threadId = newThreadId();
		RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();

		MysqlSaver saver = newSaver();
		CompiledGraph graph = FinancialGraphTestSupport.compileGraph(financialMetricService, props, llmService,
				userPromptService, (BaseCheckpointSaver) saver);
		List<NodeOutput> outputs = graph.stream(FinancialGraphTestSupport.initialState(true), config)
			.collectList()
			.block(TIMEOUT);
		assertNotNull(outputs, "first run must terminate at the human review interrupt");

		Checkpoint pausedCheckpoint = findPausedCheckpoint(saver, config);
		assertEquals(HUMAN_FEEDBACK_NODE, pausedCheckpoint.getNextNodeId());
		assertEquals(Boolean.TRUE, pausedCheckpoint.getState().get(PLAN_VALIDATION_STATUS));
		assertNull(pausedCheckpoint.getState().get(PLAN_CURRENT_STEP),
				"the financial step must not have been executed before human review");
		assertFalse(pausedCheckpoint.getState().containsKey(SQL_EXECUTE_NODE_OUTPUT),
				"no financial result may exist before the financial step has been executed");
		assertTrue(pausedCheckpoint.getState().containsKey(PLANNER_NODE_OUTPUT));

		// Restart: new saver, new compiled graph over the same database.
		MysqlSaver restartedSaver = newSaver();
		CompiledGraph restartedGraph = FinancialGraphTestSupport.compileGraph(financialMetricService, props,
				llmService, userPromptService, (BaseCheckpointSaver) restartedSaver);
		assertTrue(restartedSaver.list(config)
			.stream()
			.anyMatch(checkpoint -> HUMAN_FEEDBACK_NODE.equals(checkpoint.getNextNodeId())),
				"the paused run must be readable after restart");

		Map<String, Object> feedbackData = new LinkedHashMap<>();
		feedbackData.put("feedback", true);
		feedbackData.put("feedback_content", "approve");
		Map<String, Object> stateUpdate = new HashMap<>();
		stateUpdate.put(HUMAN_FEEDBACK_DATA, feedbackData);
		stateUpdate.put(MULTI_TURN_CONTEXT, List.of());
		// 与 GraphServiceImpl 的恢复路径保持一致：显式固定暂停 checkpoint 的 id，避免
		// saved_at 秒级精度导致的 "最新 checkpoint" 排序歧义。
		RunnableConfig pausedConfig = RunnableConfig.builder(config)
			.checkPointId(pausedCheckpoint.getId())
			.build();
		RunnableConfig updatedConfig = restartedGraph.updateState(pausedConfig, stateUpdate);
		RunnableConfig resumeConfig = RunnableConfig.builder(updatedConfig)
			.addMetadata(RunnableConfig.HUMAN_FEEDBACK_METADATA_KEY, feedbackData)
			.build();

		List<NodeOutput> resumedOutputs = restartedGraph.stream(null, resumeConfig).collectList().block(TIMEOUT);
		assertNotNull(resumedOutputs, "resumed run must complete");

		List<String> nodeNames = resumedOutputs.stream()
			.map(NodeOutput::node)
			.filter(Objects::nonNull)
			.collect(Collectors.toList());
		assertTrue(executed(nodeNames, FINANCIAL_METRIC_NODE), nodeNames.toString());
		assertTrue(executed(nodeNames, REPORT_GENERATOR_NODE), nodeNames.toString());
		assertTrue(indexOfNode(nodeNames, FINANCIAL_METRIC_NODE) < indexOfNode(nodeNames, REPORT_GENERATOR_NODE),
				"financial node must run before the report after the resume: " + nodeNames);

		OverAllState finalState = resumedOutputs.get(resumedOutputs.size() - 1).state();
		String report = String.valueOf(finalState.value(RESULT).orElseThrow());
		assertTrue(report.contains("### 金融指标结果"), report);
		assertTrue(report.contains("1000000.00"), report);
		assertTrue(report.contains("400000.00"), report);
		assertTrue(report.contains("600000.00"), report);
		assertTrue(report.contains("T001") && report.contains("T004"), report);
		assertFalse(report.contains("{{metric:"), report);
		assertTrue(finalState.value(SQL_EXECUTE_NODE_OUTPUT).isEmpty(),
				"the report must clear the execution results after summarizing");
		assertTrue(finalState.value(PLAN_CURRENT_STEP).isEmpty(),
				"the report must clear the current step index after finishing");

		restartedSaver.release(resumeConfig);
		assertFalse(newSaver().get(config).isPresent(), "a released run must not be restored any more");
		Integer checkpointRows = jdbcTemplate
			.queryForObject("SELECT COUNT(*) FROM GRAPH_CHECKPOINT c INNER JOIN GRAPH_THREAD t ON c.thread_id = t.thread_id WHERE t.thread_name = ?", Integer.class, threadId);
		assertNotNull(checkpointRows);
		assertTrue(checkpointRows > 0, "released checkpoint history must remain as non-audit history rows");
	}

	@Test
	void repeatedCheckpointWritesKeepTheLatestStepIndex() throws Exception {
		MysqlSaver saver = newSaver();
		String threadId = newThreadId();
		RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();

		Map<String, Object> firstState = new HashMap<>();
		firstState.put(PLANNER_NODE_OUTPUT, FinancialGraphTestSupport.FINANCIAL_PLAN_JSON);
		firstState.put(PLAN_CURRENT_STEP, 1);
		saver.put(config, Checkpoint.builder()
			.nodeId(PLANNER_NODE)
			.nextNodeId(PLAN_EXECUTOR_NODE)
			.state(firstState)
			.build());

		// GRAPH_CHECKPOINT.saved_at is second-precise and MysqlSaver orders by saved_at DESC only.
		// Two writes within the same second tie and MySQL may return either row, so separate the
		// writes explicitly to assert the "latest checkpoint" contract deterministically.
		Thread.sleep(1100L);
		Map<String, Object> secondState = new HashMap<>(firstState);
		secondState.put(PLAN_CURRENT_STEP, 2);
		secondState.put(SQL_EXECUTE_NODE_OUTPUT,
				Map.of("step_1", financialStepJson("plan-hash-stable", "input-hash-stable")));
		saver.put(config,
				Checkpoint.builder().nodeId(PLAN_EXECUTOR_NODE).nextNodeId(REPORT_GENERATOR_NODE).state(secondState).build());

		Checkpoint restored = newSaver().get(config).orElseThrow();
		assertEquals(REPORT_GENERATOR_NODE, restored.getNextNodeId());
		assertEquals(2, restored.getState().get(PLAN_CURRENT_STEP),
				"repeated writes must advance the persisted step index");

		saver.release(config);
		assertFalse(newSaver().get(config).isPresent());
	}

	@Test
	void releaseHidesTheRunButKeepsHistoryRows() throws Exception {
		MysqlSaver saver = newSaver();
		String threadId = newThreadId();
		RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();
		Map<String, Object> state = new HashMap<>();
		state.put(PLAN_CURRENT_STEP, 1);
		saver.put(config,
				Checkpoint.builder().nodeId(PLANNER_NODE).nextNodeId(PLAN_EXECUTOR_NODE).state(state).build());
		assertTrue(newSaver().get(config).isPresent(), "checkpoint must be persisted before release");

		saver.release(config);

		assertFalse(newSaver().get(config).isPresent(), "released runs must no longer be restore candidates");
		Integer threadRows = jdbcTemplate
			.queryForObject("SELECT COUNT(*) FROM GRAPH_THREAD WHERE thread_name = ?", Integer.class, threadId);
		assertNotNull(threadRows);
		assertEquals(1, threadRows, "the thread row must be kept for history");
	}

	/**
	 * 找出"暂停在人工审核之前"的 checkpoint。MysqlSaver 按秒级 saved_at 排序，同一轮执行内多个
	 * checkpoint 可能共享同一秒，框架的 getLast 选择因此不确定；按 next_node_id 过滤可以唯一确定
	 * 恢复起点，验证结果也就不再依赖数据库时间戳的随机并列顺序。
	 */
	private static Checkpoint findPausedCheckpoint(BaseCheckpointSaver saver, RunnableConfig config) throws Exception {
		return saver.list(config)
			.stream()
			.filter(checkpoint -> HUMAN_FEEDBACK_NODE.equals(checkpoint.getNextNodeId()))
			.reduce((first, second) -> second)
			.orElseThrow(() -> new AssertionError("no paused checkpoint"));
	}

	private MysqlSaver newSaver() {
		return MysqlSaver.builder()
			.dataSource(dataSource)
			.stateSerializer(StateGraph.DEFAULT_JACKSON_SERIALIZER)
			.createOption(CreateOption.CREATE_IF_NOT_EXISTS)
			.build();
	}

	private static String newThreadId() {
		return "s4-cp-" + UUID.randomUUID();
	}

	private static String financialStepJson(String planHash, String inputHash) {
		List<FinancialMetricResult> results = List.of(
				FinancialMetricResult.builder()
					.metricCode("M011")
					.value("1000000.00")
					.currency("CNY")
					.period("2026-01")
					.scope("GROSS")
					.evidenceIds(List.of("T001", "T002"))
					.fixtureId(FinancialGraphTestSupport.FIXTURE_ID)
					.inputHash(inputHash)
					.planHash(planHash)
					.schemaVersion("1.0")
					.build(),
				FinancialMetricResult.builder()
					.metricCode("M012")
					.value("400000.00")
					.currency("CNY")
					.period("2026-01")
					.scope("GROSS")
					.evidenceIds(List.of("T004", "T005"))
					.fixtureId(FinancialGraphTestSupport.FIXTURE_ID)
					.inputHash(inputHash)
					.planHash(planHash)
					.schemaVersion("1.0")
					.build(),
				FinancialMetricResult.builder()
					.metricCode("M013")
					.value("600000.00")
					.currency("CNY")
					.period("2026-01")
					.scope("GROSS")
					.evidenceIds(List.of("T001", "T002", "T004", "T005"))
					.fixtureId(FinancialGraphTestSupport.FIXTURE_ID)
					.inputHash(inputHash)
					.planHash(planHash)
					.schemaVersion("1.0")
					.build());
		return FinancialResultAdapter.toStepResultJson(results);
	}

	private static boolean executed(List<String> nodeNames, String nodeId) {
		return indexOfNode(nodeNames, nodeId) >= 0;
	}

	private static int indexOfNode(List<String> nodeNames, String nodeId) {
		String expected = normalize(nodeId);
		for (int i = 0; i < nodeNames.size(); i++) {
			if (expected.equals(normalize(nodeNames.get(i)))) {
				return i;
			}
		}
		return -1;
	}

	private static String normalize(String node) {
		return node == null ? "" : node.replace("_", "").toLowerCase(java.util.Locale.ROOT);
	}

}
