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
package com.alibaba.cloud.ai.dataagent.util;

import com.alibaba.cloud.ai.dataagent.bo.schema.ResultSetBO;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricResult;
import com.fasterxml.jackson.core.type.TypeReference;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/**
 * Adapter between the financial metric domain results and the existing step_N result
 * structure of the DataAgent graph.
 *
 * <p>
 * The adapter deliberately reuses {@link ResultSetBO} so that the existing
 * ReportGenerator, SSE serialization and frontend rendering paths stay untouched. Every
 * financial value is transferred as a decimal string; no value ever passes through a
 * {@code double}. The report helpers implement a strict, deterministic rendering:
 * placeholders like {@code {{metric:M011}}} are replaced by verified values and every
 * other monetary value in the draft is rejected.
 *
 * @author Gorson POC
 */
public final class FinancialResultAdapter {

	public static final String COLUMN_METRIC_CODE = "metric_code";

	public static final String COLUMN_VALUE = "value";

	public static final String COLUMN_CURRENCY = "currency";

	public static final String COLUMN_PERIOD = "period";

	public static final String COLUMN_SCOPE = "scope";

	public static final String COLUMN_EVIDENCE_IDS = "evidence_ids";

	public static final String COLUMN_FIXTURE_ID = "fixture_id";

	public static final String COLUMN_INPUT_HASH = "input_hash";

	public static final String COLUMN_PLAN_HASH = "plan_hash";

	public static final String COLUMN_SCHEMA_VERSION = "schema_version";

	public static final List<String> RESULT_COLUMNS = List.of(COLUMN_METRIC_CODE, COLUMN_VALUE, COLUMN_CURRENCY,
			COLUMN_PERIOD, COLUMN_SCOPE, COLUMN_EVIDENCE_IDS, COLUMN_FIXTURE_ID, COLUMN_INPUT_HASH, COLUMN_PLAN_HASH,
			COLUMN_SCHEMA_VERSION);

	public static final Pattern METRIC_REFERENCE_PATTERN = Pattern.compile("\\{\\{metric:([A-Za-z0-9_]+)\\}\\}");

	private static final Pattern CURRENCY_PREFIX_AMOUNT = Pattern
		.compile("(?:[¥￥]|CNY|RMB|人民币)\\s*(-?[0-9][0-9,]*(?:\\.[0-9]{1,2})?)");

	private static final Pattern YUAN_SUFFIX_AMOUNT = Pattern
		.compile("(-?[0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(?:元|万元|亿元)");

	private static final Pattern DECIMAL_AMOUNT = Pattern.compile("(?<![0-9.])(-?[0-9][0-9,]*\\.[0-9]{2})(?![0-9])");

	/**
	 * Accepted representation of a metric amount: plain decimal string with scale at most
	 * two. Scientific notation and other BigDecimal accepted forms are rejected.
	 */
	private static final Pattern PLAIN_DECIMAL_AMOUNT = Pattern.compile("-?[0-9]+(?:\\.[0-9]{1,2})?");

	/**
	 * Deterministic Chinese display name of every POC metric. The Java side, not the
	 * model, renders the metric name next to the verified amount.
	 */
	private static final Map<String, String> METRIC_DISPLAY_NAMES = Map.ofEntries(
			Map.entry(FinancialMetricRequestConstants.M001, "现金流入总额"),
			Map.entry(FinancialMetricRequestConstants.M002, "现金流出总额"),
			Map.entry(FinancialMetricRequestConstants.M011, "经营活动现金流入"),
			Map.entry(FinancialMetricRequestConstants.M012, "经营活动现金流出"),
			Map.entry(FinancialMetricRequestConstants.M013, "经营活动净现金流"),
			Map.entry(FinancialMetricRequestConstants.M028, "筹资活动现金流入"));

	/**
	 * Unambiguous natural-language labels of a metric, used to detect an amount that is
	 * bound to the wrong metric (for example "经营活动现金流入为 {{metric:M012}}").
	 */
	private static final Map<String, List<String>> METRIC_ATTRIBUTION_LABELS = Map.ofEntries(
			Map.entry(FinancialMetricRequestConstants.M001, List.of("现金流入总额", "流入总额", "总流入")),
			Map.entry(FinancialMetricRequestConstants.M002, List.of("现金流出总额", "流出总额", "总流出")),
			Map.entry(FinancialMetricRequestConstants.M011,
					List.of("经营活动现金流入", "经营现金流入", "经营活动流入", "经营流入")),
			Map.entry(FinancialMetricRequestConstants.M012,
					List.of("经营活动现金流出", "经营现金流出", "经营活动流出", "经营流出")),
			Map.entry(FinancialMetricRequestConstants.M013,
					List.of("经营活动净现金流", "经营活动现金净流量", "经营净现金流", "净现金流")),
			Map.entry(FinancialMetricRequestConstants.M028,
					List.of("筹资活动现金流入", "筹资现金流入", "筹资活动流入", "筹资流入")));

