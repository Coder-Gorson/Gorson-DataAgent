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
import static com.alibaba.cloud.ai.dataagent.constant.Constant.EVIDENCE_RECALL_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.FEASIBILITY_ASSESSMENT_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.FEASIBILITY_ASSESSMENT_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.FINANCIAL_METRIC_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.FINANCIAL_METRIC_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.HUMAN_FEEDBACK_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.HUMAN_REVIEW_ENABLED;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.INPUT_KEY;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.INTENT_RECOGNITION_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.INTENT_RECOGNITION_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.IS_ONLY_NL2SQL;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.MULTI_TURN_CONTEXT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_EXECUTOR_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_REPAIR_COUNT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_VALIDATION_ERROR;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLANNER_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PYTHON_ANALYZE_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PYTHON_EXECUTE_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PYTHON_GENERATE_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.QUERY_ENHANCE_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.QUERY_ENHANCE_NODE_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.REPORT_GENERATOR_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.RESULT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SCHEMA_RECALL_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SEMANTIC_CONSISTENCY_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_EXECUTE_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.SQL_GENERATE_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.TABLE_DOCUMENTS_FOR_SCHEMA_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.TABLE_RELATION_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.TABLE_RELATION_OUTPUT;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.TRACE_THREAD_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import com.alibaba.cloud.ai.graph.GraphRepresentation;
import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.NodeAction;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import com.alibaba.cloud.ai.graph.internal.edge.EdgeValue;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.context.ApplicationContext;

/**
 * Controlled integration test of the financial metric extension running on the original
 * DataAgent graph.
 *
 * <p>
 * The graph is assembled by the production {@link DataAgentConfiguration}, compiled with
 * the production compile configuration and executed with the real financial node, the real
 * plan executor, the real planner node and the original report generator. Only the parts
 * that need external infrastructure are replaced: the LLM is the deterministic
 * {@link MockLlmService}, and the read-only database access returns the controlled POC
 * fixture. This is <b>not</b> a real-model end-to-end acceptance: it proves the
 * integration contract while the real model and browser acceptance are left to S5.
 *
 * @author Gorson POC
 */
class FinancialGraphIntegrationTest {

	private static final Long AGENT_ID_VALUE = 5L;

	private static final Integer DATASOURCE_ID = 3;

	private static final String FIXTURE_ID = "POC-202601-v1";

	private static final String PLANNER_PROMPT_MARKER = "规划规则";

	private static final String REPORT_PROMPT_MARKER = "分析步骤与真实数据";

	private static final List<String> CSV_COLUMNS = List.of("transaction_id", "transaction_date", "account_id",
			"direction", "cash_flow_type", "amount", "description");

	private static final List<String> WORK_NODE_IDS = List.of(INTENT_RECOGNITION_NODE, EVIDENCE_RECALL_NODE,
			QUERY_ENHANCE_NODE, SCHEMA_RECALL_NODE, TABLE_RELATION_NODE, FEASIBILITY_ASSESSMENT_NODE, SQL_GENERATE_NODE,
			PLANNER_NODE, PLAN_EXECUTOR_NODE, SQL_EXECUTE_NODE, PYTHON_GENERATE_NODE, PYTHON_EXECUTE_NODE,
			PYTHON_ANALYZE_NODE, REPORT_GENERATOR_NODE, SEMANTIC_CONSISTENCY_NODE, HUMAN_FEEDBACK_NODE,
			FINANCIAL_METRIC_NODE);

	private static final String FINANCIAL_PLAN_JSON = """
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

	private static final String FINANCIAL_REPORT_DRAFT = """
			## 经营现金流分析

			本报告基于 Java 已验证的金融指标生成。经营现金流入为 {{metric:M011}}，经营现金流出为 {{metric:M012}}，经营净现金流为 {{metric:M013}}。

