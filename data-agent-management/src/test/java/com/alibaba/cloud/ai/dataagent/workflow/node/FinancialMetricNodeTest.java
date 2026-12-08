/*
 * Copyright 2024-2026 the original author or authors.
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
package com.alibaba.cloud.ai.dataagent.workflow.node;

import static com.alibaba.cloud.ai.dataagent.constant.Constant.AGENT_ID;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.FINANCIAL_METRIC_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.FINANCIAL_METRIC_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_CURRENT_STEP;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLANNER_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_EXECUTE_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_GENERATE_NODE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alibaba.cloud.ai.dataagent.common.TestFixtures;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricRequest;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricResult;
import com.alibaba.cloud.ai.dataagent.dto.planner.ExecutionStep;
import com.alibaba.cloud.ai.dataagent.dto.planner.Plan;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.service.financial.FinancialMetricService;
import com.alibaba.cloud.ai.dataagent.service.financial.FinancialMetricService.FinancialCalculation;
import com.alibaba.cloud.ai.dataagent.support.GraphNodeTestSupport;
import com.alibaba.cloud.ai.dataagent.support.GraphNodeTestSupport.NodeExecution;
import com.alibaba.cloud.ai.dataagent.util.FinancialResultAdapter;
import com.alibaba.cloud.ai.graph.OverAllState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Tests of the financial metric graph node.
 *
 * <p>
 * The node is exercised with the real graph state, real {@code step_N} result
 * serialization and the existing SSE generator; only the database/authorization parts of
 * the service are mocked.
 *
 * @author Gorson POC
 */
@ExtendWith(MockitoExtension.class)
class FinancialMetricNodeTest {

	private static final Long AGENT_ID_VALUE = 5L;

	private static final String HISTORIC_STEP_KEY = "step_9";

	private static final String FINANCIAL_STEP_KEY = "step_1";

	@Mock
	private FinancialMetricService financialMetricService;

	private FinancialPocProperties properties;

	private FinancialMetricNode node;

	@BeforeEach
	void setUp() {
		this.properties = new FinancialPocProperties();
		properties.setEnabled(true);
		properties.setAllowedAgents(new ArrayList<>(List.of(AGENT_ID_VALUE)));
		properties.setPeriod("2026-01");
		properties.setFixtureId("POC-202601-v1");
		this.node = new FinancialMetricNode(financialMetricService, properties);
	}

	private FinancialCalculation calculation() {
		return new FinancialCalculation(List.of(result("M011", "1000000.00", "T001", "T002"),
				result("M012", "400000.00", "T004", "T005"), result("M013", "600000.00", "T001", "T002", "T004",
						"T005")),
				"input-hash", "plan-hash", 5, 0);
	}

	private FinancialMetricResult result(String code, String value, String... evidence) {
		return FinancialMetricResult.builder()
			.metricCode(code)
			.value(value)
			.currency("CNY")
			.period("2026-01")
			.scope("GROSS")
			.evidenceIds(List.of(evidence))
			.fixtureId("POC-202601-v1")
			.inputHash("input-hash")
			.planHash("plan-hash")
			.schemaVersion("1.0")
			.build();
	}

	private Plan financialPlan() {
		ExecutionStep financialStep = new ExecutionStep();
		financialStep.setStep(1);
		financialStep.setToolToUse(FINANCIAL_METRIC_NODE);
		ExecutionStep.ToolParameters parameters = new ExecutionStep.ToolParameters();
		parameters.setInstruction("计算 2026-01 经营净现金流");
		FinancialMetricRequest request = new FinancialMetricRequest();
		request.setMetricCodes(new ArrayList<>(List.of("M011", "M012", "M013")));
		parameters.setFinancialMetrics(request);
		financialStep.setToolParameters(parameters);
		return TestFixtures.createPlan("financial plan", financialStep, TestFixtures.createReportStep(2, "总结"));
	}

	private OverAllState stateWith(Plan plan, Integer currentStep, Map<String, String> existingResults) {
		Map<String, Object> values = new HashMap<>();
		values.put(AGENT_ID, String.valueOf(AGENT_ID_VALUE));
		values.put(PLAN_CURRENT_STEP, currentStep);
		values.put(PLANNER_NODE_OUTPUT, TestFixtures.planToJson(plan));
		values.put(SQL_EXECUTE_NODE_OUTPUT, existingResults);
		return TestFixtures.createStateWith(values);
	}