	private static final String ATTRIBUTION_CLAUSE_DELIMITERS = "，,。；;！？!?、\n";

	private static final int ATTRIBUTION_LOOK_BACK_CHARS = 24;

	/**
	 * Chinese numeral characters that can form a real amount. Unit markers (万/亿) are
	 * deliberately excluded: "万元" alone is not a numeral amount.
	 */
	private static final String CHINESE_NUMERAL_CHARS = "零一二两三四五六七八九十百千壹贰叁肆伍陆柒捌玖拾佰仟";

	/**
	 * Chinese numeral amounts such as "一百五十万元" or "六十万" are never bound to a
	 * verified result and must be rejected.
	 */
	private static final Pattern CHINESE_MONETARY_AMOUNT = Pattern
		.compile("[零一二两三四五六七八九十百千万亿壹贰叁肆伍陆柒捌玖拾佰仟]+\\s*(?:万元|亿元|元|万|亿|块)");

	/** An Arabic amount that carries a currency or unit marker. */
	private static final Pattern ARABIC_UNIT_AMOUNT = Pattern
		.compile("[¥￥]?\\s*(-?[0-9][0-9,]*(?:\\.[0-9]+)?)\\s*(?:万元|亿元|元|万|亿|块|CNY|RMB|人民币)");

	private static final Pattern GROUPED_ARABIC_AMOUNT = Pattern.compile("[0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]+)?");

	private static final Pattern LARGE_BARE_INTEGER = Pattern.compile("(?<![0-9.-])[0-9]{4,}(?![0-9.])");

	private static final Pattern TWO_DECIMAL_AMOUNT = Pattern.compile("(?<![0-9.-])[0-9]+\\.[0-9]+(?![0-9])");

	private static final Pattern PERCENTAGE = Pattern.compile("[0-9]+(?:\\.[0-9]+)?%");

	private static final Pattern YEAR_TOKEN = Pattern.compile("(?<![0-9.-])(?:19|20)[0-9]{2}(?![0-9])");

	private static final Pattern METRIC_CODE_TOKEN = Pattern.compile("M[0-9]{3}");

	/** A unit that would change the meaning of a verified amount. */
	private static final Pattern PLACEHOLDER_UNIT_SUFFIX = Pattern.compile("\\}\\}\\s*(?:万元|亿元|万|亿)");

	private static final List<String> NEGATIVE_NET_CASH_FLOW_WORDS = List.of("为负", "负值", "净流出", "经营净流出",
			"现金净流出", "亏损", "入不敷出");

	private static final List<String> POSITIVE_NET_CASH_FLOW_WORDS = List.of("为正", "正值", "净流入", "经营净流入",
			"现金净流入", "盈余", "结余", "正现金流");

	private static final List<String> INFLOW_EXCEEDS_OUTFLOW_WORDS = List.of("流入大于流出", "流入规模大于流出", "收大于支");

	private static final List<String> OUTFLOW_EXCEEDS_INFLOW_WORDS = List.of("流出大于流入", "流出规模大于流入", "支大于收");

	private FinancialResultAdapter() {
	}

	/**
	 * Convert verified domain results into the existing ResultSetBO contract: one column
	 * list and string-only data cells.
	 * @param results verified results
	 * @return result set compatible with the original step_N JSON structure
	 */
	public static ResultSetBO toResultSetBO(List<FinancialMetricResult> results) {
		validateMetrics(results);
		List<Map<String, String>> data = new ArrayList<>();
		for (FinancialMetricResult result : results) {
			Map<String, String> row = new LinkedHashMap<>();
			row.put(COLUMN_METRIC_CODE, result.getMetricCode());
			row.put(COLUMN_VALUE, result.getValue());
			row.put(COLUMN_CURRENCY, result.getCurrency());
			row.put(COLUMN_PERIOD, result.getPeriod());
			row.put(COLUMN_SCOPE, result.getScope());
			row.put(COLUMN_EVIDENCE_IDS, toJsonArray(result.getEvidenceIds()));
			row.put(COLUMN_FIXTURE_ID, result.getFixtureId());
			row.put(COLUMN_INPUT_HASH, result.getInputHash());
			row.put(COLUMN_PLAN_HASH, result.getPlanHash());
			row.put(COLUMN_SCHEMA_VERSION, result.getSchemaVersion());
			data.add(row);
		}
		return ResultSetBO.builder().column(RESULT_COLUMNS).data(data).errorMsg(null).build();
	}

