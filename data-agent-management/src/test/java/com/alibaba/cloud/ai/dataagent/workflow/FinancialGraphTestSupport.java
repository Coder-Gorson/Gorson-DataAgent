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
import static com.alibaba.cloud.ai.dataagent.constant.Constant.EVIDENCE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.FEASIBILITY_ASSESSMENT_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.FINANCIAL_METRIC_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.HUMAN_FEEDBACK_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.HUMAN_REVIEW_ENABLED;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.INPUT_KEY;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.INTENT_RECOGNITION_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.IS_ONLY_NL2SQL;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.MULTI_TURN_CONTEXT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_EXECUTOR_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLANNER_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.QUERY_ENHANCE_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.REPORT_GENERATOR_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.TABLE_DOCUMENTS_FOR_SCHEMA_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.TABLE_RELATION_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.TRACE_THREAD_ID;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alibaba.cloud.ai.dataagent.bo.DbConfigBO;
import com.alibaba.cloud.ai.dataagent.bo.schema.ResultSetBO;
import com.alibaba.cloud.ai.dataagent.config.DataAgentConfiguration;
import com.alibaba.cloud.ai.dataagent.connector.accessor.Accessor;
import com.alibaba.cloud.ai.dataagent.dto.prompt.FeasibilityAssessmentOutputDTO;
import com.alibaba.cloud.ai.dataagent.dto.prompt.IntentRecognitionOutputDTO;
import com.alibaba.cloud.ai.dataagent.dto.prompt.QueryEnhanceOutputDTO;
import com.alibaba.cloud.ai.dataagent.dto.schema.SchemaDTO;
import com.alibaba.cloud.ai.dataagent.entity.AgentDatasource;
import com.alibaba.cloud.ai.dataagent.mock.MockLlmService;
import com.alibaba.cloud.ai.dataagent.properties.CodeExecutorProperties;
import com.alibaba.cloud.ai.dataagent.properties.DataAgentProperties;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.service.datasource.AgentDatasourceService;
import com.alibaba.cloud.ai.dataagent.service.financial.FinancialMetricService;
import com.alibaba.cloud.ai.dataagent.service.langfuse.NodeTracingLifecycleListener;
import com.alibaba.cloud.ai.dataagent.service.llm.LlmService;
import com.alibaba.cloud.ai.dataagent.service.prompt.UserPromptService;
import com.alibaba.cloud.ai.dataagent.util.DatabaseUtil;
import com.alibaba.cloud.ai.dataagent.util.NodeBeanUtil;
import com.alibaba.cloud.ai.dataagent.workflow.dispatcher.SqlGenerateDispatcher;
import com.alibaba.cloud.ai.dataagent.workflow.node.EvidenceRecallNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.FeasibilityAssessmentNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.FinancialMetricNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.HumanFeedbackNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.IntentRecognitionNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.PlanExecutorNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.PlannerNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.PythonAnalyzeNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.PythonExecuteNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.PythonGenerateNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.QueryEnhanceNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.ReportGeneratorNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.SchemaRecallNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.SemanticConsistencyNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.SqlExecuteNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.SqlGenerateNode;
import com.alibaba.cloud.ai.dataagent.workflow.node.TableRelationNode;
import com.alibaba.cloud.ai.graph.CompileConfig;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.context.ApplicationContext;

/**
 * Shared controlled fixtures for the financial graph integration tests: the production
 * graph assembly, the deterministic LLM stub, the read-only POC fixture access and the
 * financial capability properties.
 *
 * @author Gorson POC
 */
final class FinancialGraphTestSupport {

	static final Long AGENT_ID_VALUE = 5L;

	static final Integer DATASOURCE_ID = 3;

	static final String FIXTURE_ID = "POC-202601-v1";

	static final String PLANNER_PROMPT_MARKER = "规划规则";

	static final String REPORT_PROMPT_MARKER = "分析步骤与真实数据";

	static final String AGENT_ID_VALUE_AS_STRING = String.valueOf(AGENT_ID_VALUE);

	static final List<String> CSV_COLUMNS = List.of("transaction_id", "transaction_date", "account_id",
			"direction", "cash_flow_type", "amount", "description");

