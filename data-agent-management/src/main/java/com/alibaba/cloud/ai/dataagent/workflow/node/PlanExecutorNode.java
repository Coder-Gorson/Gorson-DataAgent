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

import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricRequest;
import com.alibaba.cloud.ai.dataagent.dto.planner.ExecutionStep;
import com.alibaba.cloud.ai.dataagent.dto.planner.Plan;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.util.JsonUtil;
import com.alibaba.cloud.ai.dataagent.util.PlanProcessUtil;
import com.alibaba.cloud.ai.dataagent.util.StateUtil;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.alibaba.cloud.ai.dataagent.constant.Constant.*;

/**
 * Plan execution and validation node, decides next execution node based on plan, and
 * validates before execution.
 *
 * @author zhangshenghang
 */
@Slf4j
@Component
@AllArgsConstructor
public class PlanExecutorNode implements NodeAction {

	// Supported node types
	private static final Set<String> SUPPORTED_NODES = Set.of(SQL_GENERATE_NODE, PYTHON_GENERATE_NODE,
			REPORT_GENERATOR_NODE, FINANCIAL_METRIC_NODE);

	/**
	 * Fields allowed inside the structured {@code financial_metrics} parameter object of
	 * the controlled financial POC protocol.
	 */
	private static final Set<String> ALLOWED_FINANCIAL_METRIC_FIELDS = Set.of("metric_codes", "period", "scope",
			"currency", "fixture_id");

	/**
	 * Operating cash flow metrics are only meaningful as the complete M011/M012/M013 trio
	 * (M013 alone stays valid as the S4 single-metric net cash flow request).
	 */
	private static final List<String> OPERATING_METRIC_CODES = List.of(FinancialMetricRequest.M011,
			FinancialMetricRequest.M012, FinancialMetricRequest.M013);

	private final FinancialPocProperties financialPocProperties;

	@Override
	public Map<String, Object> apply(OverAllState state) throws Exception {
		// TODO 待优化，校验应该在生成计划之后而不是这里，这里导致每次运行一个计划都校验一次
		// 1. Validate the Plan
		Plan plan;
		try {
			plan = PlanProcessUtil.getPlan(state);
		}
		catch (Exception e) {
			log.error("Plan validation failed due to a parsing error.", e);
			return buildValidationResult(state, false,
					"Validation failed: The plan is not a valid JSON structure. Error: " + e.getMessage());
		}

		// Validate execution plan structure
		if (!validateExecutionPlanStructure(plan)) {
			return buildValidationResult(state, false,
					"Validation failed: The generated plan is empty or has no execution steps.");
		}

		// Validate financial plan constraints (POC): capability, single financial step,
		// no Python, contiguous steps and report as last step
		String financialValidationResult = validateFinancialPlan(state, plan);
		if (financialValidationResult != null) {
			return buildValidationResult(state, false, financialValidationResult);
		}

		// Validate each execution step
		for (ExecutionStep step : plan.getExecutionPlan()) {
			String validationResult = validateExecutionStep(step);
			if (validationResult != null) {
				return buildValidationResult(state, false, validationResult);
			}
		}

		log.info("Plan validation successful.");
		// 2. If开启人工复核，则在执行前暂停，跳转到human_feedback节点
		Boolean humanReviewEnabled = state.value(HUMAN_REVIEW_ENABLED, false);
		if (Boolean.TRUE.equals(humanReviewEnabled)) {
			log.info("Human review enabled: routing to human_feedback node");
			return Map.of(PLAN_VALIDATION_STATUS, true, PLAN_NEXT_NODE, HUMAN_FEEDBACK_NODE);
		}

		int currentStep = PlanProcessUtil.getCurrentStepNumber(state);
		List<ExecutionStep> executionPlan = plan.getExecutionPlan();

		boolean isOnlyNl2Sql = state.value(IS_ONLY_NL2SQL, false);

		// Check if the plan is completed
		if (currentStep > executionPlan.size()) {
			log.info("Plan completed, current step: {}, total steps: {}", currentStep, executionPlan.size());
			return Map.of(PLAN_CURRENT_STEP, 1, PLAN_NEXT_NODE, isOnlyNl2Sql ? StateGraph.END : REPORT_GENERATOR_NODE,
					PLAN_VALIDATION_STATUS, true);
		}

		// Get current step and determine next node
		ExecutionStep executionStep = executionPlan.get(currentStep - 1);
		String toolToUse = executionStep.getToolToUse();

		return determineNextNode(toolToUse);
	}