	/**
	 * Serialize verified results into the step_N JSON string stored in
	 * {@code SQL_EXECUTE_NODE_OUTPUT}.
	 * @param results verified results
	 * @return JSON string
	 */
	public static String toStepResultJson(List<FinancialMetricResult> results) {
		try {
			return JsonUtil.getObjectMapper().writeValueAsString(toResultSetBO(results));
		}
		catch (Exception ex) {
			throw new IllegalStateException("金融结果序列化失败: " + ex.getMessage(), ex);
		}
	}

	/**
	 * Parse a step_N financial result JSON string and enforce the financial schema.
	 * @param stepResultJson JSON string stored in the step map
	 * @return parsed result set
	 */
	public static ResultSetBO parseStepResult(String stepResultJson) {
		if (!StringUtils.hasText(stepResultJson)) {
			throw new IllegalArgumentException("金融结果 JSON 为空");
		}
		ResultSetBO resultSet;
		try {
			resultSet = JsonUtil.getObjectMapper().readValue(stepResultJson, ResultSetBO.class);
		}
		catch (Exception ex) {
			throw new IllegalArgumentException("金融结果 JSON 解析失败: " + ex.getMessage(), ex);
		}
		if (resultSet == null) {
			throw new IllegalArgumentException("金融结果 JSON 解析失败: 内容为空");
		}
		List<String> missing = new ArrayList<>();
		for (String column : RESULT_COLUMNS) {
			if (resultSet.getColumn() == null || !resultSet.getColumn().contains(column)) {
				missing.add(column);
			}
		}
		if (!missing.isEmpty()) {
			throw new IllegalArgumentException("金融结果缺少列: " + missing);
		}
		if (resultSet.getData() == null || resultSet.getData().isEmpty()) {
			throw new IllegalArgumentException("金融结果为空，禁止推进步骤");
		}
		if (StringUtils.hasText(resultSet.getErrorMsg())) {
			throw new IllegalArgumentException("金融结果包含错误信息: " + resultSet.getErrorMsg());
		}
		return resultSet;
	}

	/**
	 * Extract the string rows of a financial step result after schema validation.
	 * @param stepResultJson step JSON
	 * @return mutable copies of the rows
	 */
	public static List<Map<String, String>> extractRows(String stepResultJson) {
		ResultSetBO resultSet = parseStepResult(stepResultJson);
		List<Map<String, String>> rows = new ArrayList<>();
		for (Map<String, String> row : resultSet.getData()) {
			if (row == null) {
				throw new IllegalArgumentException("金融结果包含空行");
			}
			rows.add(new LinkedHashMap<>(row));
		}
		return rows;
	}

	/**
	 * Validate that the given results are complete and internally consistent.
	 * @param results results to validate
	 */
	public static void validateMetrics(List<FinancialMetricResult> results) {
		if (results == null || results.isEmpty()) {
			throw new IllegalArgumentException("金融指标结果为空");
		}
		Set<String> codes = new LinkedHashSet<>();
		Map<String, String> values = new LinkedHashMap<>();
		for (FinancialMetricResult result : results) {
			if (result == null) {
				throw new IllegalArgumentException("金融指标结果包含空值");
			}
			String code = result.getMetricCode();
			if (!StringUtils.hasText(code)) {
				throw new IllegalArgumentException("金融指标编码不能为空");
			}
			if (!codes.add(code)) {
				throw new IllegalArgumentException("金融指标结果重复: " + code);
			}
			requireText(code, "value", result.getValue());
			requireText(code, "currency", result.getCurrency());
			requireText(code, "period", result.getPeriod());
			requireText(code, "scope", result.getScope());
			requireText(code, "fixture_id", result.getFixtureId());
			requireText(code, "input_hash", result.getInputHash());
			requireText(code, "schema_version", result.getSchemaVersion());
			requirePlainAmount(code, result.getValue());
			if (result.getEvidenceIds() == null) {
				throw new IllegalArgumentException("金融指标 " + code + " 证据交易编号列表不能为空（零值应为空列表）");
			}
			// Zero-value metrics legitimately have no matching transaction: value 0.00 with
			// an empty evidence list is the defined zero-metric evidence semantics. A
			// non-zero value without evidence is a hard failure.
			if (result.getEvidenceIds().isEmpty()
					&& new BigDecimal(result.getValue()).compareTo(BigDecimal.ZERO) != 0) {
				throw new IllegalArgumentException("金融指标 " + code + " 缺少证据交易编号");
			}
			values.put(code, result.getValue());
		}
		if (values.containsKey(FinancialMetricRequestConstants.M011) && values.containsKey(FinancialMetricRequestConstants.M012)
				&& values.containsKey(FinancialMetricRequestConstants.M013)) {
			BigDecimal operatingIn = new BigDecimal(values.get(FinancialMetricRequestConstants.M011));
			BigDecimal operatingOut = new BigDecimal(values.get(FinancialMetricRequestConstants.M012));
			BigDecimal net = new BigDecimal(values.get(FinancialMetricRequestConstants.M013));
			if (operatingIn.subtract(operatingOut).compareTo(net) != 0) {
				throw new IllegalArgumentException("金融指标不一致: M013 必须等于 M011 - M012");
			}
		}
	}

