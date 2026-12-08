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
package com.alibaba.cloud.ai.dataagent.service.financial;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alibaba.cloud.ai.dataagent.bo.DbConfigBO;
import com.alibaba.cloud.ai.dataagent.bo.schema.ResultSetBO;
import com.alibaba.cloud.ai.dataagent.connector.accessor.Accessor;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricRequest;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricResult;
import com.alibaba.cloud.ai.dataagent.dto.planner.ExecutionStep;
import com.alibaba.cloud.ai.dataagent.dto.planner.Plan;
import com.alibaba.cloud.ai.dataagent.entity.AgentDatasource;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.service.datasource.AgentDatasourceService;
import com.alibaba.cloud.ai.dataagent.util.DatabaseUtil;
import com.alibaba.cloud.ai.dataagent.util.FinancialResultAdapter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests of the financial metric service.
 *
 * <p>
 * The calculation tests are independent from Spring, an LLM and the database. The fixture
 * real values are loaded from {@code src/test/resources/financial/transactions.csv} and the
 * expected amounts from {@code expected.json}; the production code never reads them.
 *
 * @author Gorson POC
 */
class FinancialMetricServiceTest {

	private static final Long AGENT_ID = 5L;

	private static final Integer DATASOURCE_ID = 3;

	private static final String FIXTURE_ID = "POC-202601-v1";

	private static final List<String> CSV_COLUMNS = List.of("transaction_id", "transaction_date", "account_id",
			"direction", "cash_flow_type", "amount", "description");

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	private FinancialPocProperties properties;

	private DatabaseUtil databaseUtil;

	private AgentDatasourceService agentDatasourceService;

	private Accessor accessor;

	private FinancialMetricService service;

	@BeforeEach
	void setUp() {
		this.properties = authorizedProperties();
		this.databaseUtil = mock(DatabaseUtil.class);
		this.agentDatasourceService = mock(AgentDatasourceService.class);
		this.accessor = mock(Accessor.class);
		this.service = new FinancialMetricService(databaseUtil, agentDatasourceService, properties);
	}

