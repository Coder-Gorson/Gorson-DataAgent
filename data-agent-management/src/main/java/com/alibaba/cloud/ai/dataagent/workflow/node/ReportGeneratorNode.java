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
import com.alibaba.cloud.ai.dataagent.entity.UserPromptConfig;
import com.alibaba.cloud.ai.dataagent.enums.TextType;
import com.alibaba.cloud.ai.dataagent.prompt.PromptHelper;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.service.financial.FinancialMetricService;
import com.alibaba.cloud.ai.dataagent.service.llm.LlmService;
import com.alibaba.cloud.ai.dataagent.service.prompt.UserPromptService;
import com.alibaba.cloud.ai.dataagent.util.ChatResponseUtil;
import com.alibaba.cloud.ai.dataagent.util.FinancialResultAdapter;
import com.alibaba.cloud.ai.dataagent.util.FluxUtil;
import com.alibaba.cloud.ai.dataagent.util.StateUtil;
import com.alibaba.cloud.ai.graph.GraphResponse;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.alibaba.cloud.ai.graph.streaming.StreamingOutput;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.alibaba.cloud.ai.dataagent.constant.Constant.*;

/**
 * Report generation node that creates comprehensive analysis reports based on execution
 * results.
 *
 * This node is responsible for: - Generating detailed analysis reports from SQL execution
 * results - Summarizing data insights and findings - Providing comprehensive answers to
 * user queries - Creating structured final output for users
 *
 * @author zhangshenghang
 */
@Slf4j
@Component
public class ReportGeneratorNode implements NodeAction {

	/**
	 * Rendering protocol appended to the report instruction of a financial plan. The
	 * model only organizes the report and references authorized metrics; the Java side
	 * replaces the references, renders the amounts and the evidence table.
	 */
	private static final String FINANCIAL_REPORT_CONTRACT = """

			## 金融报告渲染协议（必须遵守）

			- 正文中每个金融指标金额必须写成占位符，例如 {{metric:M011}}，占位符会替换为已验证金额，不得在其前后拼接其他数字或换算单位。
			- 必须引用本次计划授权的全部指标，每个指标至少引用一次；缺失任何一个已计算指标都会导致报告失败。
			- 正文不得出现任何其他货币金额：不得使用阿拉伯数字金额、中文数字金额（如"一百五十万"）、万元/亿元换算、四舍五入、估算、区间或合计。
			- 指标金额可能为负数（例如经营活动净现金流为负数），必须如实描述方向和正负，不得与已验证数值矛盾，不得编造趋势或原因。
			- 不要输出指标表格和证据表格，Java 会在正文后确定性追加。
			- 结论只能基于已验证指标结果，不得推测原因或趋势。
			""";

	private static final Duration FINANCIAL_REPORT_TIMEOUT = Duration.ofSeconds(600);

	private final LlmService llmService;

	private final BeanOutputConverter<Plan> converter;

	private final UserPromptService promptConfigService;

	private final FinancialMetricService financialMetricService;

	private final FinancialPocProperties financialPocProperties;

	public ReportGeneratorNode(LlmService llmService, UserPromptService promptConfigService,
			FinancialMetricService financialMetricService, FinancialPocProperties financialPocProperties) {
		this.llmService = llmService;
		this.converter = new BeanOutputConverter<>(new ParameterizedTypeReference<>() {
		});
		this.promptConfigService = promptConfigService;
		this.financialMetricService = financialMetricService;
		this.financialPocProperties = financialPocProperties;
	}