	/**
	 * Validate the rows of a financial step for report rendering.
	 * @param rows rows extracted from a step result
	 */
	public static void validateForReport(List<Map<String, String>> rows) {
		if (rows == null || rows.isEmpty()) {
			throw new IllegalArgumentException("金融报告缺少已验证的指标结果");
		}
		Map<String, String> values = new LinkedHashMap<>();
		for (Map<String, String> row : rows) {
			String code = row.get(COLUMN_METRIC_CODE);
			if (!StringUtils.hasText(code)) {
				throw new IllegalArgumentException("金融结果行缺少 metric_code");
			}
			String value = row.get(COLUMN_VALUE);
			if (!StringUtils.hasText(value)) {
				throw new IllegalArgumentException("金融指标 " + code + " 缺少金额");
			}
			requirePlainAmount(code, value);
			String evidence = row.get(COLUMN_EVIDENCE_IDS);
			if (!StringUtils.hasText(evidence)) {
				throw new IllegalArgumentException("金融指标 " + code + " 缺少证据交易编号");
			}
			parseEvidenceIds(evidence);
			values.put(code, value);
		}
		boolean operating = values.containsKey(FinancialMetricRequestConstants.M011)
				|| values.containsKey(FinancialMetricRequestConstants.M012)
				|| values.containsKey(FinancialMetricRequestConstants.M013);
		if (operating) {
			for (String required : List.of(FinancialMetricRequestConstants.M011, FinancialMetricRequestConstants.M012,
					FinancialMetricRequestConstants.M013)) {
				if (!values.containsKey(required)) {
					throw new IllegalArgumentException("金融报告缺少必要指标: " + required);
				}
			}
			BigDecimal net = new BigDecimal(values.get(FinancialMetricRequestConstants.M013));
			BigDecimal expected = new BigDecimal(values.get(FinancialMetricRequestConstants.M011))
				.subtract(new BigDecimal(values.get(FinancialMetricRequestConstants.M012)));
			if (expected.compareTo(net) != 0) {
				throw new IllegalArgumentException("金融指标不一致: M013 必须等于 M011 - M012");
			}
		}
	}

	/**
	 * Replace {@code {{metric:Mxxx}}} placeholders with the verified metric values. Any
	 * reference to an unknown or missing metric fails.
	 * @param draft model draft
	 * @param rows verified rows
	 * @return draft with verified values
	 */
	public static String replaceMetricReferences(String draft, List<Map<String, String>> rows) {
		if (!StringUtils.hasText(draft)) {
			throw new IllegalArgumentException("金融报告草稿为空");
		}
		validateForReport(rows);
		Map<String, String> values = new LinkedHashMap<>();
		for (Map<String, String> row : rows) {
			values.put(row.get(COLUMN_METRIC_CODE), row.get(COLUMN_VALUE));
		}
		Matcher matcher = METRIC_REFERENCE_PATTERN.matcher(draft);
		StringBuilder builder = new StringBuilder();
		while (matcher.find()) {
			String code = matcher.group(1).toUpperCase(Locale.ROOT);
			String value = values.get(code);
			if (value == null) {
				throw new IllegalArgumentException("金融报告包含未知指标引用: {{metric:" + matcher.group(1) + "}}");
			}
			matcher.appendReplacement(builder, Matcher.quoteReplacement(value));
		}
		matcher.appendTail(builder);
		String replaced = builder.toString();
		// Every metric computed by the plan must be referenced: a single-metric request
		// must reference its metric, a six-metric request must reference all six.
		for (Map<String, String> row : rows) {
			String required = row.get(COLUMN_METRIC_CODE);
			boolean referenced = METRIC_REFERENCE_PATTERN.matcher(draft)
				.results()
				.anyMatch(match -> required.equalsIgnoreCase(match.group(1)));
			if (!referenced) {
				throw new IllegalArgumentException("金融报告缺少必要指标引用: {{metric:" + required + "}}");
			}
		}
		return replaced;
	}