	private static FinancialPocProperties authorizedProperties() {
		FinancialPocProperties props = new FinancialPocProperties();
		props.setEnabled(true);
		props.setAllowedAgents(new ArrayList<>(List.of(AGENT_ID)));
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

	private static DbConfigBO dbConfig(String url, String schema, String username) {
		DbConfigBO config = mock(DbConfigBO.class);
		when(config.getUrl()).thenReturn(url);
		when(config.getSchema()).thenReturn(schema);
		when(config.getUsername()).thenReturn(username);
		return config;
	}

	private void stubAgentDbConfig(String url, String schema, String username) {
		DbConfigBO config = dbConfig(url, schema, username);
		when(databaseUtil.getAgentDbConfig(AGENT_ID)).thenReturn(config);
	}

	private void configureDataSource(List<Map<String, String>> rows) {
		AgentDatasource activeDatasource = new AgentDatasource();
		activeDatasource.setAgentId(AGENT_ID);
		activeDatasource.setDatasourceId(DATASOURCE_ID);
		activeDatasource.setIsActive(1);
		when(agentDatasourceService.getCurrentAgentDatasource(AGENT_ID)).thenReturn(activeDatasource);

		DbConfigBO dbConfig = dbConfig("jdbc:mysql://127.0.0.1:3306/dataagent_poc_demo", "dataagent_poc_demo",
				"s2_dataagent_ro");
		when(databaseUtil.getAgentDbConfig(AGENT_ID)).thenReturn(dbConfig);
		when(databaseUtil.getAgentAccessor(AGENT_ID)).thenReturn(accessor);

		ResultSetBO resultSet = ResultSetBO.builder().column(CSV_COLUMNS).data(rows).errorMsg(null).build();
		try {
			when(accessor.executeSqlAndReturnObject(any(), any())).thenReturn(resultSet);
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	@Test
	void calculate_sixMetricsMatchTheFixtureExpectedValues() throws IOException {
		configureDataSource(fixtureRows());

		FinancialMetricService.FinancialCalculation calculation = service.calculate(AGENT_ID,
				properties.toRequest(), "plan-hash-1");

		Map<String, JsonNode> expected = expectedMetrics();
		assertEquals(expected.size(), calculation.results().size());
		for (FinancialMetricResult result : calculation.results()) {
			JsonNode node = expected.get(result.getMetricCode());
			assertNotNull(node, () -> "unexpected metric " + result.getMetricCode());
			assertEquals(node.get("value").asText(), result.getValue(),
					() -> "value mismatch of " + result.getMetricCode());
			List<String> evidence = new ArrayList<>();
			node.get("evidence_ids").forEach(id -> evidence.add(id.asText()));
			assertEquals(evidence, result.getEvidenceIds(),
					() -> "evidence mismatch of " + result.getMetricCode());
			assertEquals("CNY", result.getCurrency());
			assertEquals("2026-01", result.getPeriod());
			assertEquals("GROSS", result.getScope());
			assertEquals(FIXTURE_ID, result.getFixtureId());
			assertEquals(FinancialMetricService.SCHEMA_VERSION, result.getSchemaVersion());
			assertEquals("plan-hash-1", result.getPlanHash());
			assertTrue(result.getInputHash().matches("[0-9a-f]{64}"));
		}
		assertEquals(5, calculation.transactionCount());
		assertEquals(0, calculation.excludedCount());
	}

	@Test
	void calculate_amountChangeIsReflectedInTheMetrics() {
		List<Map<String, String>> rows = fixtureRows();
		rows.get(1).put("amount", "250000.00");
		configureDataSource(rows);

		Map<String, String> values = valuesByCode(service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));

		assertEquals("1550000.00", values.get("M001"));
		assertEquals("400000.00", values.get("M002"));
		assertEquals("1050000.00", values.get("M011"));
		assertEquals("400000.00", values.get("M012"));
		assertEquals("650000.00", values.get("M013"));
		assertEquals("500000.00", values.get("M028"));
	}

	@Test
	void calculate_inputOrderDoesNotChangeTheResult() {
		List<Map<String, String>> rows = fixtureRows();
		Collections.shuffle(rows, new Random(20260101));
		configureDataSource(rows);

		FinancialMetricService.FinancialCalculation shuffled = service.calculate(AGENT_ID, properties.toRequest(),
				"plan-hash-1");
		FinancialMetricService.FinancialCalculation original = service.compute(properties.toRequest(),
				loadFixtureInput(), "plan-hash-1");

		assertEquals(valuesByCode(original), valuesByCode(shuffled));
		assertEquals(original.inputHash(), shuffled.inputHash());
	}

	@Test
	void calculate_duplicateTransactionIdIsRejected() {
		List<Map<String, String>> rows = fixtureRows();
		rows.get(2).put("transaction_id", "T002");
		configureDataSource(rows);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));
		assertEquals("交易编号重复: T002", exception.getMessage());
	}