	@Test
	void apply_writesVerifiedStepResultAndAdvancesThePlanStep() throws Exception {
		Plan plan = financialPlan();
		when(financialMetricService.calculate(eq(AGENT_ID_VALUE), any(FinancialMetricRequest.class), anyString()))
			.thenReturn(calculation());
		Map<String, String> existingResults = new LinkedHashMap<>();
		existingResults.put(HISTORIC_STEP_KEY, "{\"previous\":\"sql result\"}");
		OverAllState state = stateWith(plan, 1, existingResults);

		Map<String, Object> nodeResult = node.apply(state);

		assertTrue(nodeResult.containsKey(FINANCIAL_METRIC_NODE_OUTPUT));
		NodeExecution execution = GraphNodeTestSupport.execute(nodeResult, FINANCIAL_METRIC_NODE_OUTPUT);
		assertTrue(execution.streamedText().contains("开始执行金融指标计算..."));
		assertTrue(execution.streamedText().contains("金融指标计算完成，结果已写入计划步骤"));
		assertTrue(execution.streamedText().contains("$$$result_set"));

		@SuppressWarnings("unchecked")
		Map<String, String> stepResults = (Map<String, String>) execution.finalResult().get(SQL_EXECUTE_NODE_OUTPUT);
		assertEquals("{\"previous\":\"sql result\"}", stepResults.get(HISTORIC_STEP_KEY));
		List<Map<String, String>> rows = FinancialResultAdapter.extractRows(stepResults.get(FINANCIAL_STEP_KEY));
		assertEquals(3, rows.size());
		assertEquals("600000.00", rows.get(2).get(FinancialResultAdapter.COLUMN_VALUE));
		assertEquals(2, execution.finalResult().get(PLAN_CURRENT_STEP));
	}

	@Test
	void apply_passesTheNormalizedPlanHashToTheService() throws Exception {
		Plan plan = financialPlan();
		when(financialMetricService.calculate(eq(AGENT_ID_VALUE), any(FinancialMetricRequest.class), anyString()))
			.thenReturn(calculation());
		OverAllState state = stateWith(plan, 1, new HashMap<>());

		node.apply(state);

		verify(financialMetricService).calculate(eq(AGENT_ID_VALUE), any(FinancialMetricRequest.class),
				eq(FinancialMetricService.calculatePlanHash(plan)));
	}

	@Test
	void apply_rejectsFinancialStepWhenCapabilityIsDisabled() {
		properties.setEnabled(false);
		OverAllState state = stateWith(financialPlan(), 1, new HashMap<>());

		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> node.apply(state));
		assertEquals("金融能力未授权，禁止执行金融指标计算: agentId=5", exception.getMessage());
		verify(financialMetricService, never()).calculate(anyLong(), any(), anyString());
	}

	@Test
	void apply_rejectsFinancialStepForUnauthorizedAgent() {
		properties.setAllowedAgents(new ArrayList<>(List.of(7L)));
		OverAllState state = stateWith(financialPlan(), 1, new HashMap<>());

		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> node.apply(state));
		assertEquals("金融能力未授权，禁止执行金融指标计算: agentId=5", exception.getMessage());
	}

	@Test
	void apply_rejectsMissingAgentId() {
		Plan plan = financialPlan();
		Map<String, Object> values = new HashMap<>();
		values.put(PLAN_CURRENT_STEP, 1);
		values.put(PLANNER_NODE_OUTPUT, TestFixtures.planToJson(plan));
		values.put(SQL_EXECUTE_NODE_OUTPUT, new HashMap<>());
		OverAllState state = TestFixtures.createStateWith(values);

		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> node.apply(state));
		assertEquals("Agent ID cannot be empty.", exception.getMessage());
	}

	@Test
	void apply_rejectsNonFinancialStep() {
		Plan plan = TestFixtures.createPlan("sql plan", TestFixtures.createSqlStep(1, "查询"),
				TestFixtures.createReportStep(2, "总结"));
		OverAllState state = stateWith(plan, 1, new HashMap<>());

		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> node.apply(state));
		assertEquals("当前执行步骤不是金融指标计算步骤: " + SQL_GENERATE_NODE, exception.getMessage());
	}

	@Test
	void apply_rejectsStepWithoutParameters() {
		ExecutionStep broken = new ExecutionStep();
		broken.setStep(1);
		broken.setToolToUse(FINANCIAL_METRIC_NODE);
		Plan plan = TestFixtures.createPlan("broken", broken, TestFixtures.createReportStep(2, "总结"));
		OverAllState state = stateWith(plan, 1, new HashMap<>());

		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> node.apply(state));
		assertEquals("金融指标执行步骤缺少参数", exception.getMessage());
	}

	@Test
	void apply_doesNotAdvanceTheStepWhenCalculationFails() {
		when(financialMetricService.calculate(eq(AGENT_ID_VALUE), any(FinancialMetricRequest.class), anyString()))
			.thenThrow(new IllegalStateException("金融计算结果为空: 授权范围内没有可用交易记录（EMPTY_INPUT）"));
		OverAllState state = stateWith(financialPlan(), 1, new HashMap<>());

		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> node.apply(state));
		assertEquals("金融计算结果为空: 授权范围内没有可用交易记录（EMPTY_INPUT）", exception.getMessage());
	}

}