	static final String FINANCIAL_PLAN_JSON = """
			{
			  "thought_process": "先计算受控金融指标，再生成金融报告",
			  "execution_plan": [
			    {
			      "step": 1,
			      "tool_to_use": "FINANCIAL_METRIC_NODE",
			      "tool_parameters": {
			        "instruction": "计算 2026-01 经营净现金流",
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
			      "tool_to_use": "REPORT_GENERATOR_NODE",
			      "tool_parameters": {
			        "instruction": "生成金融分析报告",
			        "summary_and_recommendations": "基于 Java 已验证的金融指标生成报告"
			      }
			    }
			  ]
			}
			""";

	static final String FINANCIAL_REPORT_DRAFT = """
			## 经营现金流分析

			本报告基于 Java 已验证的金融指标生成。经营现金流入为 {{metric:M011}}，经营现金流出为 {{metric:M012}}，经营净现金流为 {{metric:M013}}。

			结论：经营净现金流为正，所有金额均来自证据交易编号。
			""";

	private FinancialGraphTestSupport() {
	}

	static FinancialPocProperties authorizedProperties() {
		FinancialPocProperties props = new FinancialPocProperties();
		props.setEnabled(true);
		props.setAllowedAgents(new ArrayList<>(List.of(AGENT_ID_VALUE)));
		props.setAllowedDatasourceIds(new ArrayList<>(List.of(DATASOURCE_ID)));
		props.setPeriod("2026-01");
		props.setFixtureId(FIXTURE_ID);
		props.setTableName("poc_transaction");
		props.setAccountId("POC_ACCOUNT_01");
		props.setScope("GROSS");
		props.setCurrency("CNY");
		props.setAllowedJdbcHosts(new ArrayList<>(List.of("127.0.0.1", "localhost")));
		props.setAllowedJdbcPort(3306);
		props.setAllowedDatabase("dataagent_poc_demo");
		props.setAllowedJdbcUsername("s2_dataagent_ro");
		return props;
	}

	static MockLlmService mockLlmService() {
		return new MockLlmService().withDefault("{}")
			.when(PLANNER_PROMPT_MARKER, FINANCIAL_PLAN_JSON)
			.when(REPORT_PROMPT_MARKER, FINANCIAL_REPORT_DRAFT);
	}

	static UserPromptService mockPromptService() {
		UserPromptService userPromptService = mock(UserPromptService.class);
		when(userPromptService.getOptimizationConfigs("report-generator", AGENT_ID_VALUE)).thenReturn(List.of());
		return userPromptService;
	}

	static Map<String, Object> initialState(boolean humanReviewEnabled) {
		Map<String, Object> inputs = new HashMap<>();
		inputs.put(INPUT_KEY, "请分析 POC 账户 2026-01 的经营净现金流");
		inputs.put(AGENT_ID, AGENT_ID_VALUE_AS_STRING);
		inputs.put(IS_ONLY_NL2SQL, false);
		inputs.put(HUMAN_REVIEW_ENABLED, humanReviewEnabled);
		inputs.put(MULTI_TURN_CONTEXT, List.of());
		inputs.put(TRACE_THREAD_ID, "trace-financial-graph-integration");
		return inputs;
	}

	static CompiledGraph compileGraph(FinancialMetricService financialMetricService, FinancialPocProperties props,
			LlmService llmService, UserPromptService userPromptService, BaseCheckpointSaver checkpointSaver)
			throws Exception {
		return compileGraph(financialMetricService, props, llmService, userPromptService,
				compileConfig(checkpointSaver));
	}

	static CompiledGraph compileGraph(FinancialMetricService financialMetricService, FinancialPocProperties props,
			LlmService llmService, UserPromptService userPromptService, CompileConfig compileConfig) throws Exception {
		return compileGraph(financialMetricService, props, llmService, userPromptService, compileConfig, Map.of());
	}

	/**
	 * Compile the production graph with optional node overrides (see
	 * {@link #stubNodeBeanUtil(FinancialMetricService, FinancialPocProperties, LlmService, UserPromptService, Map)}).
	 * @param financialMetricService financial service used by the real financial node
	 * @param props financial capability properties
	 * @param llmService deterministic LLM stub
	 * @param userPromptService mocked prompt service
	 * @param compileConfig compile configuration (usually the production one)
	 * @param nodeOverrides test-only node replacements keyed by node class
	 * @return compiled production graph
	 * @throws Exception when the graph cannot be assembled or compiled
	 */
	static CompiledGraph compileGraph(FinancialMetricService financialMetricService, FinancialPocProperties props,
			LlmService llmService, UserPromptService userPromptService, CompileConfig compileConfig,
			Map<Class<?>, NodeAction> nodeOverrides) throws Exception {
		DataAgentConfiguration configuration = new DataAgentConfiguration();
		StateGraph stateGraph = configuration.nl2sqlGraph(
				stubNodeBeanUtil(financialMetricService, props, llmService, userPromptService, nodeOverrides),
				new CodeExecutorProperties());
		return stateGraph.compile(compileConfig);
	}

