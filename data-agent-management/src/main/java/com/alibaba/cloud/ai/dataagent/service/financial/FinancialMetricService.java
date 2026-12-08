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

import com.alibaba.cloud.ai.dataagent.bo.DbConfigBO;
import com.alibaba.cloud.ai.dataagent.bo.schema.ResultSetBO;
import com.alibaba.cloud.ai.dataagent.connector.DbQueryParameter;
import com.alibaba.cloud.ai.dataagent.connector.accessor.Accessor;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricRequest;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricResult;
import com.alibaba.cloud.ai.dataagent.dto.planner.ExecutionStep;
import com.alibaba.cloud.ai.dataagent.dto.planner.Plan;
import com.alibaba.cloud.ai.dataagent.entity.AgentDatasource;
import com.alibaba.cloud.ai.dataagent.properties.FinancialPocProperties;
import com.alibaba.cloud.ai.dataagent.service.datasource.AgentDatasourceService;
import com.alibaba.cloud.ai.dataagent.util.DatabaseUtil;
import com.alibaba.cloud.ai.dataagent.util.JsonUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Financial metric service of the POC.
 *
 * <p>
 * The service is split into a pure calculation part ({@link #compute}) and a small data
 * access part ({@link #loadInput}). The pure part never touches Spring, an LLM, a
 * database or the file system, so the financial formulas can be tested in isolation. The
 * data access part resolves the agent's current datasource, revalidates the server side
 * authorization and executes one fixed, read-only query against the configured fixture
 * table.
 *
 * @author Gorson POC
 */
@Slf4j
@Service
@AllArgsConstructor
public class FinancialMetricService {

	public static final String SCHEMA_VERSION = "1.0";

	public static final String INPUT_HASH_VERSION = "financial-poc-input-v1";

	public static final String PLAN_HASH_VERSION = "financial-poc-plan-v1";

	public static final String DIRECTION_IN = "IN";

	public static final String DIRECTION_OUT = "OUT";

	public static final String CASH_FLOW_OPERATING = "OPERATING";

	public static final String CASH_FLOW_INVESTING = "INVESTING";

	public static final String CASH_FLOW_FINANCING = "FINANCING";

	public static final String SCOPE_GROSS = "GROSS";

	private static final Set<String> SUPPORTED_DIRECTIONS = Set.of(DIRECTION_IN, DIRECTION_OUT);

	private static final Set<String> SUPPORTED_CASH_FLOW_TYPES = Set.of(CASH_FLOW_OPERATING, CASH_FLOW_INVESTING,
			CASH_FLOW_FINANCING);

	private static final List<String> SELECT_COLUMNS = List.of("transaction_id", "transaction_date", "account_id",
			"direction", "cash_flow_type", "amount", "description");

	private static final int AMOUNT_SCALE = 2;

	private static final String AMOUNT_PATTERN = "[0-9]+(\\.[0-9]{1,2})?";

	/**
	 * Periods are {@code yyyy-MM} month buckets; the strict pattern avoids treating
	 * arbitrary prefixes (for example "2026-1") as an authorized range.
	 */
	private static final Pattern PERIOD_PATTERN = Pattern.compile("\\d{4}-(0[1-9]|1[0-2])");

	/**
	 * Operating cash flow metrics form an inseparable trio: a request that asks for
	 * operating cash flow analysis must include M011, M012 and M013. M013 alone is
	 * accepted as a single-metric operating net cash flow request (S4 requirement).
	 */
	private static final List<String> OPERATING_METRICS = List.of(FinancialMetricRequest.M011,
			FinancialMetricRequest.M012, FinancialMetricRequest.M013);

	/**
	 * Only the MySQL JDBC target is supported by the POC authorization model.
	 */
	private static final String JDBC_MYSQL_PREFIX = "jdbc:mysql://";

	private final DatabaseUtil databaseUtil;

	private final AgentDatasourceService agentDatasourceService;

	private final FinancialPocProperties properties;

	/**
	 * Load the authorized fixture rows and calculate the requested metrics.
	 * @param agentId agent id taken from the graph state
	 * @param request normalized request coming from the execution step
	 * @param planHash normalized plan fingerprint
	 * @return calculation result
	 */
	public FinancialCalculation calculate(Long agentId, FinancialMetricRequest request, String planHash) {
		LoadedFinancialInput input = loadInput(agentId);
		return compute(request, input, planHash);
	}

	/**
	 * Load the fixture rows of the agent's current datasource and revalidate the
	 * server-side authorization facts.
	 * @param agentId agent id
	 * @return loaded input
	 */
	public LoadedFinancialInput loadInput(Long agentId) {
		validateCapability(agentId);
		AgentDatasource activeDatasource = agentDatasourceService.getCurrentAgentDatasource(agentId);
		Integer datasourceId = activeDatasource.getDatasourceId();
		if (!properties.isDatasourceAllowed(datasourceId)) {
			throw new IllegalStateException("数据源未获金融能力授权: agentId=" + agentId + ", datasourceId=" + datasourceId);
		}
		DbConfigBO dbConfig = databaseUtil.getAgentDbConfig(agentId);
		if (dbConfig == null) {
			throw new IllegalStateException("无法解析 Agent 的数据源配置: " + agentId);
		}
		validateJdbcDatasourceIdentity(datasourceId, dbConfig);
		Accessor accessor = databaseUtil.getAgentAccessor(agentId);
		DbQueryParameter queryParameter = new DbQueryParameter();
		queryParameter.setSchema(dbConfig.getSchema());
		queryParameter.setSql(buildSelectSql());
		ResultSetBO resultSet;
		try {
			resultSet = accessor.executeSqlAndReturnObject(dbConfig, queryParameter);
		}
		catch (Exception ex) {
			throw new IllegalStateException("金融指标取数失败: " + ex.getMessage(), ex);
		}
		if (resultSet == null || StringUtils.hasText(resultSet.getErrorMsg())) {
			throw new IllegalStateException(
					"金融指标取数失败: " + (resultSet == null ? "空结果" : resultSet.getErrorMsg()));
		}
		List<RawTransaction> rows = toRawTransactions(resultSet.getData());
		if (rows.size() > properties.getMaxTransactions()) {
			throw new IllegalStateException("金融指标取数超过上限: " + rows.size() + " > " + properties.getMaxTransactions());
		}
		validateSourceRows(rows);
		String sourceIdentity = resolveSourceIdentity(datasourceId, dbConfig);
		log.debug("Loaded {} financial fixture rows from datasource {} for agent {}", rows.size(), datasourceId,
				agentId);
		return new LoadedFinancialInput(agentId, datasourceId, sourceIdentity, dbConfig.getSchema(), rows);
	}

	/**
	 * Pure calculation of the six POC metrics. This method is independent from Spring,
	 * the LLM and the database.
	 * @param request request to validate and calculate
	 * @param input previously loaded, immutable transaction rows
	 * @param planHash normalized plan fingerprint
	 * @return verified calculation result
	 */
	public FinancialCalculation compute(FinancialMetricRequest request, LoadedFinancialInput input, String planHash) {
		if (input == null) {
			throw new IllegalArgumentException("金融指标输入不能为空");
		}
		FinancialMetricRequest normalized = normalizeAndValidateRequest(request);
		List<RawTransaction> rangeRows = filterAuthorizedRange(input.rows(), normalized);
		if (rangeRows.isEmpty()) {
			throw new IllegalStateException("金融计算结果为空: 授权范围内没有可用交易记录（EMPTY_INPUT）");
		}
		validateRangeRows(rangeRows);
		String inputHash = calculateInputHash(input, normalized);
		String effectivePlanHash = StringUtils.hasText(planHash) ? planHash : "";
		List<FinancialMetricResult> results = new ArrayList<>();
		for (String metricCode : normalized.getMetricCodes()) {
			results.add(calculateMetric(metricCode, rangeRows, normalized, inputHash, effectivePlanHash));
		}
		return new FinancialCalculation(List.copyOf(results), inputHash, effectivePlanHash, rangeRows.size(),
				input.rows().size() - rangeRows.size());
	}

	/**
	 * Recalculate the input fingerprint from freshly loaded data. Used by the report node
	 * to detect data changes before generating a financial report.
	 * @param input loaded input
	 * @param request request carrying the authorized range
	 * @return input fingerprint
	 */
	public String calculateInputHash(LoadedFinancialInput input, FinancialMetricRequest request) {
		FinancialMetricRequest normalized = normalizeAndValidateRequest(request);
		return calculateInputHashInternal(input, normalized);
	}

	private String calculateInputHashInternal(LoadedFinancialInput input, FinancialMetricRequest request) {
		StringBuilder builder = new StringBuilder(INPUT_HASH_VERSION);
		builder.append("\nfixture_id=").append(nullToEmpty(request.getFixtureId()));
		builder.append("\nperiod=").append(nullToEmpty(request.getPeriod()));
		builder.append("\nscope=").append(nullToEmpty(request.getScope()));
		builder.append("\ncurrency=").append(nullToEmpty(request.getCurrency()));
		builder.append("\ndatasource=").append(nullToEmpty(input.sourceIdentity()));
		builder.append("\nrows=").append(input.rows().size());
		List<String> lines = new ArrayList<>();
		for (RawTransaction row : input.rows()) {
			lines.add(String.join("|", escape(row.transactionId()), escape(row.transactionDate()),
					escape(row.accountId()), escape(row.direction()), escape(row.cashFlowType()),
					escape(row.amount()), escape(row.description())));
		}
		lines.sort(Comparator.naturalOrder());
		for (String line : lines) {
			builder.append("\nrow=").append(line);
		}
		return sha256Hex(builder.toString());
	}

	/**
	 * Normalize and validate a financial metric request against the server-side
	 * authorized range. Missing range fields are filled from the server configuration;
	 * mismatching values are rejected.
	 * @param request raw request
	 * @return normalized request
	 */
	public FinancialMetricRequest normalizeAndValidateRequest(FinancialMetricRequest request) {
		properties.validateConfiguration();
		if (!properties.isEnabled()) {
			throw new IllegalStateException("金融能力未启用");
		}
		if (request == null) {
			throw new IllegalArgumentException("financial_metrics 参数不能为空");
		}
		if (request.getMetricCodes() == null || request.getMetricCodes().isEmpty()) {
			throw new IllegalArgumentException("financial_metrics.metric_codes 不能为空");
		}
		List<String> codes = new ArrayList<>();
		for (String rawCode : request.getMetricCodes()) {
			if (!StringUtils.hasText(rawCode)) {
				throw new IllegalArgumentException("financial_metrics.metric_codes 包含空指标");
			}
			String code = rawCode.trim().toUpperCase(Locale.ROOT);
			if (!FinancialMetricRequest.SUPPORTED_METRIC_CODES.contains(code)) {
				throw new IllegalArgumentException("未知金融指标: " + rawCode);
			}
			if (codes.contains(code)) {
				throw new IllegalArgumentException("金融指标重复: " + code);
			}
			if (!properties.getMetricCodes().contains(code)) {
				throw new IllegalArgumentException("金融指标未获服务端授权: " + code);
			}
			codes.add(code);
		}
		boolean hasOperating = codes.stream().anyMatch(OPERATING_METRICS::contains);
		boolean hasAllOperating = codes.containsAll(OPERATING_METRICS);
		boolean m013Alone = codes.size() == 1 && codes.contains(FinancialMetricRequest.M013);
		FinancialMetricRequest normalized = new FinancialMetricRequest();
		normalized.setMetricCodes(codes);
		String period = requireAuthorized("period", request.getPeriod(), properties.getPeriod(), false);
		if (!PERIOD_PATTERN.matcher(period).matches()) {
			throw new IllegalArgumentException("金融指标 period 格式非法: " + period + "（应为 yyyy-MM）");
		}
		try {
			java.time.YearMonth.parse(period);
		}
		catch (DateTimeParseException ex) {
			throw new IllegalArgumentException("金融指标 period 非法: " + period + "（应为 yyyy-MM）");
		}
		normalized.setPeriod(period);
		normalized.setScope(
				requireAuthorized("scope", request.getScope(), properties.getScope(), true).toUpperCase(Locale.ROOT));
		normalized.setCurrency(
				requireAuthorized("currency", request.getCurrency(), properties.getCurrency(), true)
					.toUpperCase(Locale.ROOT));
		normalized.setFixtureId(requireAuthorized("fixture_id", request.getFixtureId(), properties.getFixtureId(),
				false));
		if (!SCOPE_GROSS.equalsIgnoreCase(normalized.getScope())) {
			throw new IllegalArgumentException("不支持的金融指标口径: " + normalized.getScope() + "（仅支持 GROSS）");
		}
		if (hasOperating && !hasAllOperating && !m013Alone) {
			throw new IllegalArgumentException("经营现金流指标必须同时包含 M011、M012、M013（或单独请求 M013）");
		}
		return normalized;
	}

	private String requireAuthorized(String field, String provided, String authorized, boolean ignoreCase) {
		if (!StringUtils.hasText(provided)) {
			return authorized;
		}
		String expected = ignoreCase ? authorized.toLowerCase(Locale.ROOT) : authorized;
		String actual = ignoreCase ? provided.trim().toLowerCase(Locale.ROOT) : provided.trim();
		if (!expected.equals(actual)) {
			throw new IllegalArgumentException("金融指标 " + field + " 与授权范围不一致: " + provided);
		}
		return authorized;
	}

	private List<RawTransaction> filterAuthorizedRange(List<RawTransaction> rows, FinancialMetricRequest request) {
		List<RawTransaction> result = new ArrayList<>();
		for (RawTransaction row : rows) {
			if (!properties.getAccountId().equals(trim(row.accountId()))) {
				continue;
			}
			String transactionDate = trim(row.transactionDate());
			if (!transactionDate.startsWith(request.getPeriod() + "-")) {
				continue;
			}
			result.add(row);
		}
		return result;
	}

	/**
	 * Validate completeness and format of every loaded source row before any range
	 * filtering. Malformed dates, missing required fields and illegal amounts are
	 * rejected instead of being silently dropped.
	 * @param rows loaded rows
	 */
	private void validateSourceRows(List<RawTransaction> rows) {
		for (RawTransaction row : rows) {
			if (row == null) {
				throw new IllegalArgumentException("金融交易记录包含空行");
			}
			String transactionId = trim(row.transactionId());
			if (!StringUtils.hasText(transactionId)) {
				throw new IllegalArgumentException("交易编号不能为空");
			}
			String transactionDate = trim(row.transactionDate());
			if (!StringUtils.hasText(transactionDate)) {
				throw new IllegalArgumentException("交易日期不能为空（交易编号 " + transactionId + "）");
			}
			try {
				LocalDate.parse(transactionDate, DateTimeFormatter.ISO_LOCAL_DATE);
			}
			catch (DateTimeParseException ex) {
				throw new IllegalArgumentException(
						"非法交易日期: " + row.transactionDate() + "（交易编号 " + transactionId + "）");
			}
			if (!StringUtils.hasText(trim(row.accountId()))) {
				throw new IllegalArgumentException("账户不能为空（交易编号 " + transactionId + "）");
			}
			if (!StringUtils.hasText(trim(row.direction()))) {
				throw new IllegalArgumentException("交易方向不能为空（交易编号 " + transactionId + "）");
			}
			if (!StringUtils.hasText(trim(row.cashFlowType()))) {
				throw new IllegalArgumentException("现金流分类不能为空（交易编号 " + transactionId + "）");
			}
			parseAmount(row.amount());
		}
	}

	private void validateRangeRows(List<RawTransaction> rows) {
		Set<String> transactionIds = new LinkedHashSet<>();
		for (RawTransaction row : rows) {
			String transactionId = trim(row.transactionId());
			if (!StringUtils.hasText(transactionId)) {
				throw new IllegalArgumentException("交易编号不能为空");
			}
			if (!transactionIds.add(transactionId)) {
				throw new IllegalArgumentException("交易编号重复: " + transactionId);
			}
			String direction = trim(row.direction()).toUpperCase(Locale.ROOT);
			if (!SUPPORTED_DIRECTIONS.contains(direction)) {
				throw new IllegalArgumentException("未知交易方向: " + row.direction() + "（交易编号 " + transactionId + "）");
			}
			String cashFlowType = trim(row.cashFlowType()).toUpperCase(Locale.ROOT);
			if (!SUPPORTED_CASH_FLOW_TYPES.contains(cashFlowType)) {
				throw new IllegalArgumentException(
						"未知现金流分类: " + row.cashFlowType() + "（交易编号 " + transactionId + "）");
			}
			parseAmount(row.amount());
		}
	}

	private FinancialMetricResult calculateMetric(String metricCode, List<RawTransaction> rows,
			FinancialMetricRequest request, String inputHash, String planHash) {
		List<String> evidenceIds = new ArrayList<>();
		BigDecimal value;
		switch (metricCode) {
			case FinancialMetricRequest.M001 -> {
				value = BigDecimal.ZERO;
				for (RawTransaction row : rows) {
					if (isDirection(row, DIRECTION_IN)) {
						value = value.add(parseAmount(row.amount()));
						evidenceIds.add(trim(row.transactionId()));
					}
				}
			}
			case FinancialMetricRequest.M002 -> {
				value = BigDecimal.ZERO;
				for (RawTransaction row : rows) {
					if (isDirection(row, DIRECTION_OUT)) {
						value = value.add(parseAmount(row.amount()));
						evidenceIds.add(trim(row.transactionId()));
					}
				}
			}
			case FinancialMetricRequest.M011 -> {
				value = sumByDirectionAndType(rows, DIRECTION_IN, CASH_FLOW_OPERATING, evidenceIds);
			}
			case FinancialMetricRequest.M012 -> {
				value = sumByDirectionAndType(rows, DIRECTION_OUT, CASH_FLOW_OPERATING, evidenceIds);
			}
			case FinancialMetricRequest.M013 -> {
				BigDecimal operatingIn = sumByDirectionAndType(rows, DIRECTION_IN, CASH_FLOW_OPERATING, evidenceIds);
				BigDecimal operatingOut = sumByDirectionAndType(rows, DIRECTION_OUT, CASH_FLOW_OPERATING, evidenceIds);
				value = operatingIn.subtract(operatingOut);
			}
			case FinancialMetricRequest.M028 -> {
				value = sumByDirectionAndType(rows, DIRECTION_IN, CASH_FLOW_FINANCING, evidenceIds);
			}
			default -> throw new IllegalArgumentException("未知金融指标: " + metricCode);
		}
		evidenceIds = new ArrayList<>(new LinkedHashSet<>(evidenceIds));
		evidenceIds.sort(Comparator.naturalOrder());
		return FinancialMetricResult.builder()
			.metricCode(metricCode)
			.value(value.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP).toPlainString())
			.currency(request.getCurrency())
			.period(request.getPeriod())
			.scope(request.getScope())
			.evidenceIds(List.copyOf(evidenceIds))
			.fixtureId(request.getFixtureId())
			.inputHash(inputHash)
			.planHash(planHash)
			.schemaVersion(SCHEMA_VERSION)
			.build();
	}

	private BigDecimal sumByDirectionAndType(List<RawTransaction> rows, String direction, String cashFlowType,
			List<String> evidenceIds) {
		BigDecimal sum = BigDecimal.ZERO;
		for (RawTransaction row : rows) {
			if (isDirection(row, direction) && cashFlowType.equalsIgnoreCase(trim(row.cashFlowType()))) {
				sum = sum.add(parseAmount(row.amount()));
				evidenceIds.add(trim(row.transactionId()));
			}
		}
		return sum;
	}

	private boolean isDirection(RawTransaction row, String direction) {
		return direction.equalsIgnoreCase(trim(row.direction()));
	}

	/**
	 * Parse a decimal amount without ever going through a {@code double}.
	 * @param raw raw database value
	 * @return parsed amount
	 * @throws IllegalArgumentException when the amount is illegal
	 */
	public static BigDecimal parseAmount(String raw) {
		if (!StringUtils.hasText(raw)) {
			throw new IllegalArgumentException("非法金额: 金额为空");
		}
		String value = raw.trim();
		if (!value.matches(AMOUNT_PATTERN)) {
			throw new IllegalArgumentException("非法金额: " + raw);
		}
		BigDecimal amount = new BigDecimal(value);
		if (amount.signum() < 0) {
			throw new IllegalArgumentException("非法金额: 金额不能为负数: " + raw);
		}
		if (amount.compareTo(BigDecimal.valueOf(1_000_000_000_000_000L)) > 0) {
			throw new IllegalArgumentException("非法金额: 金额超出允许范围: " + raw);
		}
		return amount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
	}

	/**
	 * Normalize a plan into a stable fingerprint. The fingerprint covers the normalized
	 * plan and the position of every step, so a changed plan or changed step position is
	 * detected before a financial report is generated.
	 * @param plan parsed plan
	 * @return plan fingerprint
	 */
	public static String calculatePlanHash(Plan plan) {
		if (plan == null || plan.getExecutionPlan() == null) {
			throw new IllegalArgumentException("计划为空，无法计算计划指纹");
		}
		List<Map<String, Object>> steps = new ArrayList<>();
		int position = 0;
		for (ExecutionStep step : plan.getExecutionPlan()) {
			position++;
			Map<String, Object> stepMap = new LinkedHashMap<>();
			stepMap.put("position", position);
			stepMap.put("step", step.getStep());
			stepMap.put("tool_to_use", step.getToolToUse());
			ExecutionStep.ToolParameters parameters = step.getToolParameters();
			if (parameters != null) {
				stepMap.put("instruction", parameters.getInstruction());
				stepMap.put("summary_and_recommendations", parameters.getSummaryAndRecommendations());
				FinancialMetricRequest financialMetrics = parameters.getFinancialMetrics();
				if (financialMetrics != null) {
					stepMap.put("financial_metrics", canonicalFinancialMetrics(financialMetrics));
				}
			}
			steps.add(stepMap);
		}
		Map<String, Object> root = new LinkedHashMap<>();
		root.put("plan_hash_version", PLAN_HASH_VERSION);
		root.put("steps", steps);
		try {
			return sha256Hex(JsonUtil.getObjectMapper().writeValueAsString(root));
		}
		catch (Exception ex) {
			throw new IllegalStateException("计划指纹计算失败: " + ex.getMessage(), ex);
		}
	}

	private static Map<String, Object> canonicalFinancialMetrics(FinancialMetricRequest request) {
		Map<String, Object> map = new LinkedHashMap<>();
		List<String> codes = request.getMetricCodes() == null ? List.of() : new ArrayList<>(request.getMetricCodes());
		codes.sort(Comparator.naturalOrder());
		map.put("metric_codes", codes);
		map.put("period", request.getPeriod());
		map.put("scope", request.getScope());
		map.put("currency", request.getCurrency());
		map.put("fixture_id", request.getFixtureId());
		return map;
	}

	private List<RawTransaction> toRawTransactions(List<Map<String, String>> data) {
		List<RawTransaction> rows = new ArrayList<>();
		if (data == null) {
			return rows;
		}
		for (Map<String, String> row : data) {
			rows.add(new RawTransaction(columnValue(row, "transaction_id"), columnValue(row, "transaction_date"),
					columnValue(row, "account_id"), columnValue(row, "direction"),
					columnValue(row, "cash_flow_type"), columnValue(row, "amount"),
					columnValue(row, "description")));
		}
		return rows;
	}

	private String columnValue(Map<String, String> row, String column) {
		if (row == null) {
			return null;
		}
		if (row.containsKey(column)) {
			return row.get(column);
		}
		for (Map.Entry<String, String> entry : row.entrySet()) {
			if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(column)) {
				return entry.getValue();
			}
		}
		return null;
	}

	private String buildSelectSql() {
		return "SELECT " + String.join(", ", SELECT_COLUMNS) + " FROM " + properties.getTableName();
	}

	private String resolveSourceIdentity(Integer datasourceId, DbConfigBO dbConfig) {
		JdbcTarget target = parseJdbcTarget(dbConfig.getUrl());
		return datasourceId + "|" + nullToEmpty(dbConfig.getSchema()) + "|" + target.host() + ":" + target.port() + "/"
				+ target.database() + "|" + trim(dbConfig.getUsername());
	}

	/**
	 * Verify that the JDBC target actually used by the Accessor still matches the
	 * server-side authorized identity. This rejects the case where the datasource id did
	 * not change but its connection settings (host, port, database, schema or account)
	 * were modified, so an already authorized datasource id can never be redirected to a
	 * different database.
	 * @param datasourceId datasource id bound to the agent
	 * @param dbConfig connection configuration resolved for the agent
	 */
	public void validateJdbcDatasourceIdentity(Integer datasourceId, DbConfigBO dbConfig) {
		if (!properties.isDatasourceAllowed(datasourceId)) {
			throw new IllegalStateException("数据源未获金融能力授权: datasourceId=" + datasourceId);
		}
		if (dbConfig == null) {
			throw new IllegalStateException("无法解析金融数据源连接配置: datasourceId=" + datasourceId);
		}
		JdbcTarget target = parseJdbcTarget(dbConfig.getUrl());
		if (!properties.isJdbcHostAllowed(target.host())) {
			throw new IllegalStateException("金融数据源 JDBC 主机未获授权: host=" + target.host() + "（授权主机: "
					+ properties.getAllowedJdbcHosts() + "）");
		}
		if (properties.getAllowedJdbcPort() != null && !properties.getAllowedJdbcPort().equals(target.port())) {
			throw new IllegalStateException("金融数据源 JDBC 端口与授权不一致: port=" + target.port() + "（授权端口: "
					+ properties.getAllowedJdbcPort() + "）");
		}
		String expectedDatabase = properties.getAllowedDatabase();
		if (StringUtils.hasText(expectedDatabase)) {
			if (!expectedDatabase.equalsIgnoreCase(target.database())) {
				throw new IllegalStateException("金融数据源 JDBC 数据库与授权不一致: database=" + target.database()
						+ "（授权数据库: " + expectedDatabase + "）");
			}
			if (!expectedDatabase.equalsIgnoreCase(trim(dbConfig.getSchema()))) {
				throw new IllegalStateException("金融数据源 schema 与授权不一致: schema=" + trim(dbConfig.getSchema())
						+ "（授权数据库: " + expectedDatabase + "）");
			}
		}
		String expectedUsername = properties.getAllowedJdbcUsername();
		if (StringUtils.hasText(expectedUsername) && !expectedUsername.equals(trim(dbConfig.getUsername()))) {
			throw new IllegalStateException("金融数据源 JDBC 账号与授权不一致: username=" + trim(dbConfig.getUsername())
					+ "（授权账号: " + expectedUsername + "）");
		}
	}

	private JdbcTarget parseJdbcTarget(String url) {
		if (!StringUtils.hasText(url)) {
			throw new IllegalStateException("金融数据源连接串为空，无法校验数据源身份");
		}
		String trimmed = url.trim();
		if (!trimmed.toLowerCase(Locale.ROOT).startsWith(JDBC_MYSQL_PREFIX)) {
			throw new IllegalStateException("金融数据源连接串类型非法: " + sanitizeJdbcTarget(trimmed));
		}
		String remainder = trimmed.substring(JDBC_MYSQL_PREFIX.length());
		int queryIndex = remainder.indexOf('?');
		if (queryIndex >= 0) {
			remainder = remainder.substring(0, queryIndex);
		}
		int slashIndex = remainder.indexOf('/');
		if (slashIndex <= 0) {
			throw new IllegalStateException("金融数据源连接串缺少主机或数据库: " + sanitizeJdbcTarget(trimmed));
		}
		String authority = remainder.substring(0, slashIndex);
		String database = remainder.substring(slashIndex + 1);
		if (!StringUtils.hasText(database) || database.contains("/")) {
			throw new IllegalStateException("金融数据源连接串数据库非法: " + sanitizeJdbcTarget(trimmed));
		}
		String host;
		Integer port;
		int colonIndex = authority.lastIndexOf(':');
		if (colonIndex < 0) {
			host = authority;
			port = 3306;
		}
		else {
			host = authority.substring(0, colonIndex);
			String portText = authority.substring(colonIndex + 1);
			try {
				port = Integer.valueOf(portText);
			}
			catch (NumberFormatException ex) {
				throw new IllegalStateException("金融数据源连接串端口非法: " + sanitizeJdbcTarget(trimmed));
			}
		}
		if (!StringUtils.hasText(host) || host.contains("[") || host.contains("]")) {
			throw new IllegalStateException("金融数据源连接串主机非法: " + sanitizeJdbcTarget(trimmed));
		}
		return new JdbcTarget(host, port, database);
	}

	private static String sanitizeJdbcTarget(String url) {
		int queryIndex = url.indexOf('?');
		return queryIndex < 0 ? url : url.substring(0, queryIndex);
	}

	private void validateCapability(Long agentId) {
		if (agentId == null) {
			throw new IllegalStateException("Agent ID 不能为空，无法校验金融能力授权");
		}
		properties.validateConfiguration();
		if (!properties.isEnabled()) {
			throw new IllegalStateException("金融能力未启用");
		}
		if (!properties.isAgentAllowed(agentId)) {
			throw new IllegalStateException("Agent 未获金融能力授权: " + agentId);
		}
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}

	private static String nullToEmpty(String value) {
		return value == null ? "" : value;
	}

	private static String escape(String value) {
		if (value == null) {
			return "";
		}
		return value.replace("\\", "\\\\").replace("|", "\\|").replace("\n", "\\n").replace("\r", "\\r");
	}

	private static String sha256Hex(String content) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hash = digest.digest(content.getBytes(StandardCharsets.UTF_8));
			StringBuilder hex = new StringBuilder(hash.length * 2);
			for (byte b : hash) {
				hex.append(String.format("%02x", b));
			}
			return hex.toString();
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 不可用", ex);
		}
	}

	/**
	 * Parsed JDBC target used to verify the actual datasource identity.
	 */
	public record JdbcTarget(String host, Integer port, String database) {
	}

	/**
	 * Immutable raw transaction row as loaded from the fixture table.
	 */
	public record RawTransaction(String transactionId, String transactionDate, String accountId, String direction,
			String cashFlowType, String amount, String description) {
	}

	/**
	 * Immutable loaded input including the real datasource identity.
	 */
	public record LoadedFinancialInput(Long agentId, Integer datasourceId, String sourceIdentity, String schemaName,
			List<RawTransaction> rows) {

		public LoadedFinancialInput {
			rows = rows == null ? List.of() : List.copyOf(rows);
		}

	}

	/**
	 * Immutable calculation result. The excluded count documents rows that were filtered
	 * out by the authorized range.
	 */
	public record FinancialCalculation(List<FinancialMetricResult> results, String inputHash, String planHash,
			int transactionCount, int excludedCount) {

		public FinancialCalculation {
			results = results == null ? List.of() : List.copyOf(results);
		}

	}

}