	/**
	 * Determine the next node to execute
	 */
	private Map<String, Object> determineNextNode(String toolToUse) {
		if (SUPPORTED_NODES.contains(toolToUse)) {
			log.info("Determined next execution node: {}", toolToUse);
			return Map.of(PLAN_NEXT_NODE, toolToUse, PLAN_VALIDATION_STATUS, true);
		}
		else if (HUMAN_FEEDBACK_NODE.equals(toolToUse)) {
			log.info("Determined next execution node: {}", toolToUse);
			return Map.of(PLAN_NEXT_NODE, toolToUse, PLAN_VALIDATION_STATUS, true);
		}
		else {
			// This case should ideally not be reached if validation is done correctly
			// before.
			return Map.of(PLAN_VALIDATION_STATUS, false, PLAN_VALIDATION_ERROR, "Unsupported node type: " + toolToUse);
		}
	}

	/**
	 * Validate the execution plan structure
	 */
	private boolean validateExecutionPlanStructure(Plan plan) {
		return plan != null && plan.getExecutionPlan() != null && !plan.getExecutionPlan().isEmpty();
	}

	/**
	 * Validate the financial POC constraints of a plan. Normal SQL/Python/Report plans
	 * return {@code null} without any financial capability requirement.
	 * @return error message if validation fails, null if validation passes
	 */
	private String validateFinancialPlan(OverAllState state, Plan plan) {
		String planOutput;
		try {
			planOutput = StateUtil.getStringValue(state, PLANNER_NODE_OUTPUT);
		}
		catch (Exception e) {
			// Plan parsing errors are already handled by the caller.
			return null;
		}

		String strictnessError = validateFinancialMetricsJsonStrictness(planOutput);
		if (strictnessError != null) {
			return strictnessError;
		}

		List<ExecutionStep> steps = plan.getExecutionPlan();
		boolean hasFinancialStep = steps.stream()
			.anyMatch(step -> FINANCIAL_METRIC_NODE.equals(step.getToolToUse()));
		if (!hasFinancialStep) {
			return null;
		}

		Long agentId = resolveAgentId(state);
		if (agentId == null || !financialPocProperties.isFinancialCapabilityAllowed(agentId)) {
			return "Validation failed: Financial capability is not enabled for this Agent, financial plans are rejected.";
		}
		if (Boolean.TRUE.equals(state.value(IS_ONLY_NL2SQL, false))) {
			return "Validation failed: Financial plans are not allowed in NL2SQL-only mode.";
		}

		int financialStepCount = 0;
		for (int i = 0; i < steps.size(); i++) {
			ExecutionStep step = steps.get(i);
			if (step.getStep() != i + 1) {
				return "Validation failed: Financial plan steps must be contiguous starting at 1, but step "
						+ step.getStep() + " is at position " + (i + 1) + ".";
			}
			if (PYTHON_GENERATE_NODE.equals(step.getToolToUse())) {
				return "Validation failed: Financial plans must not mix Python steps.";
			}
			if (FINANCIAL_METRIC_NODE.equals(step.getToolToUse())) {
				financialStepCount++;
			}
		}

		if (financialStepCount != 1) {
			return "Validation failed: A financial plan must contain exactly one FINANCIAL_METRIC_NODE step, found "
					+ financialStepCount + ".";
		}
		if (!REPORT_GENERATOR_NODE.equals(steps.get(steps.size() - 1).getToolToUse())) {
			return "Validation failed: The last step of a financial plan must be REPORT_GENERATOR_NODE.";
		}
		return null;
	}

	/**
	 * Reject unknown fields inside the structured financial_metrics parameter object,
	 * independent of the global Jackson configuration.
	 * @return error message if validation fails, null if validation passes
	 */
	private String validateFinancialMetricsJsonStrictness(String planOutput) {
		try {
			JsonNode root = JsonUtil.getObjectMapper().readTree(planOutput);
			JsonNode steps = root.path("execution_plan");
			if (!steps.isArray()) {
				return null;
			}
			for (JsonNode step : steps) {
				JsonNode financialMetrics = step.path("tool_parameters").path("financial_metrics");
				if (!financialMetrics.isObject()) {
					continue;
				}
				Iterator<String> fieldNames = financialMetrics.fieldNames();
				while (fieldNames.hasNext()) {
					String fieldName = fieldNames.next();
					if (!ALLOWED_FINANCIAL_METRIC_FIELDS.contains(fieldName)) {
						return "Validation failed: financial_metrics contains unknown field '" + fieldName + "'.";
					}
				}
			}
		}
		catch (Exception e) {
			// Malformed JSON is reported by the regular plan parsing path.
			return null;
		}
		return null;
	}

	private Long resolveAgentId(OverAllState state) {
		try {
			String agentId = StateUtil.getStringValue(state, AGENT_ID);
			return StringUtils.hasText(agentId) ? Long.valueOf(agentId) : null;
		}
		catch (Exception e) {
			return null;
		}
	}