	static CompileConfig compileConfig(BaseCheckpointSaver checkpointSaver) {
		NodeTracingLifecycleListener lifecycleListener = mock(NodeTracingLifecycleListener.class);
		return new DataAgentConfiguration().nl2sqlGraphCompileConfig(checkpointSaver, lifecycleListener);
	}

	static CompileConfig memoryCompileConfig() {
		return compileConfig(MemorySaver.builder().build());
	}

	static NodeBeanUtil stubNodeBeanUtil(FinancialMetricService financialMetricService, FinancialPocProperties props,
			LlmService llmService, UserPromptService userPromptService) {
		return stubNodeBeanUtil(financialMetricService, props, llmService, userPromptService, Map.of());
	}

	/**
	 * Build the controlled {@link NodeBeanUtil} with optional node overrides. The
	 * overrides are applied last, so a test can replace e.g. the SQL nodes with a
	 * deterministic state machine while the production graph topology stays untouched.
	 * @param financialMetricService financial service used by the real financial node
	 * @param props financial capability properties
	 * @param llmService deterministic LLM stub
	 * @param userPromptService mocked prompt service
	 * @param nodeOverrides test-only node replacements keyed by node class
	 * @return node bean util for the production graph assembly
	 */
	static NodeBeanUtil stubNodeBeanUtil(FinancialMetricService financialMetricService, FinancialPocProperties props,
			LlmService llmService, UserPromptService userPromptService, Map<Class<?>, NodeAction> nodeOverrides) {
		Map<Class<?>, Object> nodeBeans = new LinkedHashMap<>();
		nodeBeans.put(PlannerNode.class, new PlannerNode(llmService, props));
		nodeBeans.put(PlanExecutorNode.class, new PlanExecutorNode(props));
		nodeBeans.put(FinancialMetricNode.class, new FinancialMetricNode(financialMetricService, props));
		nodeBeans.put(ReportGeneratorNode.class,
				new ReportGeneratorNode(llmService, userPromptService, financialMetricService, props));
		nodeBeans.put(IntentRecognitionNode.class, (NodeAction) state -> {
			IntentRecognitionOutputDTO output = new IntentRecognitionOutputDTO();
			output.setClassification("NL2SQL");
			output.setResponse("进行数据分析");
			return Map.of(INTENT_RECOGNITION_NODE_OUTPUT, output);
		});
		nodeBeans.put(EvidenceRecallNode.class,
				(NodeAction) state -> Map.of(EVIDENCE, "证据：poc_transaction 2026-01 受控交易流水"));
		nodeBeans.put(QueryEnhanceNode.class, (NodeAction) state -> {
			QueryEnhanceOutputDTO output = new QueryEnhanceOutputDTO();
			output.setCanonicalQuery("分析 POC_ACCOUNT_01 账户 2026-01 的经营净现金流");
			output.setExpandedQueries(List.of("计算 2026-01 经营现金流"));
			return Map.of(QUERY_ENHANCE_NODE_OUTPUT, output);
		});
		nodeBeans.put(SchemaRecallNode.class, (NodeAction) state -> Map.of(TABLE_DOCUMENTS_FOR_SCHEMA_OUTPUT,
				List.of(new Document("poc_transaction", "poc_transaction 表结构文档", Map.of()))));
		nodeBeans.put(TableRelationNode.class, (NodeAction) state -> {
			SchemaDTO schema = new SchemaDTO();
			schema.setName("dataagent_poc_demo");
			schema.setTableCount(0);
			schema.setTable(List.of());
			schema.setForeignKeys(List.of());
			return Map.of(TABLE_RELATION_OUTPUT, schema);
		});
		nodeBeans.put(FeasibilityAssessmentNode.class, (NodeAction) state -> {
			FeasibilityAssessmentOutputDTO output = new FeasibilityAssessmentOutputDTO();
			output.setRequirementType(FeasibilityAssessmentOutputDTO.RequirementType.DATA_ANALYSIS);
			return Map.of(FEASIBILITY_ASSESSMENT_NODE_OUTPUT, output);
		});
		nodeBeans.put(SqlGenerateNode.class, (NodeAction) state -> Map.of());
		nodeBeans.put(SqlExecuteNode.class, (NodeAction) state -> Map.of());
		nodeBeans.put(PythonGenerateNode.class, (NodeAction) state -> Map.of());
		nodeBeans.put(PythonExecuteNode.class, (NodeAction) state -> Map.of());
		nodeBeans.put(PythonAnalyzeNode.class, (NodeAction) state -> Map.of());
		nodeBeans.put(SemanticConsistencyNode.class, (NodeAction) state -> Map.of());
		nodeBeans.put(HumanFeedbackNode.class, new HumanFeedbackNode());
		nodeBeans.putAll(nodeOverrides);

		ApplicationContext applicationContext = mock(ApplicationContext.class);
		when(applicationContext.getBean(any(Class.class))).thenAnswer(invocation -> {
			Class<?> beanType = invocation.getArgument(0);
			if (SqlGenerateDispatcher.class.equals(beanType)) {
				return new SqlGenerateDispatcher(new DataAgentProperties());
			}
			Object bean = nodeBeans.get(beanType);
			if (bean == null) {
				throw new IllegalArgumentException("unexpected bean requested by the graph: " + beanType.getName());
			}
			return bean;
		});
		return new NodeBeanUtil(applicationContext);
	}