	@Override
	public Map<String, Object> apply(OverAllState state) throws Exception {

		// Get necessary input parameters
		String plannerNodeOutput = StateUtil.getStringValue(state, PLANNER_NODE_OUTPUT);
		String userInput = StateUtil.getCanonicalQuery(state);
		Integer currentStep = StateUtil.getObjectValue(state, PLAN_CURRENT_STEP, Integer.class, 1);
		@SuppressWarnings("unchecked")
		HashMap<String, String> executionResults = StateUtil.getObjectValue(state, SQL_EXECUTE_NODE_OUTPUT,
				HashMap.class, new HashMap<>());

		// Parse plan and get current step
		Plan plan = converter.convert(plannerNodeOutput);
		ExecutionStep executionStep = getCurrentExecutionStep(plan, currentStep);
		String summaryAndRecommendations = executionStep.getToolParameters().getSummaryAndRecommendations();

		// Get agent id from state
		String agentIdStr = StateUtil.getStringValue(state, AGENT_ID);
		Long agentId = null;
		try {
			if (agentIdStr != null) {
				agentId = Long.parseLong(agentIdStr);
			}
		}
		catch (NumberFormatException ignore) {
			// ignore parse error, treat as global config
		}

		// Financial plans keep the same main chain (plan parsing, LLM call, SSE output,
		// state write-back) but validate and render the report deterministically.
		if (isFinancialPlan(plan)) {
			return applyFinancialReport(userInput, plan, executionResults, summaryAndRecommendations, agentId, state);
		}

		// Generate report streaming flux
		Flux<ChatResponse> reportGenerationFlux = generateReport(userInput, plan, executionResults,
				summaryAndRecommendations, agentId);

		TextType reportTextType = TextType.MARK_DOWN;

		// Use utility class to create streaming generator with content collection
		Flux<GraphResponse<StreamingOutput>> generator = FluxUtil.createStreamingGeneratorWithMessages(this.getClass(),
				state, "开始生成报告...", "报告生成完成！", reportContent -> {
					log.debug("Generated report content: {}", reportContent);
					return buildResultMap(reportContent);
				},
				Flux.concat(Flux.just(ChatResponseUtil.createPureResponse(reportTextType.getStartSign())),
						reportGenerationFlux,
						Flux.just(ChatResponseUtil.createPureResponse(reportTextType.getEndSign()))));

		return Map.of(RESULT, generator);
	}

	private boolean isFinancialPlan(Plan plan) {
		List<ExecutionStep> steps = plan.getExecutionPlan();
		return steps != null && steps.stream().anyMatch(step -> FINANCIAL_METRIC_NODE.equals(step.getToolToUse()));
	}

	/**
	 * Financial report path: revalidate plan/authorization/input fingerprints, buffer the
	 * model draft, strictly replace the metric references, bind every monetary value and
	 * append the deterministic metric/evidence tables. Only a validated report is
	 * streamed and written back; any validation failure aborts the report.
	 */
	private Map<String, Object> applyFinancialReport(String userInput, Plan plan,
			HashMap<String, String> executionResults, String summaryAndRecommendations, Long agentId,
			OverAllState fluxState) {
		if (agentId == null || !financialPocProperties.isFinancialCapabilityAllowed(agentId)) {
			throw new IllegalStateException("金融报告重新授权失败: 金融能力未启用或 Agent 未获授权");
		}

		List<Map<String, String>> rows = revalidateFinancialState(plan, executionResults, agentId);

		String analysisStepsAndData = buildFinancialAnalysisContext(plan, executionResults);
		String financialSummary = summaryAndRecommendations + FINANCIAL_REPORT_CONTRACT;
		String userRequirementsAndPlan = buildUserRequirementsAndPlan(userInput, plan);
		List<UserPromptConfig> optimizationConfigs = promptConfigService.getOptimizationConfigs("report-generator",
				agentId);
		String reportPrompt = PromptHelper.buildReportGeneratorPromptWithOptimization(userRequirementsAndPlan,
				analysisStepsAndData, financialSummary, optimizationConfigs);
		log.debug("Financial report prompt: \n {} \n", reportPrompt);

		String draft = generateBufferedDraft(reportPrompt);
		// Strict draft validation (placeholders only, no unbound/converted/Chinese
		// amounts, no contradictory claims) followed by deterministic replacement.
		String replaced = FinancialResultAdapter.renderValidatedReport(draft, rows);
		String finalReport = replaced + "\n\n" + FinancialResultAdapter.buildMetricSection(rows);

		TextType reportTextType = TextType.MARK_DOWN;
		Flux<ChatResponse> reportFlux = Flux.just(ChatResponseUtil.createResponse(finalReport));
		Flux<GraphResponse<StreamingOutput>> generator = FluxUtil.createStreamingGeneratorWithMessages(this.getClass(),
				fluxState, "开始生成金融报告（结果校验中）...", "金融报告生成完成！", content -> {
					log.debug("Generated financial report content: {}", content);
					return buildResultMap(content);
				},
				Flux.concat(Flux.just(ChatResponseUtil.createPureResponse(reportTextType.getStartSign())), reportFlux,
						Flux.just(ChatResponseUtil.createPureResponse(reportTextType.getEndSign()))));

		return Map.of(RESULT, generator);
	}