			结论：经营净现金流为正，所有金额均来自证据交易编号。
			""";

	private FinancialPocProperties properties;

	private MockLlmService llmService;

	private UserPromptService userPromptService;

	@BeforeEach
	void setUp() {
		this.properties = authorizedProperties();
		this.llmService = new MockLlmService().withDefault("{}")
			.when(PLANNER_PROMPT_MARKER, FINANCIAL_PLAN_JSON)
			.when(REPORT_PROMPT_MARKER, FINANCIAL_REPORT_DRAFT);
		this.userPromptService = mock(UserPromptService.class);
		when(userPromptService.getOptimizationConfigs("report-generator", AGENT_ID_VALUE)).thenReturn(List.of());
	}

	@Test
	void graphTopologyRegistersTheFinancialNodeAndKeepsTheExpectedAmounts() throws Exception {
		DataAgentConfiguration configuration = new DataAgentConfiguration();
		StateGraph stateGraph = configuration.nl2sqlGraph(stubNodeBeanUtil(mock(FinancialMetricService.class), properties),
				new CodeExecutorProperties());

		String plantUml = stateGraph.getGraph(GraphRepresentation.Type.PLANTUML, "workflow graph").content();
		assertEquals(17, countOccurrences(plantUml, "usecase \""), "graph must have 17 work nodes");

		CompiledGraph compiledGraph = stateGraph.compile(compileConfig());
		int directEdges = 0;
		int expandedConditionalEdges = 0;
		for (String nodeId : WORK_NODE_IDS) {
			EdgeValue edge = compiledGraph.getEdge(nodeId);
			if (edge == null) {
				continue;
			}
			if (edge.id() != null) {
				directEdges++;
			}
			if (edge.value() != null) {
				expandedConditionalEdges += edge.value().mappings().size();
			}
		}
		assertNotNull(compiledGraph.getEdge(StateGraph.START), "START must have an outgoing edge");
		assertEquals(6, directEdges, "direct edges between work nodes");
		assertEquals(32, expandedConditionalEdges, "expanded conditional edges");
		assertEquals(39, directEdges + expandedConditionalEdges + 1, "total expanded edges");

		EdgeValue financialEdge = compiledGraph.getEdge(FINANCIAL_METRIC_NODE);
		assertNotNull(financialEdge, "financial node must be registered");
		assertEquals(PLAN_EXECUTOR_NODE, financialEdge.id(), "financial node must feed the executor");

		EdgeValue executorEdge = compiledGraph.getEdge(PLAN_EXECUTOR_NODE);
		assertNotNull(executorEdge);
		assertNotNull(executorEdge.value());
		assertEquals(7, executorEdge.value().mappings().size());
		assertTrue(executorEdge.value().mappings().containsKey(FINANCIAL_METRIC_NODE));
		assertEquals(FINANCIAL_METRIC_NODE, executorEdge.value().mappings().get(FINANCIAL_METRIC_NODE));

		assertTrue(compiledGraph.getKeyStrategyMap().containsKey(FINANCIAL_METRIC_NODE_OUTPUT));
	}

	@Test
	void financialPlanRunsThroughTheOriginalGraphAndProducesAVerifiedReport() throws Exception {
		FinancialMetricService financialMetricService = realFinancialMetricService();
		CompiledGraph compiledGraph = compileGraph(financialMetricService, properties);

		RunnableConfig config = RunnableConfig.builder().threadId("financial-graph-integration-thread").build();
		List<NodeOutput> outputs = compiledGraph.stream(initialState(), config)
			.collectList()
			.block(Duration.ofSeconds(60));
		assertNotNull(outputs, "graph stream must complete");

		List<String> nodeNames = outputs.stream()
			.map(NodeOutput::node)
			.filter(java.util.Objects::nonNull)
			.collect(Collectors.toList());
		assertTrue(executed(nodeNames, PLANNER_NODE), "planner node must be executed: " + nodeNames);
		assertTrue(executed(nodeNames, FINANCIAL_METRIC_NODE), "financial node must be executed: " + nodeNames);
		assertTrue(executed(nodeNames, REPORT_GENERATOR_NODE), "report node must be executed: " + nodeNames);
		assertTrue(indexOfNode(nodeNames, FINANCIAL_METRIC_NODE) >= 0
				&& indexOfNode(nodeNames, FINANCIAL_METRIC_NODE) < indexOfNode(nodeNames, REPORT_GENERATOR_NODE),
				"financial node must run before the report: " + nodeNames);
		assertFalse(executed(nodeNames, SQL_GENERATE_NODE), "financial plan must not execute SQL: " + nodeNames);
		assertFalse(executed(nodeNames, PYTHON_GENERATE_NODE), "financial plan must not execute Python: " + nodeNames);

		OverAllState finalState = outputs.get(outputs.size() - 1).state();
		assertTrue(finalState.value(RESULT).isPresent(), "final result must be written into the graph state");
		String report = String.valueOf(finalState.value(RESULT).get());
		assertTrue(report.contains("### 金融指标结果"), "deterministic metric section must be appended: " + report);
		assertTrue(report.contains("M011"), report);
		assertTrue(report.contains("M012"), report);
		assertTrue(report.contains("M013"), report);
		assertTrue(report.contains("1000000.00"), "M011 amount must be rendered by Java: " + report);
		assertTrue(report.contains("400000.00"), "M012 amount must be rendered by Java: " + report);
		assertTrue(report.contains("600000.00"), "M013 amount must be rendered by Java: " + report);
		assertTrue(report.contains("T001") && report.contains("T004"), "evidence ids must be rendered: " + report);
		assertFalse(report.contains("{{metric:"), "no unresolved metric reference may be published");
		assertFalse(report.contains("{{"), "no template placeholder may be published");
		assertFalse(finalState.data().containsKey(FINANCIAL_METRIC_NODE_OUTPUT),
				"the SSE envelope key must never enter the graph state");
	}

	@Test
	void financialPlanIsRejectedWhenTheCapabilityIsDisabled() throws Exception {
		FinancialPocProperties disabled = authorizedProperties();
		disabled.setEnabled(false);
		CompiledGraph compiledGraph = compileGraph(mock(FinancialMetricService.class), disabled);

		RunnableConfig config = RunnableConfig.builder().threadId("financial-graph-disabled-thread").build();
		List<NodeOutput> outputs = compiledGraph.stream(initialState(), config)
			.collectList()
			.block(Duration.ofSeconds(60));
		assertNotNull(outputs, "graph stream must terminate instead of looping");

		List<String> nodeNames = outputs.stream()
			.map(NodeOutput::node)
			.filter(java.util.Objects::nonNull)
			.collect(Collectors.toList());
		assertFalse(executed(nodeNames, FINANCIAL_METRIC_NODE),
				"disabled capability must never execute the node: " + nodeNames);
		assertFalse(executed(nodeNames, REPORT_GENERATOR_NODE), "rejected plan must not reach the report: " + nodeNames);
		assertTrue(executed(nodeNames, PLANNER_NODE), "planner must keep running: " + nodeNames);

		OverAllState finalState = outputs.get(outputs.size() - 1).state();
		assertTrue(finalState.value(PLAN_VALIDATION_ERROR).isPresent());
		String error = String.valueOf(finalState.value(PLAN_VALIDATION_ERROR).get());
		assertTrue(error.contains("Financial capability is not enabled for this Agent"),
				"planner must be told why the financial plan was rejected: " + error);
		assertTrue((Integer) finalState.value(PLAN_REPAIR_COUNT, 0) > 2, "repair loop must be bounded");
	}

	private FinancialPocProperties authorizedProperties() {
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

	private Map<String, Object> initialState() {
		Map<String, Object> inputs = new HashMap<>();
		inputs.put(INPUT_KEY, "请分析 POC 账户 2026-01 的经营净现金流");
		inputs.put(AGENT_ID, String.valueOf(AGENT_ID_VALUE));
		inputs.put(IS_ONLY_NL2SQL, false);
		inputs.put(HUMAN_REVIEW_ENABLED, false);
		inputs.put(MULTI_TURN_CONTEXT, List.of());
		inputs.put(TRACE_THREAD_ID, "trace-financial-graph-integration");
		return inputs;
	}

	private CompiledGraph compileGraph(FinancialMetricService financialMetricService, FinancialPocProperties props)
			throws Exception {
		DataAgentConfiguration configuration = new DataAgentConfiguration();
		StateGraph stateGraph = configuration.nl2sqlGraph(stubNodeBeanUtil(financialMetricService, props),
				new CodeExecutorProperties());
		return stateGraph.compile(compileConfig());
	}

	private CompileConfig compileConfig() {
		MemorySaver checkpointSaver = MemorySaver.builder().build();
		NodeTracingLifecycleListener lifecycleListener = mock(NodeTracingLifecycleListener.class);
		return new DataAgentConfiguration().nl2sqlGraphCompileConfig(checkpointSaver, lifecycleListener);
	}

	private NodeBeanUtil stubNodeBeanUtil(FinancialMetricService financialMetricService, FinancialPocProperties props) {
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
		nodeBeans.put(SchemaRecallNode.class,
				(NodeAction) state -> Map.of(TABLE_DOCUMENTS_FOR_SCHEMA_OUTPUT,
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
		nodeBeans.put(HumanFeedbackNode.class, (NodeAction) state -> Map.of());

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

	private FinancialMetricService realFinancialMetricService() {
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
		return new FinancialMetricService(databaseUtil, agentDatasourceService, properties);
	}

	private static List<Map<String, String>> fixtureRows() {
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

	private static String readResource(String path) {
		try (InputStream stream = FinancialGraphIntegrationTest.class.getClassLoader().getResourceAsStream(path)) {
			assertNotNull(stream, () -> "missing test resource " + path);
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static int countOccurrences(String text, String token) {
		int count = 0;
		int index = text.indexOf(token);
		while (index >= 0) {
			count++;
			index = text.indexOf(token, index + token.length());
		}
		return count;
	}

	/**
	 * The graph emits either the registered node id (e.g. {@code PLANNER_NODE}) or the
	 * streaming wrapper name derived from the node class (e.g. {@code PlannerNode}). Both
	 * spellings identify the same node, so the comparison normalizes the separators and
	 * the case.
	 * @param nodeNames the executed node names in stream order
	 * @param nodeId the registered node id from {@code Constant}
	 * @return whether the node was executed at least once
	 */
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
