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
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_EXECUTE_NODE_OUTPUT;

import com.alibaba.cloud.ai.dataagent.bo.schema.DisplayStyleBO;
import com.alibaba.cloud.ai.dataagent.bo.schema.ResultBO;
import com.alibaba.cloud.ai.dataagent.bo.schema.ResultSetBO;
import com.alibaba.cloud.ai.dataagent.dto.planner.ExecutionStep;
import com.alibaba.cloud.ai.dataagent.dto.planner.Plan;
import com.alibaba.cloud.ai.dataagent.enums.TextType;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.service.financial.FinancialMetricService;
import com.alibaba.cloud.ai.dataagent.service.financial.FinancialMetricService.FinancialCalculation;
import com.alibaba.cloud.ai.dataagent.util.ChatResponseUtil;
import com.alibaba.cloud.ai.dataagent.util.FinancialResultAdapter;
import com.alibaba.cloud.ai.dataagent.util.FluxUtil;
import com.alibaba.cloud.ai.dataagent.util.JsonUtil;
import com.alibaba.cloud.ai.dataagent.util.PlanProcessUtil;
import com.alibaba.cloud.ai.dataagent.util.StateUtil;
import com.alibaba.cloud.ai.graph.GraphResponse;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.alibaba.cloud.ai.graph.streaming.StreamingOutput;
import java.util.HashMap;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Financial metric node of the POC.
 *
 * <p>
 * The node is registered as a normal graph node and invoked through the original
 * PlanExecutor routing. It reads the structured {@code financial_metrics} parameters from
 * the current execution step, revalidates the server-side authorization, calculates the
 * metrics with {@link FinancialMetricService}, converts the verified values into the
 * existing {@code step_N} result structure and advances the plan step index in the same
 * result batch. Only verified results are ever written to the graph state; a failed
 * calculation emits an error and never advances the step or stores a partial result.
 *
 * @author Gorson POC
 */
@Slf4j
@Component
@AllArgsConstructor
public class FinancialMetricNode implements NodeAction {

	private final FinancialMetricService financialMetricService;

	private final FinancialPocProperties financialPocProperties;

	@Override
	public Map<String, Object> apply(OverAllState state) throws Exception {
		Integer currentStep = PlanProcessUtil.getCurrentStepNumber(state);
		Plan plan = PlanProcessUtil.getPlan(state);
		ExecutionStep executionStep = PlanProcessUtil.getCurrentExecutionStep(plan, currentStep);
		if (executionStep == null || executionStep.getToolParameters() == null) {
			throw new IllegalStateException("金融指标执行步骤缺少参数");
		}
		if (!FINANCIAL_METRIC_NODE.equals(executionStep.getToolToUse())) {
			throw new IllegalStateException("当前执行步骤不是金融指标计算步骤: " + executionStep.getToolToUse());
		}
		Long agentId = resolveAgentId(state);
		if (!financialPocProperties.isFinancialCapabilityAllowed(agentId)) {
			throw new IllegalStateException("金融能力未授权，禁止执行金融指标计算: agentId=" + agentId);
		}
		String planHash = FinancialMetricService.calculatePlanHash(plan);
		FinancialCalculation calculation = financialMetricService.calculate(agentId,
				executionStep.getToolParameters().getFinancialMetrics(), planHash);
		FinancialResultAdapter.validateMetrics(calculation.results());
		String stepResultJson = FinancialResultAdapter.toStepResultJson(calculation.results());
		ResultSetBO resultSetBO = FinancialResultAdapter.toResultSetBO(calculation.results());
		Map<String, Object> result = new HashMap<>();
		result.put(SQL_EXECUTE_NODE_OUTPUT, mergeStepResult(state, currentStep, stepResultJson));
		result.put(PLAN_CURRENT_STEP, currentStep + 1);
		Flux<ChatResponse> displayFlux = Flux.concat(
				Flux.just(ChatResponseUtil.createResponse("开始执行金融指标计算..."),
						ChatResponseUtil.createResponse("金融指标计算完成，结果已写入计划步骤")),
				resultPayloadResponses(resultSetBO));
		Flux<GraphResponse<StreamingOutput>> generator = FluxUtil.createStreamingGeneratorWithMessages(this.getClass(),
				state, content -> result, displayFlux);
		return Map.of(FINANCIAL_METRIC_NODE_OUTPUT, generator);
	}

	@SuppressWarnings("unchecked")
	private Map<String, String> mergeStepResult(OverAllState state, Integer currentStep, String stepResultJson) {
		Map<String, String> existingResults = StateUtil.getObjectValue(state, SQL_EXECUTE_NODE_OUTPUT, Map.class,
				new HashMap<>());
		return PlanProcessUtil.addStepResult(existingResults, currentStep, stepResultJson);
	}

	private Flux<ChatResponse> resultPayloadResponses(ResultSetBO resultSetBO) {
		return Mono
			.fromCallable(() -> JsonUtil.getObjectMapper()
				.writeValueAsString(ResultBO.builder().resultSet(resultSetBO).displayStyle(tableDisplayStyle()).build()))
			.flatMapMany(
					strResultJson -> Flux.just(ChatResponseUtil.createPureResponse(TextType.RESULT_SET.getStartSign()),
							ChatResponseUtil.createPureResponse(strResultJson),
							ChatResponseUtil.createPureResponse(TextType.RESULT_SET.getEndSign())));
	}

	private DisplayStyleBO tableDisplayStyle() {
		DisplayStyleBO displayStyle = new DisplayStyleBO();
		displayStyle.setType("table");
		return displayStyle;
	}

	private Long resolveAgentId(OverAllState state) {
		String agentIdStr = StateUtil.getStringValue(state, AGENT_ID, null);
		if (StringUtils.isBlank(agentIdStr)) {
			throw new IllegalStateException("Agent ID cannot be empty.");
		}
		try {
			return Long.valueOf(agentIdStr);
		}
		catch (NumberFormatException ex) {
			throw new IllegalArgumentException("Agent ID 非法: " + agentIdStr, ex);
		}
	}

}
