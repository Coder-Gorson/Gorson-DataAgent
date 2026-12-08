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
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLANNER_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_CURRENT_STEP;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.QUERY_ENHANCE_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.RESULT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_EXECUTE_NODE_OUTPUT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricResult;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricRequest;
import com.alibaba.cloud.ai.dataagent.dto.planner.Plan;
import com.alibaba.cloud.ai.dataagent.dto.prompt.QueryEnhanceOutputDTO;
import com.alibaba.cloud.ai.dataagent.mock.MockLlmService;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.service.financial.FinancialMetricService;
import com.alibaba.cloud.ai.dataagent.service.llm.LlmService;
import com.alibaba.cloud.ai.dataagent.service.prompt.UserPromptService;
import com.alibaba.cloud.ai.dataagent.support.GraphNodeTestSupport;
import com.alibaba.cloud.ai.dataagent.util.FinancialResultAdapter;
import com.alibaba.cloud.ai.dataagent.workflow.node.ReportGeneratorNode;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Deterministic validation tests for the financial report path of
 * {@link ReportGeneratorNode}: stale or tampered checkpoint results and unbound model output
 * must abort the report instead of being streamed, persisted or shown as success.
 *
 * @author Gorson POC
 */
class ReportFinancialRevalidationTest {

	private static final Long AGENT_ID_VALUE = FinancialGraphTestSupport.AGENT_ID_VALUE;

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	private FinancialMetricService financialMetricService;

	private FinancialPocProperties properties;

	private Plan plan;

	private FinancialMetricRequest request;

	private List<FinancialMetricResult> canonicalResults;

	private String canonicalPlanHash;

	private String canonicalInputHash;

	@BeforeEach
	void setUp() throws Exception {
		properties = FinancialGraphTestSupport.authorizedProperties();
		financialMetricService = FinancialGraphTestSupport.realFinancialMetricService(properties);
		plan = OBJECT_MAPPER.readValue(FinancialGraphTestSupport.FINANCIAL_PLAN_JSON, Plan.class);
		request = plan.getExecutionPlan().get(0).getToolParameters().getFinancialMetrics();
		canonicalPlanHash = FinancialMetricService.calculatePlanHash(plan);
		FinancialMetricService.LoadedFinancialInput input = financialMetricService.loadInput(AGENT_ID_VALUE);
		canonicalInputHash = financialMetricService.calculateInputHash(input, request);
		canonicalResults = financialMetricService.compute(request, input, canonicalPlanHash).results();
		assertEquals(3, canonicalResults.size());
	}

	@Test
	void freshVerifiedResultsProduceTheDeterministicReport() throws Exception {
		ReportGeneratorNode node = newNode(FinancialGraphTestSupport.mockLlmService());
		Map<String, Object> nodeResult = node.apply(state(FinancialGraphTestSupport.FINANCIAL_PLAN_JSON,
				FinancialResultAdapter.toStepResultJson(canonicalResults)));

		GraphNodeTestSupport.NodeExecution execution = GraphNodeTestSupport.execute(nodeResult, RESULT);
		String report = String.valueOf(execution.finalResult().get(RESULT));

		assertTrue(report.contains("1000000.00"), report);
		assertTrue(report.contains("400000.00"), report);
		assertTrue(report.contains("600000.00"), report);
		assertTrue(report.contains("### 金融指标结果"), report);
		assertTrue(report.contains("| M011 |"), report);
		assertTrue(report.contains("T001、T002"), report);
		assertFalse(report.contains("{{metric:"), report);
		assertNull(execution.finalResult().get(SQL_EXECUTE_NODE_OUTPUT));
		assertNull(execution.finalResult().get(PLAN_CURRENT_STEP));
		assertNull(execution.finalResult().get(PLANNER_NODE_OUTPUT));
	}

	@Test
	void stalePlanHashRejectsTheStoredResults() throws Exception {
		List<FinancialMetricResult> stale = metricResults("stale-plan-hash", canonicalInputHash, "1000000.00",
				"400000.00", "600000.00");
		ReportGeneratorNode node = newNode(FinancialGraphTestSupport.mockLlmService());

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> node.apply(state(FinancialGraphTestSupport.FINANCIAL_PLAN_JSON,
						FinancialResultAdapter.toStepResultJson(stale))));