	private Map<String, Object> buildResultMap(String reportContent) {
		Map<String, Object> result = new HashMap<>();
		result.put(RESULT, reportContent);
		result.put(SQL_EXECUTE_NODE_OUTPUT, null);
		result.put(PLAN_CURRENT_STEP, null);
		result.put(PLANNER_NODE_OUTPUT, null);
		return result;
	}

	/**
	 * Buffer the model draft of a financial report. The draft is never streamed before it
	 * passes the deterministic validation.
	 */
	private String generateBufferedDraft(String reportPrompt) {
		List<ChatResponse> responses;
		try {
			responses = llmService.callUser(reportPrompt).collectList().block(FINANCIAL_REPORT_TIMEOUT);
		}
		catch (Exception ex) {
			throw new IllegalStateException("金融报告生成失败: " + ex.getMessage(), ex);
		}
		if (responses == null || responses.isEmpty()) {
			throw new IllegalStateException("金融报告生成失败: 模型返回空结果");
		}
		StringBuilder draft = new StringBuilder();
		for (ChatResponse response : responses) {
			String text = ChatResponseUtil.getText(response);
			if (text != null) {
				draft.append(text);
			}
		}
		if (!StringUtils.hasText(draft.toString())) {
			throw new IllegalStateException("金融报告生成失败: 模型返回空文本");
		}
		return draft.toString();
	}

	/**
	 * Revalidate the plan position, the server-side authorization, the plan fingerprint
	 * and the input fingerprint before using any financial result restored from a
	 * checkpoint, then recompute the metrics and require the stored rows to match.
	 * @return fresh verified rows used for rendering
	 */
	private List<Map<String, String>> revalidateFinancialState(Plan plan, HashMap<String, String> executionResults,
			Long agentId) {
		List<ExecutionStep> steps = plan.getExecutionPlan();
		int financialIndex = -1;
		int financialStepCount = 0;
		for (int i = 0; i < steps.size(); i++) {
			if (FINANCIAL_METRIC_NODE.equals(steps.get(i).getToolToUse())) {
				financialIndex = i;
				financialStepCount++;
			}
		}
		if (financialStepCount != 1 || financialIndex < 0) {
			throw new IllegalStateException("金融报告计划非法: 必须包含且仅包含一个金融步骤");
		}
		ExecutionStep financialStep = steps.get(financialIndex);
		if (financialStep.getStep() != financialIndex + 1) {
			throw new IllegalStateException("金融计划指纹不一致: 金融步骤位置变化，禁止使用陈旧金融结果");
		}
		String stepKey = "step_" + (financialIndex + 1);
		String storedStepJson = executionResults.get(stepKey);
		if (!StringUtils.hasText(storedStepJson)) {
			throw new IllegalStateException("金融报告缺少已验证的金融结果: " + stepKey);
		}

		List<Map<String, String>> storedRows = FinancialResultAdapter.extractRows(storedStepJson);
		FinancialResultAdapter.validateForReport(storedRows);

		String planHash = FinancialMetricService.calculatePlanHash(plan);
		if (!StringUtils.hasText(planHash)) {
			throw new IllegalStateException("金融计划指纹计算失败");
		}
		FinancialMetricRequest request = financialStep.getToolParameters() == null ? null
				: financialStep.getToolParameters().getFinancialMetrics();
		if (request == null) {
			throw new IllegalStateException("金融报告缺少 financial_metrics 参数");
		}

		FinancialMetricService.LoadedFinancialInput input = financialMetricService.loadInput(agentId);
		String inputHash = financialMetricService.calculateInputHash(input, request);
		for (Map<String, String> row : storedRows) {
			if (!planHash.equals(row.get(FinancialResultAdapter.COLUMN_PLAN_HASH))) {
				throw new IllegalStateException("金融计划指纹不一致: 计划已变化，禁止使用陈旧金融结果");
			}
			if (!inputHash.equals(row.get(FinancialResultAdapter.COLUMN_INPUT_HASH))) {
				throw new IllegalStateException("金融输入指纹不一致: 授权数据已变化，请重新发起分析");
			}
		}

		// Recompute from the freshly loaded data and require the stored rows to match the
		// verified values, so a stale or tampered checkpoint can never reach the report.
		FinancialMetricService.FinancialCalculation recalculated = financialMetricService.compute(request, input,
				planHash);
		FinancialResultAdapter.validateMetrics(recalculated.results());
		List<Map<String, String>> freshRows = FinancialResultAdapter
			.extractRows(FinancialResultAdapter.toStepResultJson(recalculated.results()));
		assertFinancialResultsMatch(storedRows, freshRows);
		return freshRows;
	}