	static FinancialMetricService realFinancialMetricService(FinancialPocProperties props) {
		DatabaseUtil databaseUtil = mock(DatabaseUtil.class);
		AgentDatasourceService agentDatasourceService = mock(AgentDatasourceService.class);
		Accessor accessor = mock(Accessor.class);

		AgentDatasource activeDatasource = new AgentDatasource();
		activeDatasource.setAgentId(AGENT_ID_VALUE);
		activeDatasource.setDatasourceId(DATASOURCE_ID);
		activeDatasource.setIsActive(1);
		when(agentDatasourceService.getCurrentAgentDatasource(AGENT_ID_VALUE)).thenReturn(activeDatasource);

		DbConfigBO dbConfig = mock(DbConfigBO.class);
		when(dbConfig.getSchema()).thenReturn("dataagent_poc_demo");
		when(dbConfig.getUrl()).thenReturn("jdbc:mysql://127.0.0.1:3306/dataagent_poc_demo");
		when(dbConfig.getUsername()).thenReturn("s2_dataagent_ro");
		when(databaseUtil.getAgentDbConfig(AGENT_ID_VALUE)).thenReturn(dbConfig);
		when(databaseUtil.getAgentAccessor(AGENT_ID_VALUE)).thenReturn(accessor);

		ResultSetBO resultSet = ResultSetBO.builder().column(CSV_COLUMNS).data(fixtureRows()).errorMsg(null).build();
		try {
			when(accessor.executeSqlAndReturnObject(any(), any())).thenReturn(resultSet);
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
		return new FinancialMetricService(databaseUtil, agentDatasourceService, props);
	}

	static List<Map<String, String>> fixtureRows() {
		String csv = readResource("financial/transactions.csv");
		List<Map<String, String>> rows = new ArrayList<>();
		String[] lines = csv.split("\\R");
		for (int i = 1; i < lines.length; i++) {
			String line = lines[i].trim();
			if (line.isEmpty()) {
				continue;
			}
			String[] cells = line.split(",", -1);
			Map<String, String> row = new LinkedHashMap<>();
			for (int column = 0; column < CSV_COLUMNS.size(); column++) {
				row.put(CSV_COLUMNS.get(column), column < cells.length ? cells[column] : "");
			}
			rows.add(row);
		}
		return rows;
	}

	static String readResource(String path) {
		try (InputStream stream = FinancialGraphTestSupport.class.getClassLoader().getResourceAsStream(path)) {
			assertNotNull(stream, () -> "missing test resource " + path);
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	// Re-exported for the checkpoint test so that it does not need its own copies.
	static final String PLANNER_NODE_ID = PLANNER_NODE;

	static final String PLAN_EXECUTOR_NODE_ID = PLAN_EXECUTOR_NODE;

	static final String REPORT_GENERATOR_NODE_ID = REPORT_GENERATOR_NODE;

	static final String HUMAN_FEEDBACK_NODE_ID = HUMAN_FEEDBACK_NODE;

	static final String FINANCIAL_METRIC_NODE_ID = FINANCIAL_METRIC_NODE;

}