	/**
	 * Validate the model draft and render it with verified values. This is the single
	 * entry point of the deterministic financial report path: placeholder syntax and
	 * attribution are checked, unbound monetary values (Arabic, Chinese numerals, 万/亿
	 * conversions) are rejected, narrative claims that contradict the verified metrics
	 * are rejected, then the placeholders are replaced by the verified decimal strings.
	 * @param draft model draft
	 * @param rows verified rows
	 * @return rendered draft that only contains verified amounts
	 */
	public static String renderValidatedReport(String draft, List<Map<String, String>> rows) {
		validateForReport(rows);
		validateDraft(draft, rows);
		String replaced = replaceMetricReferences(draft, rows);
		validateMonetaryValues(replaced, rows);
		if (replaced.contains("{{") || replaced.contains("}}") || replaced.contains("metric:")) {
			throw new IllegalArgumentException("金融报告包含未解析的指标占位符");
		}
		return replaced;
	}

	/**
	 * Strict validation of the model draft before any value is substituted: quantitative
	 * facts may only be expressed as {@code {{metric:Mxxx}}} placeholders.
	 * @param draft model draft
	 * @param rows verified rows
	 */
	public static void validateDraft(String draft, List<Map<String, String>> rows) {
		if (!StringUtils.hasText(draft)) {
			throw new IllegalArgumentException("金融报告草稿为空");
		}
		validateForReport(rows);
		validatePlaceholderSyntax(draft);
		validatePlaceholderAttribution(draft, rows);
		validatePlaceholderUnits(draft);
		String scrubbed = scrubLiteralNumbers(draft);
		validateChineseMonetaryAmounts(scrubbed);
		validateArabicMonetaryAmounts(scrubbed);
		validateClaimConsistency(draft, rows);
	}

	/**
	 * Deterministic display name of a metric, rendered by the Java side.
	 * @param metricCode metric code
	 * @return Chinese display name, or the raw code when unknown
	 */
	public static String metricDisplayName(String metricCode) {
		if (metricCode == null) {
			return "";
		}
		return METRIC_DISPLAY_NAMES.getOrDefault(metricCode.toUpperCase(Locale.ROOT), metricCode);
	}

	private static void validatePlaceholderSyntax(String draft) {
		List<int[]> validSpans = new ArrayList<>();
		Matcher matcher = METRIC_REFERENCE_PATTERN.matcher(draft);
		while (matcher.find()) {
			String code = matcher.group(1).toUpperCase(Locale.ROOT);
			if (!METRIC_DISPLAY_NAMES.containsKey(code)) {
				throw new IllegalArgumentException(
						"金融报告包含未知指标引用: {{metric:" + matcher.group(1) + "}}");
			}
			validSpans.add(new int[] { matcher.start(), matcher.end() });
		}
		int openIndex = draft.indexOf("{{");
		while (openIndex >= 0) {
			if (!startsAt(validSpans, openIndex)) {
				throw new IllegalArgumentException("金融报告包含未解析的指标占位符: 非法的指标引用语法");
			}
			openIndex = draft.indexOf("{{", openIndex + 2);
		}
		int closeIndex = draft.indexOf("}}");
		while (closeIndex >= 0) {
			if (!endsAt(validSpans, closeIndex + 2)) {
				throw new IllegalArgumentException("金融报告包含未解析的指标占位符: 非法的指标引用语法");
			}
			closeIndex = draft.indexOf("}}", closeIndex + 2);
		}
	}