	private void assertFinancialResultsMatch(List<Map<String, String>> storedRows,
			List<Map<String, String>> freshRows) {
		if (storedRows.size() != freshRows.size()) {
			throw new IllegalStateException("金融结果指纹不一致: 指标数量变化");
		}
		Map<String, Map<String, String>> freshByCode = new HashMap<>();
		for (Map<String, String> row : freshRows) {
			freshByCode.put(row.get(FinancialResultAdapter.COLUMN_METRIC_CODE), row);
		}
		for (Map<String, String> stored : storedRows) {
			String code = stored.get(FinancialResultAdapter.COLUMN_METRIC_CODE);
			Map<String, String> fresh = freshByCode.get(code);
			if (fresh == null) {
				throw new IllegalStateException("金融结果指纹不一致: 指标 " + code + " 不存在");
			}
			for (String column : List.of(FinancialResultAdapter.COLUMN_VALUE,
					FinancialResultAdapter.COLUMN_EVIDENCE_IDS, FinancialResultAdapter.COLUMN_INPUT_HASH,
					FinancialResultAdapter.COLUMN_PLAN_HASH)) {
				if (!StringUtils.hasText(stored.get(column)) || !stored.get(column).equals(fresh.get(column))) {
					throw new IllegalStateException(
							"金融结果指纹不一致: 指标 " + code + " 的 " + column + " 与重新计算的结果不符");
				}
			}
		}
	}

	/**
	 * Build the analysis context of a financial plan. Financial amounts are intentionally
	 * not exposed to the model: they are rendered by the Java side from the verified
	 * rows.
	 */
	private String buildFinancialAnalysisContext(Plan plan, HashMap<String, String> executionResults) {
		StringBuilder sb = new StringBuilder();
		sb.append("## 数据执行结果\n");
		List<ExecutionStep> executionPlan = plan.getExecutionPlan();
		for (int i = 0; i < executionPlan.size(); i++) {
			ExecutionStep step = executionPlan.get(i);
			String stepKey = "step_" + (i + 1);
			if (FINANCIAL_METRIC_NODE.equals(step.getToolToUse())) {
				FinancialMetricRequest request = step.getToolParameters() == null ? null
						: step.getToolParameters().getFinancialMetrics();
				List<String> metricCodes = request == null || request.getMetricCodes() == null ? new ArrayList<>()
						: request.getMetricCodes();
				sb.append("### ").append(stepKey).append(" (FINANCIAL_METRIC_NODE)\n");
				sb.append("**指标编码**: ").append(String.join("、", metricCodes)).append("\n");
				sb.append("**金额**: 已由 Java 从受控数据确定性计算并验证，正文中不得出现具体金额，必须使用占位符。\n\n");
				continue;
			}
			String stepResult = executionResults.get(stepKey);
			String analysisResult = executionResults.get(stepKey + "_analysis");
			if (!StringUtils.hasText(stepResult) && !StringUtils.hasText(analysisResult)) {
				continue;
			}
			sb.append("### ").append(stepKey).append("\n");
			sb.append("**步骤编号**: ").append(step.getStep()).append("\n");
			sb.append("**使用工具**: ").append(step.getToolToUse()).append("\n");
			if (step.getToolParameters() != null && StringUtils.hasText(step.getToolParameters().getInstruction())) {
				sb.append("**参数描述**: ").append(step.getToolParameters().getInstruction()).append("\n");
			}
			if (StringUtils.hasText(stepResult)) {
				sb.append("**执行结果**: \n```json\n").append(stepResult).append("\n```\n\n");
			}
			if (StringUtils.hasText(analysisResult)) {
				sb.append("**Python 分析结果**: ").append(analysisResult).append("\n\n");
			}
		}
		return sb.toString();
	}