		assertEquals("金融计划指纹不一致: 计划已变化，禁止使用陈旧金融结果", exception.getMessage());
	}

	@Test
	void staleInputHashRejectsTheStoredResults() throws Exception {
		List<FinancialMetricResult> stale = metricResults(canonicalPlanHash, "stale-input-hash", "1000000.00",
				"400000.00", "600000.00");
		ReportGeneratorNode node = newNode(FinancialGraphTestSupport.mockLlmService());

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> node.apply(state(FinancialGraphTestSupport.FINANCIAL_PLAN_JSON,
						FinancialResultAdapter.toStepResultJson(stale))));

		assertEquals("金融输入指纹不一致: 授权数据已变化，请重新发起分析", exception.getMessage());
	}

	@Test
	void tamperedAmountsAreRejectedEvenWhenTheFingerprintsMatch() throws Exception {
		List<FinancialMetricResult> tampered = metricResults(canonicalPlanHash, canonicalInputHash, "999999.00",
				"400000.00", "599999.00");
		ReportGeneratorNode node = newNode(FinancialGraphTestSupport.mockLlmService());

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> node.apply(state(FinancialGraphTestSupport.FINANCIAL_PLAN_JSON,
						FinancialResultAdapter.toStepResultJson(tampered))));

		assertTrue(exception.getMessage().startsWith("金融结果指纹不一致: 指标 M011 的 value"), exception.getMessage());
	}

	@Test
	void disabledCapabilityRejectsTheReportEvenWhenTheResultsLookValid() {
		properties.setEnabled(false);
		ReportGeneratorNode node = newNode(FinancialGraphTestSupport.mockLlmService());

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> node.apply(state(FinancialGraphTestSupport.FINANCIAL_PLAN_JSON,
						FinancialResultAdapter.toStepResultJson(canonicalResults))));

		assertEquals("金融报告重新授权失败: 金融能力未启用或 Agent 未获授权", exception.getMessage());
	}

	@Test
	void unknownMetricReferenceInTheDraftRejectsTheReport() throws Exception {
		MockLlmService llmService = new MockLlmService().withDefault("{}")
			.when(FinancialGraphTestSupport.REPORT_PROMPT_MARKER,
					"经营净现金流为 {{metric:M013}}，未知指标 {{metric:M999}}。");
		ReportGeneratorNode node = newNode(llmService);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> node.apply(state(FinancialGraphTestSupport.FINANCIAL_PLAN_JSON,
						FinancialResultAdapter.toStepResultJson(canonicalResults))));

		assertEquals("金融报告包含未知指标引用: {{metric:M999}}", exception.getMessage());
	}

	@Test
	void draftWithoutTheRequiredMetricReferenceRejectsTheReport() throws Exception {
		MockLlmService llmService = new MockLlmService().withDefault("{}")
			.when(FinancialGraphTestSupport.REPORT_PROMPT_MARKER,
					"经营现金流入为 {{metric:M011}}，经营现金流出为 {{metric:M012}}。");
		ReportGeneratorNode node = newNode(llmService);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> node.apply(state(FinancialGraphTestSupport.FINANCIAL_PLAN_JSON,
						FinancialResultAdapter.toStepResultJson(canonicalResults))));

		assertEquals("金融报告缺少必要指标引用: {{metric:M013}}", exception.getMessage());
	}

	@Test
	void unboundMonetaryAmountInTheDraftRejectsTheReport() throws Exception {
		MockLlmService llmService = new MockLlmService().withDefault("{}")
			.when(FinancialGraphTestSupport.REPORT_PROMPT_MARKER,
					"经营现金流入为 {{metric:M011}}，流出为 {{metric:M012}}，净现金流为 {{metric:M013}}，总计 1500000.00 元。");
		ReportGeneratorNode node = newNode(llmService);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> node.apply(state(FinancialGraphTestSupport.FINANCIAL_PLAN_JSON,
						FinancialResultAdapter.toStepResultJson(canonicalResults))));

		assertTrue(exception.getMessage().startsWith("金融报告包含未绑定的货币金额:"), exception.getMessage());
		assertTrue(exception.getMessage().contains("1500000.00"), exception.getMessage());
	}

	private ReportGeneratorNode newNode(LlmService llmService) {
		UserPromptService userPromptService = mock(UserPromptService.class);
		when(userPromptService.getOptimizationConfigs("report-generator", AGENT_ID_VALUE)).thenReturn(List.of());
		return new ReportGeneratorNode(llmService, userPromptService, financialMetricService, properties);
	}

	private OverAllState state(String planJson, String stepJson) {
		Map<String, Object> inputs = new HashMap<>(FinancialGraphTestSupport.initialState(false));
		inputs.put(PLANNER_NODE_OUTPUT, planJson);
		inputs.put(PLAN_CURRENT_STEP, 2);
		inputs.put(SQL_EXECUTE_NODE_OUTPUT, new HashMap<>(Map.of("step_1", stepJson)));
		inputs.put(AGENT_ID, String.valueOf(AGENT_ID_VALUE));
		QueryEnhanceOutputDTO canonicalQuery = new QueryEnhanceOutputDTO();
		canonicalQuery.setCanonicalQuery("分析 POC_ACCOUNT_01 账户 2026-01 的经营净现金流");
		canonicalQuery.setExpandedQueries(List.of("计算 2026-01 经营现金流"));
		inputs.put(QUERY_ENHANCE_NODE_OUTPUT, canonicalQuery);
		return new OverAllState(inputs);
	}

	private List<FinancialMetricResult> metricResults(String planHash, String inputHash, String m011, String m012,
			String m013) {
		return List.of(
				FinancialMetricResult.builder()
					.metricCode("M011")
					.value(m011)
					.currency("CNY")
					.period("2026-01")
					.scope("GROSS")
					.evidenceIds(List.of("T001", "T002"))
					.fixtureId(FinancialGraphTestSupport.FIXTURE_ID)
					.inputHash(inputHash)
					.planHash(planHash)
					.schemaVersion(FinancialMetricService.SCHEMA_VERSION)
					.build(),
				FinancialMetricResult.builder()
					.metricCode("M012")
					.value(m012)
					.currency("CNY")
					.period("2026-01")
					.scope("GROSS")
					.evidenceIds(List.of("T004", "T005"))
					.fixtureId(FinancialGraphTestSupport.FIXTURE_ID)
					.inputHash(inputHash)
					.planHash(planHash)
					.schemaVersion(FinancialMetricService.SCHEMA_VERSION)
					.build(),
				FinancialMetricResult.builder()
					.metricCode("M013")
					.value(m013)
					.currency("CNY")
					.period("2026-01")
					.scope("GROSS")
					.evidenceIds(List.of("T001", "T002", "T004", "T005"))
					.fixtureId(FinancialGraphTestSupport.FIXTURE_ID)
					.inputHash(inputHash)
					.planHash(planHash)
					.schemaVersion(FinancialMetricService.SCHEMA_VERSION)
					.build());
	}

}