	private static void validatePlaceholderAttribution(String draft, List<Map<String, String>> rows) {
		Set<String> codes = new LinkedHashSet<>();
		for (Map<String, String> row : rows) {
			codes.add(row.get(COLUMN_METRIC_CODE));
		}
		Matcher matcher = METRIC_REFERENCE_PATTERN.matcher(draft);
		while (matcher.find()) {
			String code = matcher.group(1).toUpperCase(Locale.ROOT);
			if (!codes.contains(code)) {
				// Unknown references are rejected by replaceMetricReferences.
				continue;
			}
			int clauseStart = lastDelimiterIndex(draft, matcher.start()) + 1;
			int clauseEnd = nextDelimiterIndex(draft, matcher.end());
			String before = draft.substring(clauseStart, matcher.start());
			String after = draft.substring(matcher.end(), clauseEnd);
			String beforeWindow = blankPlaceholders(
					before.length() > ATTRIBUTION_LOOK_BACK_CHARS ? before.substring(before.length() - ATTRIBUTION_LOOK_BACK_CHARS) : before);
			String afterWindow = blankPlaceholders(
					after.length() > ATTRIBUTION_LOOK_BACK_CHARS ? after.substring(0, ATTRIBUTION_LOOK_BACK_CHARS) : after);
			String conflicting = findConflictingLabel(beforeWindow, afterWindow, code, codes);
			if (conflicting != null) {
				throw new IllegalArgumentException("金融报告金额归属错配: 占位符 {{metric:" + code + "}} 附近出现了指标 "
						+ conflicting + " 的表述");
			}
		}
	}

	private static String findConflictingLabel(String before, String after, String placeholderCode, Set<String> codes) {
		String clause = before + " " + after;
		for (String code : codes) {
			if (code.equals(placeholderCode)) {
				continue;
			}
			for (String label : METRIC_ATTRIBUTION_LABELS.getOrDefault(code, List.of())) {
				if (clause.contains(label)) {
					return code;
				}
			}
		}
		return null;
	}


	private static String blankPlaceholders(String text) {
		return METRIC_REFERENCE_PATTERN.matcher(text).replaceAll(" ");
	}

	private static void validatePlaceholderUnits(String draft) {
		Matcher matcher = PLACEHOLDER_UNIT_SUFFIX.matcher(draft);
		if (matcher.find()) {
			throw new IllegalArgumentException("金融报告包含未绑定的金额单位: " + matcher.group());
		}
	}

	/**
	 * Remove the parts of the draft that are allowed to contain digits: placeholders,
	 * percentages and four digit years. Everything else that looks like an amount is
	 * rejected by the following checks.
	 */
	private static String scrubLiteralNumbers(String draft) {
		StringBuilder builder = new StringBuilder(draft);
		blankMatches(builder, METRIC_REFERENCE_PATTERN);
		blankMatches(builder, PERCENTAGE);
		blankMatches(builder, YEAR_TOKEN);
		return builder.toString();
	}

	private static void blankMatches(StringBuilder builder, Pattern pattern) {
		Matcher matcher = pattern.matcher(builder);
		while (matcher.find()) {
			for (int i = matcher.start(); i < matcher.end(); i++) {
				builder.setCharAt(i, ' ');
			}
		}
	}

	private static void validateChineseMonetaryAmounts(String text) {
		Matcher matcher = CHINESE_MONETARY_AMOUNT.matcher(text);
		while (matcher.find()) {
			// A bare unit marker such as "万元" is not a Chinese numeral amount; the match
			// must contain at least one real numeral character (万/亿 alone are units).
			String matched = matcher.group();
			boolean hasNumeral = false;
			for (int i = 0; i < matched.length(); i++) {
				if (CHINESE_NUMERAL_CHARS.indexOf(matched.charAt(i)) >= 0) {
					hasNumeral = true;
					break;
				}
			}
			if (hasNumeral) {
				throw new IllegalArgumentException("金融报告包含未绑定的中文金额: " + matched);
			}
		}
	}

	private static void validateArabicMonetaryAmounts(String text) {
		Matcher unitMatcher = ARABIC_UNIT_AMOUNT.matcher(text);
		if (unitMatcher.find()) {
			throw new IllegalArgumentException("金融报告包含未绑定的货币金额: " + unitMatcher.group());
		}
		Matcher groupedMatcher = GROUPED_ARABIC_AMOUNT.matcher(text);
		if (groupedMatcher.find()) {
			throw new IllegalArgumentException("金融报告包含未绑定的金额: " + groupedMatcher.group());
		}
		Matcher largeIntegerMatcher = LARGE_BARE_INTEGER.matcher(text);
		if (largeIntegerMatcher.find()) {
			throw new IllegalArgumentException("金融报告包含未绑定的整数金额: " + largeIntegerMatcher.group());
		}
		Matcher decimalMatcher = TWO_DECIMAL_AMOUNT.matcher(text);
		if (decimalMatcher.find()) {
			throw new IllegalArgumentException("金融报告包含未绑定的金额: " + decimalMatcher.group());
		}
	}