	/**
	 * Gets the current execution step from the plan.
	 */
	private ExecutionStep getCurrentExecutionStep(Plan plan, Integer currentStep) {
		List<ExecutionStep> executionPlan = plan.getExecutionPlan();
		if (executionPlan == null || executionPlan.isEmpty()) {
			throw new IllegalStateException("Execution plan is empty");
		}

		int stepIndex = currentStep - 1;
		if (stepIndex < 0 || stepIndex >= executionPlan.size()) {
			throw new IllegalStateException("Current step index out of range: " + stepIndex);
		}

		return executionPlan.get(stepIndex);
	}

	/**
	 * Generates the analysis report.
	 */
	private Flux<ChatResponse> generateReport(String userInput, Plan plan, HashMap<String, String> executionResults,
			String summaryAndRecommendations, Long agentId) {
		// Build user requirements and plan description
		String userRequirementsAndPlan = buildUserRequirementsAndPlan(userInput, plan);

		// Build analysis steps and data results description
		String analysisStepsAndData = buildAnalysisStepsAndData(plan, executionResults);

		// Get optimization configs if available (优先按智能体加载)
		List<UserPromptConfig> optimizationConfigs = promptConfigService.getOptimizationConfigs("report-generator",
				agentId);

		String reportPrompt = PromptHelper.buildReportGeneratorPromptWithOptimization(userRequirementsAndPlan,
				analysisStepsAndData, summaryAndRecommendations, optimizationConfigs);
		log.debug("Report Node Prompt: \n {} \n", reportPrompt);
		return llmService.callUser(reportPrompt);
	}

	/**
	 * Builds user requirements and plan description.
	 */
	private String buildUserRequirementsAndPlan(String userInput, Plan plan) {
		StringBuilder sb = new StringBuilder();
		sb.append("## 用户原始需求\n");
		sb.append(userInput).append("\n\n");

		sb.append("## 执行计划概述\n");
		sb.append("**思考过程**: ").append(plan.getThoughtProcess()).append("\n\n");

		sb.append("## 详细执行步骤\n");
		List<ExecutionStep> executionPlan = plan.getExecutionPlan();
		for (int i = 0; i < executionPlan.size(); i++) {
			ExecutionStep step = executionPlan.get(i);
			sb.append("### 步骤 ").append(i + 1).append(": 步骤编号 ").append(step.getStep()).append("\n");
			sb.append("**工具**: ").append(step.getToolToUse()).append("\n");
			if (step.getToolParameters() != null) {
				sb.append("**参数描述**: ").append(step.getToolParameters().getInstruction()).append("\n");
			}
			sb.append("\n");
		}

		return sb.toString();
	}

	/**
	 * Builds analysis steps and data results description.
	 */
	private String buildAnalysisStepsAndData(Plan plan, HashMap<String, String> executionResults) {
		StringBuilder sb = new StringBuilder();
		sb.append("## 数据执行结果\n");

		if (executionResults.isEmpty()) {
			sb.append("暂无执行结果数据\n");
		}
		else {
			List<ExecutionStep> executionPlan = plan.getExecutionPlan();
			for (int i = 0; i < executionPlan.size(); i++) {
				ExecutionStep step = executionPlan.get(i);
				String stepId = String.valueOf(i + 1);
				String stepKey = "step_" + stepId;
				String stepResult = executionResults.get(stepKey);
				String analysisResult = executionResults.get(stepKey + "_analysis");

				if ((stepResult == null || stepResult.trim().isEmpty())
						&& (analysisResult == null || analysisResult.trim().isEmpty())) {
					continue;
				}

				sb.append("### ").append(stepKey).append("\n");
				sb.append("**步骤编号**: ").append(step.getStep()).append("\n");
				sb.append("**使用工具**: ").append(step.getToolToUse()).append("\n");
				if (step.getToolParameters() != null) {
					sb.append("**参数描述**: ").append(step.getToolParameters().getInstruction()).append("\n");
					if (step.getToolParameters().getSqlQuery() != null) {
						sb.append("**执行SQL**: \n```sql\n")
							.append(step.getToolParameters().getSqlQuery())
							.append("\n```\n");
					}
				}

				if (stepResult != null && !stepResult.trim().isEmpty()) {
					sb.append("**执行结果**: \n```json\n").append(stepResult).append("\n```\n\n");
				}
				if (analysisResult != null && !analysisResult.trim().isEmpty()) {
					sb.append("**Python 分析结果**: ").append(analysisResult).append("\n\n");
				}
			}
		}

		return sb.toString();
	}

}