	/**
	 * Validate a single execution step
	 * @return error message if validation fails, null if validation passes
	 */
	private String validateExecutionStep(ExecutionStep step) {
		// Validate tool name
		if (step.getToolToUse() == null || !SUPPORTED_NODES.contains(step.getToolToUse())) {
			return "Validation failed: Plan contains an invalid tool name: '" + step.getToolToUse() + "' in step "
					+ step.getStep();
		}

		// Validate tool parameters
		if (step.getToolParameters() == null) {
			return "Validation failed: Tool parameters are missing for step " + step.getStep();
		}

		// Validate specific parameters based on node type
		switch (step.getToolToUse()) {
			case SQL_GENERATE_NODE:
				if (!StringUtils.hasText(step.getToolParameters().getInstruction())) {
					return "Validation failed: SQL generation node is missing description in step " + step.getStep();
				}
				break;

			case PYTHON_GENERATE_NODE:
				if (!StringUtils.hasText(step.getToolParameters().getInstruction())) {
					return "Validation failed: Python generation node is missing instruction in step " + step.getStep();
				}
				break;

			case REPORT_GENERATOR_NODE:
				if (!StringUtils.hasText(step.getToolParameters().getSummaryAndRecommendations())) {
					return "Validation failed: Report generation node is missing summary_and_recommendations in step "
							+ step.getStep();
				}
				break;

			case FINANCIAL_METRIC_NODE:
				String financialMetricError = validateFinancialMetricParameters(step);
				if (financialMetricError != null) {
					return financialMetricError;
				}
				break;

			default:
				// This should not happen due to the earlier validation
				break;
		}

		return null; // Validation passed
	}

	private String validateFinancialMetricParameters(ExecutionStep step) {
		FinancialMetricRequest request = step.getToolParameters().getFinancialMetrics();
		if (request == null) {
			return "Validation failed: Financial metric node is missing financial_metrics in step " + step.getStep();
		}

		List<String> metricCodes = request.getMetricCodes();
		if (metricCodes == null || metricCodes.isEmpty()) {
			return "Validation failed: financial_metrics.metric_codes is empty in step " + step.getStep();
		}

		Set<String> uniqueMetricCodes = new LinkedHashSet<>();
		for (String metricCode : metricCodes) {
			if (!StringUtils.hasText(metricCode)) {
				return "Validation failed: financial_metrics.metric_codes contains a blank value in step "
						+ step.getStep();
			}
			if (!FinancialMetricRequest.SUPPORTED_METRIC_CODES.contains(metricCode)) {
				return "Validation failed: Unknown financial metric '" + metricCode + "' in step " + step.getStep();
			}
			if (!uniqueMetricCodes.add(metricCode)) {
				return "Validation failed: Duplicate financial metric '" + metricCode + "' in step " + step.getStep();
			}
			if (!financialPocProperties.getMetricCodes().contains(metricCode)) {
				return "Validation failed: Financial metric '" + metricCode
						+ "' is not allowed by the server authorization in step " + step.getStep();
			}
		}

		boolean hasOperating = metricCodes.stream().anyMatch(OPERATING_METRIC_CODES::contains);
		boolean hasAllOperating = uniqueMetricCodes.containsAll(OPERATING_METRIC_CODES);
		boolean m013Alone = uniqueMetricCodes.size() == 1 && uniqueMetricCodes.contains(FinancialMetricRequest.M013);
		if (hasOperating && !hasAllOperating && !m013Alone) {
			return "Validation failed: Operating cash flow metrics must include M011, M012 and M013 together (or request M013 alone) in step "
					+ step.getStep();
		}

		String fieldError = validateFinancialScopeField("period", request.getPeriod(),
				financialPocProperties.getPeriod(), step.getStep());
		if (fieldError != null) {
			return fieldError;
		}
		fieldError = validateFinancialScopeField("scope", request.getScope(), financialPocProperties.getScope(),
				step.getStep());
		if (fieldError != null) {
			return fieldError;
		}
		fieldError = validateFinancialScopeField("currency", request.getCurrency(), financialPocProperties.getCurrency(),
				step.getStep());
		if (fieldError != null) {
			return fieldError;
		}
		return validateFinancialScopeField("fixture_id", request.getFixtureId(), financialPocProperties.getFixtureId(),
				step.getStep());
	}

	private String validateFinancialScopeField(String fieldName, String requested, String authorized, int step) {
		if (StringUtils.hasText(requested) && !requested.equals(authorized)) {
			return "Validation failed: financial_metrics " + fieldName + " '" + requested
					+ "' does not match the authorized value '" + authorized + "' in step " + step;
		}
		return null;
	}

	private Map<String, Object> buildValidationResult(OverAllState state, boolean isValid, String errorMessage) {
		if (isValid) {
			return Map.of(PLAN_VALIDATION_STATUS, true);
		}
		else {
			// When validation fails, increment the repair count here.
			int repairCount = StateUtil.getObjectValue(state, PLAN_REPAIR_COUNT, Integer.class, 0);
			return Map.of(PLAN_VALIDATION_STATUS, false, PLAN_VALIDATION_ERROR, errorMessage, PLAN_REPAIR_COUNT,
					repairCount + 1);
		}
	}

}