	private static void validateClaimConsistency(String draft, List<Map<String, String>> rows) {
		Map<String, BigDecimal> values = new LinkedHashMap<>();
		for (Map<String, String> row : rows) {
			values.put(row.get(COLUMN_METRIC_CODE), new BigDecimal(row.get(COLUMN_VALUE)));
		}
		for (String clause : draft.split("[，,。；;！？!?、\\n]+")) {
			String claim = clause.trim();
			if (claim.isEmpty() || claim.contains("非负") || claim.contains("非正")) {
				continue;
			}
			BigDecimal net = values.get(FinancialMetricRequestConstants.M013);
			if (net != null) {
				if (net.signum() >= 0 && containsAny(claim, NEGATIVE_NET_CASH_FLOW_WORDS)) {
					throw contradictoryClaim(claim);
				}
				if (net.signum() <= 0 && containsAny(claim, POSITIVE_NET_CASH_FLOW_WORDS)) {
					throw contradictoryClaim(claim);
				}
			}
			BigDecimal inflow = values.get(FinancialMetricRequestConstants.M011);
			BigDecimal outflow = values.get(FinancialMetricRequestConstants.M012);
			if (inflow != null && outflow != null) {
				if (inflow.compareTo(outflow) <= 0 && containsAny(claim, INFLOW_EXCEEDS_OUTFLOW_WORDS)) {
					throw contradictoryClaim(claim);
				}
				if (outflow.compareTo(inflow) <= 0 && containsAny(claim, OUTFLOW_EXCEEDS_INFLOW_WORDS)) {
					throw contradictoryClaim(claim);
				}
			}
		}
	}

	private static IllegalArgumentException contradictoryClaim(String claim) {
		String snippet = claim.length() > 40 ? claim.substring(0, 40) + "..." : claim;
		return new IllegalArgumentException("金融报告包含与已校验指标矛盾的定量描述: " + snippet);
	}

	private static boolean containsAny(String text, List<String> words) {
		for (String word : words) {
			if (text.contains(word)) {
				return true;
			}
		}
		return false;
	}

	private static int lastDelimiterIndex(String draft, int endExclusive) {
		int last = -1;
		for (int i = endExclusive - 1; i >= 0; i--) {
			if (ATTRIBUTION_CLAUSE_DELIMITERS.indexOf(draft.charAt(i)) >= 0) {
				last = i;
				break;
			}
		}
		return last;
	}

	private static int nextDelimiterIndex(String draft, int start) {
		for (int i = start; i < draft.length(); i++) {
			if (ATTRIBUTION_CLAUSE_DELIMITERS.indexOf(draft.charAt(i)) >= 0) {
				return i;
			}
		}
		return draft.length();
	}

	private static boolean startsAt(List<int[]> spans, int index) {
		for (int[] span : spans) {
			if (span[0] == index) {
				return true;
			}
		}
		return false;
	}