	@Test
	void calculate_invalidAmountIsRejected() {
		List<Map<String, String>> rows = fixtureRows();
		rows.get(0).put("amount", "800000.001");
		configureDataSource(rows);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));
		assertEquals("非法金额: 800000.001", exception.getMessage());
	}

	@Test
	void calculate_emptyDataYieldsEmptyInputFailure() {
		configureDataSource(List.of());

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));
		assertEquals("金融计算结果为空: 授权范围内没有可用交易记录（EMPTY_INPUT）", exception.getMessage());
	}

	@Test
	void calculate_unknownCashFlowTypeIsRejected() {
		List<Map<String, String>> rows = fixtureRows();
		rows.get(0).put("cash_flow_type", "UNKNOWN");
		configureDataSource(rows);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));
		assertEquals("未知现金流分类: UNKNOWN（交易编号 T001）", exception.getMessage());
	}

	@Test
	void calculate_unauthorizedAccountRowsAreExcludedFromTheRange() {
		List<Map<String, String>> rows = fixtureRows();
		rows.get(0).put("account_id", "OTHER_ACCOUNT_99");
		configureDataSource(rows);

		FinancialMetricService.FinancialCalculation calculation = service.calculate(AGENT_ID,
				properties.toRequest(), "plan-hash-1");

		assertEquals(4, calculation.transactionCount());
		assertEquals(1, calculation.excludedCount());
		assertEquals("700000.00", valuesByCode(calculation).get("M001"));
	}

	@Test
	void calculate_onlyForeignAccountRowsYieldsEmptyInputFailure() {
		List<Map<String, String>> rows = fixtureRows();
		for (Map<String, String> row : rows) {
			row.put("account_id", "OTHER_ACCOUNT_99");
		}
		configureDataSource(rows);

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));
		assertEquals("金融计算结果为空: 授权范围内没有可用交易记录（EMPTY_INPUT）", exception.getMessage());
	}

	@Test
	void calculate_m013AloneIsSupported() {
		configureDataSource(fixtureRows());
		FinancialMetricRequest request = requestFor(List.of("M013"));

		FinancialMetricService.FinancialCalculation calculation = service.calculate(AGENT_ID, request, "plan-hash-1");

		assertEquals(1, calculation.results().size());
		assertEquals("M013", calculation.results().get(0).getMetricCode());
		assertEquals("600000.00", calculation.results().get(0).getValue());
		assertEquals(List.of("T001", "T002", "T004", "T005"), calculation.results().get(0).getEvidenceIds());
	}

	@Test
	void calculate_negativeOperatingNetCashFlowIsKeptAsDecimalString() {
		List<Map<String, String>> rows = new ArrayList<>();
		rows.add(row("T001", "2026-01-03", "POC_ACCOUNT_01", "IN", "OPERATING", "100000.00", "回款"));
		rows.add(row("T004", "2026-01-15", "POC_ACCOUNT_01", "OUT", "OPERATING", "300000.00", "付款"));
		configureDataSource(rows);

		Map<String, String> values = valuesByCode(service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));

		assertEquals("100000.00", values.get("M011"));
		assertEquals("300000.00", values.get("M012"));
		assertEquals("-200000.00", values.get("M013"));
	}

	@Test
	void calculate_unknownRequestedMetricIsRejectedBeforeCalculation() {
		FinancialMetricRequest request = requestFor(List.of("M999"));

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.compute(request, loadFixtureInput(), "plan-hash-1"));
		assertEquals("未知金融指标: M999", exception.getMessage());
	}

	@Test
	void calculate_duplicateRequestedMetricIsRejected() {
		FinancialMetricRequest request = requestFor(List.of("M011", "M011"));

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.compute(request, loadFixtureInput(), "plan-hash-1"));
		assertEquals("金融指标重复: M011", exception.getMessage());
	}

	@Test
	void calculate_emptyRequestedMetricListIsRejected() {
		FinancialMetricRequest request = requestFor(List.of());

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.compute(request, loadFixtureInput(), "plan-hash-1"));
		assertEquals("financial_metrics.metric_codes 不能为空", exception.getMessage());
	}

	@Test
	void calculate_rangeMismatchIsRejected() {
		FinancialMetricRequest request = requestFor(List.of("M011"));
		request.setPeriod("2026-02");

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.compute(request, loadFixtureInput(), "plan-hash-1"));
		assertEquals("金融指标 period 与授权范围不一致: 2026-02", exception.getMessage());
	}

	@Test
	void calculate_unsupportedScopeIsRejected() {
		FinancialMetricRequest request = requestFor(List.of("M011"));
		request.setScope("NET");

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.compute(request, loadFixtureInput(), "plan-hash-1"));
		assertEquals("金融指标 scope 与授权范围不一致: NET", exception.getMessage());
	}

	@Test
	void loadInput_rejectsDisabledCapability() {
		properties.setEnabled(false);

		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> service.loadInput(AGENT_ID));
		assertEquals("金融能力未启用", exception.getMessage());
	}

	@Test
	void loadInput_rejectsUnauthorizedAgent() {
		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> service.loadInput(99L));
		assertEquals("Agent 未获金融能力授权: 99", exception.getMessage());
	}

	@Test
	void loadInput_rejectsUnauthorizedDatasource() {
		AgentDatasource activeDatasource = new AgentDatasource();
		activeDatasource.setDatasourceId(7);
		when(agentDatasourceService.getCurrentAgentDatasource(AGENT_ID)).thenReturn(activeDatasource);

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.loadInput(AGENT_ID));
		assertEquals("数据源未获金融能力授权: agentId=5, datasourceId=7", exception.getMessage());
	}

	@Test
	void loadInput_rejectsChangedJdbcHostBeforeQuerying() throws Exception {
		configureDataSource(fixtureRows());
		stubAgentDbConfig("jdbc:mysql://10.0.0.9:3306/dataagent_poc_demo", "dataagent_poc_demo", "s2_dataagent_ro");

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));

		assertTrue(exception.getMessage().contains("JDBC 主机未获授权"));
		verify(accessor, never()).executeSqlAndReturnObject(any(), any());
	}

	@Test
	void loadInput_rejectsChangedJdbcPort() {
		configureDataSource(fixtureRows());
		stubAgentDbConfig("jdbc:mysql://127.0.0.1:3307/dataagent_poc_demo", "dataagent_poc_demo", "s2_dataagent_ro");

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));

		assertTrue(exception.getMessage().contains("JDBC 端口与授权不一致"));
	}

	@Test
	void loadInput_rejectsChangedJdbcDatabase() {
		configureDataSource(fixtureRows());
		stubAgentDbConfig("jdbc:mysql://127.0.0.1:3306/other_demo", "dataagent_poc_demo", "s2_dataagent_ro");

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));

		assertTrue(exception.getMessage().contains("JDBC 数据库与授权不一致"));
	}

	@Test
	void loadInput_rejectsChangedSchemaWhenTheUrlLooksAuthorized() {
		configureDataSource(fixtureRows());
		stubAgentDbConfig("jdbc:mysql://127.0.0.1:3306/dataagent_poc_demo", "other_demo", "s2_dataagent_ro");

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));

		assertTrue(exception.getMessage().contains("schema 与授权不一致"));
	}

	@Test
	void loadInput_rejectsChangedJdbcUsername() {
		configureDataSource(fixtureRows());
		stubAgentDbConfig("jdbc:mysql://127.0.0.1:3306/dataagent_poc_demo", "dataagent_poc_demo", "root");

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));

		assertTrue(exception.getMessage().contains("JDBC 账号与授权不一致"));
	}

	@Test
	void loadInput_rejectsNonMysqlJdbcUrl() {
		configureDataSource(fixtureRows());
		stubAgentDbConfig("jdbc:postgresql://127.0.0.1:3306/dataagent_poc_demo", "dataagent_poc_demo",
				"s2_dataagent_ro");

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));

		assertTrue(exception.getMessage().contains("连接串类型非法"));
	}

	@Test
	void loadInput_acceptsLocalhostAsEquivalentToTheAuthorizedHost() {
		configureDataSource(fixtureRows());
		stubAgentDbConfig("jdbc:mysql://localhost:3306/dataagent_poc_demo?useSSL=false", "dataagent_poc_demo",
				"s2_dataagent_ro");

		FinancialMetricService.FinancialCalculation calculation = service.calculate(AGENT_ID, properties.toRequest(),
				"plan-hash-1");

		assertEquals(6, calculation.results().size());
	}

	@Test
	void loadInput_rejectsIncompleteJdbcIdentityConfiguration() {
		configureDataSource(fixtureRows());
		properties.setAllowedDatabase("");

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.loadInput(AGENT_ID));

		assertTrue(exception.getMessage().contains("未配置授权数据库"));
	}

	@Test
	void inputHashCoversTheActualDatasourceIdentity() {
		FinancialMetricService.LoadedFinancialInput original = loadFixtureInput();
		FinancialMetricService.LoadedFinancialInput otherIdentity = new FinancialMetricService.LoadedFinancialInput(
				AGENT_ID, DATASOURCE_ID, "3|dataagent_poc_demo|10.0.0.9:3306/dataagent_poc_demo|s2_dataagent_ro",
				"dataagent_poc_demo", toRawTransactions(fixtureRows()));

		assertNotEquals(service.calculateInputHash(original, properties.toRequest()),
				service.calculateInputHash(otherIdentity, properties.toRequest()));
	}

	@Test
	void inputHashChangesWhenTheDataChanges() {
		FinancialMetricService.LoadedFinancialInput original = loadFixtureInput();
		List<Map<String, String>> changed = fixtureRows();
		changed.get(0).put("amount", "800000.01");
		FinancialMetricService.LoadedFinancialInput changedInput = new FinancialMetricService.LoadedFinancialInput(
				AGENT_ID, DATASOURCE_ID, "3|dataagent_poc_demo|127.0.0.1:3306/dataagent_poc_demo|s2_dataagent_ro",
				"dataagent_poc_demo", toRawTransactions(changed));

		String originalHash = service.calculateInputHash(original, properties.toRequest());
		String changedHash = service.calculateInputHash(changedInput, properties.toRequest());

		assertNotEquals(originalHash, changedHash);
	}

	@Test
	void inputHashIsStableUnderRowOrder() {
		FinancialMetricService.LoadedFinancialInput original = loadFixtureInput();
		List<Map<String, String>> shuffledRows = fixtureRows();
		Collections.shuffle(shuffledRows, new Random(7));
		FinancialMetricService.LoadedFinancialInput shuffled = new FinancialMetricService.LoadedFinancialInput(
				AGENT_ID, DATASOURCE_ID, "3|dataagent_poc_demo|127.0.0.1:3306/dataagent_poc_demo|s2_dataagent_ro",
				"dataagent_poc_demo", toRawTransactions(shuffledRows));

		assertEquals(service.calculateInputHash(original, properties.toRequest()),
				service.calculateInputHash(shuffled, properties.toRequest()));
	}

	@Test
	void planHashIsStableAndSensitiveToThePlanContent() {
		Plan plan = planWith(List.of("SQL_GENERATE_NODE", "FINANCIAL_METRIC_NODE", "REPORT_GENERATOR_NODE"));
		Plan samePlan = planWith(List.of("SQL_GENERATE_NODE", "FINANCIAL_METRIC_NODE", "REPORT_GENERATOR_NODE"));
		Plan reordered = planWith(List.of("FINANCIAL_METRIC_NODE", "SQL_GENERATE_NODE", "REPORT_GENERATOR_NODE"));

		assertEquals(FinancialMetricService.calculatePlanHash(plan),
				FinancialMetricService.calculatePlanHash(samePlan));
		assertNotEquals(FinancialMetricService.calculatePlanHash(plan),
				FinancialMetricService.calculatePlanHash(reordered));
		assertTrue(FinancialMetricService.calculatePlanHash(plan).matches("[0-9a-f]{64}"));
	}

	@Test
	void planHashChangesWhenAStepInstructionChanges() {
		Plan plan = planWith(List.of("FINANCIAL_METRIC_NODE", "REPORT_GENERATOR_NODE"));
		Plan changed = planWith(List.of("FINANCIAL_METRIC_NODE", "REPORT_GENERATOR_NODE"));
		changed.getExecutionPlan().get(0).getToolParameters().setInstruction("不同的金融计算指令");

		assertNotEquals(FinancialMetricService.calculatePlanHash(plan), FinancialMetricService.calculatePlanHash(changed));
	}

	@Test
	void parseAmountNeverUsesDoubleAndKeepsTwoDecimals() {
		assertEquals("1500000.00", FinancialMetricService.parseAmount("1500000").toPlainString());
		assertEquals("0.10", FinancialMetricService.parseAmount("0.1").toPlainString());
		assertEquals("400000.00", FinancialMetricService.parseAmount("400000").toPlainString());
		assertThrows(IllegalArgumentException.class, () -> FinancialMetricService.parseAmount("-1"));
		assertThrows(IllegalArgumentException.class, () -> FinancialMetricService.parseAmount("1e5"));
		assertThrows(IllegalArgumentException.class, () -> FinancialMetricService.parseAmount(""));
	}

	// --- CR-05 metric contract and data boundary (S4.9) ---

	@Test
	void normalize_partialOperatingMetricSetIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> service.normalizeAndValidateRequest(requestFor(List.of("M011"))));
		assertThrows(IllegalArgumentException.class,
				() -> service.normalizeAndValidateRequest(requestFor(List.of("M011", "M012"))));
		assertThrows(IllegalArgumentException.class,
				() -> service.normalizeAndValidateRequest(requestFor(List.of("M001", "M012"))));

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.normalizeAndValidateRequest(requestFor(List.of("M011"))));
		assertTrue(exception.getMessage().contains("经营现金流指标必须同时包含 M011、M012、M013"));
	}

	@Test
	void normalize_fullOperatingTrioAndSingleM013AreAccepted() {
		assertEquals(3, service.normalizeAndValidateRequest(requestFor(List.of("M011", "M012", "M013")))
			.getMetricCodes()
			.size());
		assertEquals(List.of("M013"), service.normalizeAndValidateRequest(requestFor(List.of("M013"))).getMetricCodes());
		assertEquals(6, service.normalizeAndValidateRequest(properties.toRequest()).getMetricCodes().size());
	}

	@Test
	void compute_zeroMetricHasZeroValueAndEmptyEvidence() {
		List<Map<String, String>> rows = fixtureRows();
		rows.removeIf(row -> "T003".equals(row.get("transaction_id")));
		configureDataSource(rows);

		FinancialMetricService.FinancialCalculation calculation = service.calculate(AGENT_ID,
				requestFor(List.of("M028")), "plan-hash-1");

		FinancialMetricResult result = calculation.results().get(0);
		assertEquals("M028", result.getMetricCode());
		assertEquals("0.00", result.getValue());
		assertTrue(result.getEvidenceIds().isEmpty());
		// The defined zero-metric evidence semantics: 0.00 with an empty evidence list is
		// accepted by the result validator.
		assertDoesNotThrow(() -> FinancialResultAdapter.validateMetrics(calculation.results()));
	}

	@Test
	void loadInput_rejectsMalformedTransactionDate() {
		List<Map<String, String>> rows = fixtureRows();
		rows.get(0).put("transaction_date", "2026/01/03");
		configureDataSource(rows);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));
		assertTrue(exception.getMessage().contains("非法交易日期"));
	}

	@Test
	void loadInput_rejectsMissingRequiredField() {
		List<Map<String, String>> rows = fixtureRows();
		rows.get(2).put("account_id", "");
		configureDataSource(rows);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));
		assertTrue(exception.getMessage().contains("账户不能为空"));
	}

	@Test
	void loadInput_rejectsRowCountAboveTheConfiguredLimit() {
		properties.setMaxTransactions(2);
		configureDataSource(fixtureRows());

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));
		assertTrue(exception.getMessage().contains("超过上限"));
	}

	@Test
	void compute_reportsEmptyInputWhenTheWholeRangeHasNoValidFlow() {
		List<Map<String, String>> rows = fixtureRows();
		for (Map<String, String> row : rows) {
			row.put("transaction_date", row.get("transaction_date").replace("2026-01", "2025-12"));
		}
		configureDataSource(rows);

		IllegalStateException exception = assertThrows(IllegalStateException.class,
				() -> service.calculate(AGENT_ID, properties.toRequest(), "plan-hash-1"));
		assertEquals("金融计算结果为空: 授权范围内没有可用交易记录（EMPTY_INPUT）", exception.getMessage());
	}

	// --- helpers ---

	private FinancialMetricRequest requestFor(List<String> metrics) {
		FinancialMetricRequest request = new FinancialMetricRequest();
		request.setMetricCodes(new ArrayList<>(metrics));
		return request;
	}

	private FinancialMetricService.LoadedFinancialInput loadFixtureInput() {
		return new FinancialMetricService.LoadedFinancialInput(AGENT_ID, DATASOURCE_ID,
				"3|dataagent_poc_demo|127.0.0.1:3306/dataagent_poc_demo|s2_dataagent_ro", "dataagent_poc_demo",
				toRawTransactions(fixtureRows()));
	}

	private Map<String, String> valuesByCode(FinancialMetricService.FinancialCalculation calculation) {
		Map<String, String> values = new LinkedHashMap<>();
		for (FinancialMetricResult result : calculation.results()) {
			values.put(result.getMetricCode(), result.getValue());
		}
		return values;
	}

	private static Plan planWith(List<String> tools) {
		Plan plan = new Plan();
		plan.setThoughtProcess("financial plan");
		List<ExecutionStep> steps = new ArrayList<>();
		for (int i = 0; i < tools.size(); i++) {
			ExecutionStep step = new ExecutionStep();
			step.setStep(i + 1);
			step.setToolToUse(tools.get(i));
			ExecutionStep.ToolParameters parameters = new ExecutionStep.ToolParameters();
			parameters.setInstruction("step " + (i + 1));
			parameters.setSummaryAndRecommendations("summary");
			step.setToolParameters(parameters);
			steps.add(step);
		}
		plan.setExecutionPlan(steps);
		return plan;
	}

	private static List<FinancialMetricService.RawTransaction> toRawTransactions(List<Map<String, String>> rows) {
		List<FinancialMetricService.RawTransaction> transactions = new ArrayList<>();
		for (Map<String, String> row : rows) {
			transactions.add(new FinancialMetricService.RawTransaction(row.get("transaction_id"),
					row.get("transaction_date"), row.get("account_id"), row.get("direction"),
					row.get("cash_flow_type"), row.get("amount"), row.get("description")));
		}
		return transactions;
	}

	private static Map<String, String> row(String id, String date, String account, String direction, String type,
			String amount, String description) {
		Map<String, String> row = new LinkedHashMap<>();
		row.put("transaction_id", id);
		row.put("transaction_date", date);
		row.put("account_id", account);
		row.put("direction", direction);
		row.put("cash_flow_type", type);
		row.put("amount", amount);
		row.put("description", description);
		return row;
	}

	private static List<Map<String, String>> fixtureRows() throws IllegalStateException {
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
			for (int c = 0; c < CSV_COLUMNS.size(); c++) {
				row.put(CSV_COLUMNS.get(c), c < cells.length ? cells[c] : "");
			}
			rows.add(row);
		}
		return rows;
	}

	private static Map<String, JsonNode> expectedMetrics() throws IOException {
		JsonNode root = OBJECT_MAPPER.readTree(readResource("financial/expected.json"));
		Map<String, JsonNode> metrics = new LinkedHashMap<>();
		root.get("metrics").fields().forEachRemaining(entry -> metrics.put(entry.getKey(), entry.getValue()));
		return metrics;
	}

	private static String readResource(String path) {
		try (InputStream stream = FinancialMetricServiceTest.class.getClassLoader().getResourceAsStream(path)) {
			assertNotNull(stream, () -> "missing test resource " + path);
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