	private static boolean endsAt(List<int[]> spans, int endExclusive) {
		for (int[] span : spans) {
			if (span[1] == endExclusive) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Reject any monetary value in the draft that is not one of the verified metric
	 * values. This is the binding check that prevents the model from inventing numbers.
	 * @param text draft text after placeholder replacement
	 * @param rows verified rows
	 */
	public static void validateMonetaryValues(String text, List<Map<String, String>> rows) {
		if (!StringUtils.hasText(text)) {
			return;
		}
		Set<String> allowed = allowedAmountTokens(rows);
		checkUnboundAmounts(CURRENCY_PREFIX_AMOUNT.matcher(text), text, allowed);
		checkUnboundAmounts(YUAN_SUFFIX_AMOUNT.matcher(text), text, allowed);
		checkUnboundAmounts(DECIMAL_AMOUNT.matcher(text), text, allowed);
	}

	/**
	 * Deterministically render the metric table and the evidence table. The Java side,
	 * not the model, is responsible for rendering the amounts and the evidence.
	 * @param rows verified rows
	 * @return deterministic markdown section
	 */
	public static String buildMetricSection(List<Map<String, String>> rows) {
		validateForReport(rows);
		StringBuilder builder = new StringBuilder();
		builder.append("### 金融指标结果（Java 确定性渲染，金额与证据来自已验证结果）\n\n");
		builder.append("| 指标编码 | 指标名称 | 金额 | 币种 | 期间 | 口径 | fixture | 证据交易编号 |\n");
		builder.append("| --- | --- | --- | --- | --- | --- | --- | --- |\n");
		for (Map<String, String> row : rows) {
			builder.append("| ")
				.append(row.get(COLUMN_METRIC_CODE))
				.append(" | ")
				.append(metricDisplayName(row.get(COLUMN_METRIC_CODE)))
				.append(" | ")
				.append(row.get(COLUMN_VALUE))
				.append(" | ")
				.append(row.get(COLUMN_CURRENCY))
				.append(" | ")
				.append(row.get(COLUMN_PERIOD))
				.append(" | ")
				.append(row.get(COLUMN_SCOPE))
				.append(" | ")
				.append(row.get(COLUMN_FIXTURE_ID))
				.append(" | ")
				.append(String.join("、", parseEvidenceIds(row.get(COLUMN_EVIDENCE_IDS))))
				.append(" |\n");
		}
		return builder.toString();
	}

	/**
	 * Parse the JSON encoded evidence list.
	 * @param jsonArray JSON array string
	 * @return evidence ids
	 */
	public static List<String> parseEvidenceIds(String jsonArray) {
		try {
			List<String> ids = JsonUtil.getObjectMapper().readValue(jsonArray, new TypeReference<List<String>>() {
			});
			if (ids == null || ids.isEmpty()) {
				throw new IllegalArgumentException("金融指标证据交易编号为空");
			}
			return ids;
		}
		catch (IllegalArgumentException ex) {
			throw ex;
		}
		catch (Exception ex) {
			throw new IllegalArgumentException("金融指标证据交易编号不是合法的 JSON 数组: " + jsonArray, ex);
		}
	}

	private static void checkUnboundAmounts(Matcher matcher, String text, Set<String> allowed) {
		while (matcher.find()) {
			String token = matcher.group(1).replace(",", "");
			if (!allowed.contains(token)) {
				throw new IllegalArgumentException("金融报告包含未绑定的金额: " + matcher.group());
			}
		}
	}

	private static Set<String> allowedAmountTokens(List<Map<String, String>> rows) {
		Set<String> allowed = new LinkedHashSet<>();
		for (Map<String, String> row : rows) {
			String value = row.get(COLUMN_VALUE);
			if (!StringUtils.hasText(value)) {
				continue;
			}
			BigDecimal amount = new BigDecimal(value);
			allowed.add(value);
			allowed.add(amount.toPlainString());
			allowed.add(amount.setScale(2, RoundingMode.HALF_UP).toPlainString());
			allowed.add(amount.toPlainString().replace(".00", ""));
			allowed.add(formatWithThousands(amount));
			// Signed variants are derived from the signed value, so a verified negative
			// net cash flow is accepted while its absolute value is still rejected.
			allowed.add(amount.setScale(2, RoundingMode.HALF_UP).toPlainString().replace(".00", ""));
		}
		return allowed;
	}

	private static String formatWithThousands(BigDecimal amount) {
		boolean negative = amount.signum() < 0;
		String plain = amount.abs().toPlainString();
		int dot = plain.indexOf('.');
		String integerPart = dot < 0 ? plain : plain.substring(0, dot);
		String fractionPart = dot < 0 ? "" : plain.substring(dot);
		StringBuilder grouped = new StringBuilder();
		int count = 0;
		for (int i = integerPart.length() - 1; i >= 0; i--) {
			grouped.append(integerPart.charAt(i));
			count++;
			if (count % 3 == 0 && i > 0) {
				grouped.append(',');
			}
		}
		return (negative ? "-" : "") + grouped.reverse() + fractionPart;
	}

	private static String toJsonArray(List<String> values) {
		try {
			return JsonUtil.getObjectMapper().writeValueAsString(values == null ? List.of() : values);
		}
		catch (Exception ex) {
			throw new IllegalStateException("金融证据序列化失败: " + ex.getMessage(), ex);
		}
	}

	private static void requireText(String code, String field, String value) {
		if (!StringUtils.hasText(value)) {
			throw new IllegalArgumentException("金融指标 " + code + " 缺少字段: " + field);
		}
	}

	private static void requirePlainAmount(String code, String value) {
		if (value == null || !PLAIN_DECIMAL_AMOUNT.matcher(value).matches()) {
			throw new IllegalArgumentException("金融指标 " + code + " 的金额不是十进制字符串: " + value);
		}
	}

	/**
	 * Local constants of the report validation to keep the adapter independent from the
	 * request DTO at class initialization time.
	 */
	private static final class FinancialMetricRequestConstants {

		private static final String M001 = "M001";

		private static final String M002 = "M002";

		private static final String M011 = "M011";

		private static final String M012 = "M012";

		private static final String M013 = "M013";

		private static final String M028 = "M028";

		private FinancialMetricRequestConstants() {
		}

	}

}
