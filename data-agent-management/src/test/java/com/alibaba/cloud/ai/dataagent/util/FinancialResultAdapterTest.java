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

import static org.junit.jupiter.api.Assertions.*;

import com.alibaba.cloud.ai.dataagent.bo.schema.ResultSetBO;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Unit tests of the financial result adapter.
 *
 * <p>
 * The tests prove that the original {@code ResultSetBO} contract is reused, that no value
 * passes through a double and that the report reference binding rejects unbound or
 * inconsistent amounts.
 *
 * @author Gorson POC
 */
class FinancialResultAdapterTest {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	@Test
	void toResultSetBO_reusesTheOriginalContractWithStringCellsOnly() {
		ResultSetBO resultSet = FinancialResultAdapter
			.toResultSetBO(List.of(metric("M011", "1000000.00", "T001", "T002"),
					metric("M012", "400000.00", "T004", "T005"), metric("M013", "600000.00", "T001", "T002", "T004",
							"T005")));

		assertEquals(FinancialResultAdapter.RESULT_COLUMNS, resultSet.getColumn());
		assertNull(resultSet.getErrorMsg());
		assertEquals(3, resultSet.getData().size());
		Map<String, String> first = resultSet.getData().get(0);
		assertEquals("M011", first.get(FinancialResultAdapter.COLUMN_METRIC_CODE));
		assertEquals("1000000.00", first.get(FinancialResultAdapter.COLUMN_VALUE));
		assertEquals("CNY", first.get(FinancialResultAdapter.COLUMN_CURRENCY));
		assertEquals("2026-01", first.get(FinancialResultAdapter.COLUMN_PERIOD));
		assertEquals("GROSS", first.get(FinancialResultAdapter.COLUMN_SCOPE));
		assertEquals("[\"T001\",\"T002\"]", first.get(FinancialResultAdapter.COLUMN_EVIDENCE_IDS));
		assertEquals("POC-202601-v1", first.get(FinancialResultAdapter.COLUMN_FIXTURE_ID));
		assertEquals("input-hash", first.get(FinancialResultAdapter.COLUMN_INPUT_HASH));
		assertEquals("plan-hash", first.get(FinancialResultAdapter.COLUMN_PLAN_HASH));
		assertEquals("1.0", first.get(FinancialResultAdapter.COLUMN_SCHEMA_VERSION));
		resultSet.getData().forEach(row -> row.values().forEach(value -> assertInstanceOf(String.class, value)));
	}

	@Test
	void stepResultJsonRoundTripKeepsTheVerifiedValues() {
		List<FinancialMetricResult> results = List.of(metric("M011", "1000000.00", "T001", "T002"),
				metric("M012", "400000.00", "T004", "T005"), metric("M013", "600000.00", "T001", "T002", "T004",
						"T005"));

		String json = FinancialResultAdapter.toStepResultJson(results);
		List<Map<String, String>> rows = FinancialResultAdapter.extractRows(json);

		assertEquals(3, rows.size());
		assertEquals("600000.00", rows.get(2).get(FinancialResultAdapter.COLUMN_VALUE));
		assertEquals(List.of("T001", "T002", "T004", "T005"),
				FinancialResultAdapter.parseEvidenceIds(rows.get(2).get(FinancialResultAdapter.COLUMN_EVIDENCE_IDS)));
	}

	@Test
	void parseStepResult_rejectsMissingColumns() {
		ResultSetBO broken = ResultSetBO.builder()
			.column(List.of(FinancialResultAdapter.COLUMN_METRIC_CODE, FinancialResultAdapter.COLUMN_VALUE))
			.data(List.of(Map.of(FinancialResultAdapter.COLUMN_METRIC_CODE, "M011")))
			.build();
		String json = toJson(broken);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.parseStepResult(json));
		assertTrue(exception.getMessage().startsWith("金融结果缺少列: "));
	}

	@Test
	void parseStepResult_rejectsEmptyDataAndErrorMessages() {
		ResultSetBO empty = ResultSetBO.builder()
			.column(FinancialResultAdapter.RESULT_COLUMNS)
			.data(List.of())
			.build();
		assertEquals("金融结果为空，禁止推进步骤",
				assertThrows(IllegalArgumentException.class,
						() -> FinancialResultAdapter.parseStepResult(toJson(empty)))
					.getMessage());

		ResultSetBO failed = ResultSetBO.builder()
			.column(FinancialResultAdapter.RESULT_COLUMNS)
			.data(List.of(Map.of()))
			.errorMsg("执行失败")
			.build();
		assertEquals("金融结果包含错误信息: 执行失败",
				assertThrows(IllegalArgumentException.class,
						() -> FinancialResultAdapter.parseStepResult(toJson(failed)))
					.getMessage());
	}

	@Test
	void validateMetrics_rejectsEmptyDuplicateAndNonDecimalResults() {
		assertEquals("金融指标结果为空",
				assertThrows(IllegalArgumentException.class,
						() -> FinancialResultAdapter.validateMetrics(List.of()))
					.getMessage());

		FinancialMetricResult duplicated = metric("M011", "1000000.00", "T001");
		FinancialMetricResult duplicated2 = metric("M011", "1000000.00", "T002");
		assertEquals("金融指标结果重复: M011",
				assertThrows(IllegalArgumentException.class,
						() -> FinancialResultAdapter.validateMetrics(List.of(duplicated, duplicated2)))
					.getMessage());

		FinancialMetricResult badAmount = metric("M001", "1.5e6", "T001");
		assertEquals("金融指标 M001 的金额不是十进制字符串: 1.5e6",
				assertThrows(IllegalArgumentException.class,
						() -> FinancialResultAdapter.validateMetrics(List.of(badAmount)))
					.getMessage());

		FinancialMetricResult noEvidence = metric("M002", "400000.00");
		assertEquals("金融指标 M002 缺少证据交易编号",
				assertThrows(IllegalArgumentException.class,
						() -> FinancialResultAdapter.validateMetrics(List.of(noEvidence)))
					.getMessage());
	}

	@Test
	void validateMetrics_rejectsInconsistentOperatingNetCashFlow() {
		FinancialMetricResult m011 = metric("M011", "1000000.00", "T001");
		FinancialMetricResult m012 = metric("M012", "400000.00", "T004");
		FinancialMetricResult m013 = metric("M013", "700000.00", "T001");

		assertEquals("金融指标不一致: M013 必须等于 M011 - M012",
				assertThrows(IllegalArgumentException.class,
						() -> FinancialResultAdapter.validateMetrics(List.of(m011, m012, m013)))
					.getMessage());
	}

	@Test
	void validateForReport_requiresM011M012AndM013WithConsistentNet() {
		List<Map<String, String>> onlyM011 = List.of(row("M011", "1000000.00", "[\"T001\"]"));

		assertEquals("金融报告缺少必要指标: M012",
				assertThrows(IllegalArgumentException.class,
						() -> FinancialResultAdapter.validateForReport(onlyM011))
					.getMessage());

		List<Map<String, String>> brokenNet = List.of(row("M011", "1000000.00", "[\"T001\"]"),
				row("M012", "400000.00", "[\"T004\"]"), row("M013", "700000.00", "[\"T005\"]"));
		assertEquals("金融指标不一致: M013 必须等于 M011 - M012",
				assertThrows(IllegalArgumentException.class,
						() -> FinancialResultAdapter.validateForReport(brokenNet))
					.getMessage());
	}

	@Test
	void replaceMetricReferences_bindsOnlyVerifiedValues() {
		String draft = "经营净现金流为 {{metric:M013}} 元，其中经营流入 {{metric:M011}} 元，流出 {{metric:M012}} 元。";

		String replaced = FinancialResultAdapter.replaceMetricReferences(draft, reportRows());

		assertEquals("经营净现金流为 600000.00 元，其中经营流入 1000000.00 元，流出 400000.00 元。", replaced);
	}

	@Test
	void replaceMetricReferences_rejectsUnknownReference() {
		String draft = "经营净现金流为 {{metric:M013}}，投资净流入 {{metric:M099}}。";

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.replaceMetricReferences(draft, reportRows()));
		assertEquals("金融报告包含未知指标引用: {{metric:M099}}", exception.getMessage());
	}

	@Test
	void replaceMetricReferences_rejectsMissingRequiredReference() {
		String draft = "经营净现金流为 {{metric:M013}}，其中经营流入 {{metric:M011}}。";

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.replaceMetricReferences(draft, reportRows()));
		assertEquals("金融报告缺少必要指标引用: {{metric:M012}}", exception.getMessage());
	}

	@Test
	void validateMonetaryValues_rejectsUnboundAmountsButAcceptsVerifiedOnes() {
		String verified = "收入为 ¥1,000,000.00，经营流出 400000.00 元，净流入 600000.00 元。";
		assertDoesNotThrow(() -> FinancialResultAdapter.validateMonetaryValues(verified, reportRows()));

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateMonetaryValues("收入约为 ¥999.00。", reportRows()));
		assertEquals("金融报告包含未绑定的金额: ¥999.00", exception.getMessage());
	}

	@Test
	void buildMetricSection_rendersAmountsAndEvidenceDeterministically() {
		String section = FinancialResultAdapter.buildMetricSection(reportRows());

		assertTrue(section
			.contains("| 指标编码 | 指标名称 | 金额 | 币种 | 期间 | 口径 | fixture | 证据交易编号 |"));
		assertTrue(section.contains("| M011 | 经营活动现金流入 | 1000000.00 | CNY | 2026-01 | GROSS | POC-202601-v1 | T001、T002 |"));
		assertTrue(section.contains(
				"| M013 | 经营活动净现金流 | 600000.00 | CNY | 2026-01 | GROSS | POC-202601-v1 | T001、T002、T004、T005 |"));
	}

	@Test
	void extractRows_returnsMutableCopies() {
		List<Map<String, String>> rows = FinancialResultAdapter
			.extractRows(FinancialResultAdapter.toStepResultJson(reportRows().isEmpty() ? List.of()
					: List.of(metric("M011", "1000000.00", "T001", "T002"), metric("M012", "400000.00", "T004", "T005"),
							metric("M013", "600000.00", "T001", "T002", "T004", "T005"))));

		rows.get(0).put(FinancialResultAdapter.COLUMN_VALUE, "changed");
		assertEquals(3, rows.size());
	}

	@Test
	void parseEvidenceIds_rejectsInvalidJsonArrays() {
		assertEquals(List.of("T001", "T002"), FinancialResultAdapter.parseEvidenceIds("[\"T001\",\"T002\"]"));
		assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.parseEvidenceIds("not-a-json-array"));
		assertEquals("金融指标证据交易编号为空",
				assertThrows(IllegalArgumentException.class, () -> FinancialResultAdapter.parseEvidenceIds("[]"))
					.getMessage());
	}

	// --- CR-01 strict draft validation (S4.9) ---

	@Test
	void renderValidatedReport_replacesVerifiedPlaceholdersDeterministically() {
		String draft = "经营活动现金流入为{{metric:M011}}，经营活动现金流出为{{metric:M012}}，经营活动净现金流为{{metric:M013}}。";

		String rendered = FinancialResultAdapter.renderValidatedReport(draft, reportRows());

		assertEquals("经营活动现金流入为1000000.00，经营活动现金流出为400000.00，经营活动净现金流为600000.00。",
				rendered);
	}

	@Test
	void renderValidatedReport_acceptsVerifiedNegativeNetCashFlow() {
		List<Map<String, String>> negativeRows = List.of(row("M011", "100000.00", "[\"T001\"]"),
				row("M012", "150000.00", "[\"T002\"]"), row("M013", "-50000.00", "[\"T001\",\"T002\"]"));
		String draft = "经营活动现金流入为{{metric:M011}}，经营活动现金流出为{{metric:M012}}，经营活动净现金流为{{metric:M013}}。";

		String rendered = FinancialResultAdapter.renderValidatedReport(draft, negativeRows);

		assertTrue(rendered.contains("经营活动净现金流为-50000.00"));
	}

	@Test
	void validateDraft_rejectsUnboundArabicAmounts() {
		IllegalArgumentException integerAmount = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateDraft("经营活动现金流入约为 1000000，流出见占位符{{metric:M012}}。",
						reportRows()));
		assertTrue(integerAmount.getMessage().contains("未绑定的整数金额"));

		IllegalArgumentException wanAmount = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateDraft("经营活动现金流入约为 150万元，流出见占位符{{metric:M012}}。",
						reportRows()));
		assertTrue(wanAmount.getMessage().contains("未绑定的货币金额"));

		IllegalArgumentException decimalAmount = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateDraft("经营活动现金流入为 1000000.00，流出见占位符{{metric:M012}}。",
						reportRows()));
		assertTrue(decimalAmount.getMessage().contains("未绑定的金额"));
	}

	@Test
	void validateDraft_rejectsChineseMonetaryAmounts() {
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateDraft("经营活动现金流入约一百五十万元，流出见占位符{{metric:M012}}。",
						reportRows()));
		assertTrue(exception.getMessage().contains("未绑定的中文金额"));
	}

	@Test
	void validateDraft_rejectsAmountAttributionMismatch() {
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateDraft("经营活动现金流入为{{metric:M012}}，其余见{{metric:M013}}。",
						reportRows()));
		assertTrue(exception.getMessage().contains("金额归属错配"));
	}

	@Test
	void validateDraft_rejectsUnknownMetricReference() {
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateDraft("经营活动净现金流为{{metric:M099}}。", reportRows()));
		assertTrue(exception.getMessage().contains("未知指标引用"));
	}

	@Test
	void validateDraft_rejectsUnresolvedPlaceholder() {
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateDraft("经营活动净现金流为 {{metric:M013}。", reportRows()));
		assertTrue(exception.getMessage().contains("未解析的指标占位符"));
	}

	@Test
	void validateDraft_rejectsPlaceholderWithUnitSuffix() {
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateDraft("经营活动现金流入为{{metric:M011}} 万元。", reportRows()));
		assertTrue(exception.getMessage().contains("未绑定的金额单位"));
	}

	@Test
	void validateDraft_rejectsContradictoryQuantitativeClaims() {
		List<Map<String, String>> negativeRows = List.of(row("M011", "100000.00", "[\"T001\"]"),
				row("M012", "150000.00", "[\"T002\"]"), row("M013", "-50000.00", "[\"T001\",\"T002\"]"));

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateDraft(
						"经营活动净现金流为{{metric:M013}}，整体保持为正，说明流入大于流出。", negativeRows));
		assertTrue(exception.getMessage().contains("矛盾的定量描述"));
	}

	@Test
	void renderValidatedReport_supportsSingleMetricRequests() {
		List<Map<String, String>> singleRow = List.of(row("M028", "500000.00", "[\"T003\"]"));

		String rendered = FinancialResultAdapter
			.renderValidatedReport("筹资活动现金流入为{{metric:M028}}。", singleRow);

		assertEquals("筹资活动现金流入为500000.00。", rendered);
	}

	@Test
	void validateMetrics_acceptsZeroValueWithEmptyEvidence() {
		List<FinancialMetricResult> results = List.of(FinancialMetricResult.builder()
			.metricCode("M028")
			.value("0.00")
			.currency("CNY")
			.period("2026-01")
			.scope("GROSS")
			.evidenceIds(List.of())
			.fixtureId("POC-202601-v1")
			.inputHash("input-hash")
			.planHash("plan-hash")
			.schemaVersion("1.0")
			.build());

		assertDoesNotThrow(() -> FinancialResultAdapter.validateMetrics(results));
	}

	@Test
	void validateMetrics_rejectsNonZeroValueWithoutEvidence() {
		List<FinancialMetricResult> results = List.of(FinancialMetricResult.builder()
			.metricCode("M028")
			.value("500000.00")
			.currency("CNY")
			.period("2026-01")
			.scope("GROSS")
			.evidenceIds(List.of())
			.fixtureId("POC-202601-v1")
			.inputHash("input-hash")
			.planHash("plan-hash")
			.schemaVersion("1.0")
			.build());

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> FinancialResultAdapter.validateMetrics(results));
		assertTrue(exception.getMessage().contains("缺少证据交易编号"));
	}

	// --- helpers ---

	private static List<Map<String, String>> reportRows() {
		return new ArrayList<>(List.of(row("M011", "1000000.00", "[\"T001\",\"T002\"]"),
				row("M012", "400000.00", "[\"T004\",\"T005\"]"),
				row("M013", "600000.00", "[\"T001\",\"T002\",\"T004\",\"T005\"]")));
	}

	private static Map<String, String> row(String code, String value, String evidence) {
		Map<String, String> row = new LinkedHashMap<>();
		row.put(FinancialResultAdapter.COLUMN_METRIC_CODE, code);
		row.put(FinancialResultAdapter.COLUMN_VALUE, value);
		row.put(FinancialResultAdapter.COLUMN_CURRENCY, "CNY");
		row.put(FinancialResultAdapter.COLUMN_PERIOD, "2026-01");
		row.put(FinancialResultAdapter.COLUMN_SCOPE, "GROSS");
		row.put(FinancialResultAdapter.COLUMN_EVIDENCE_IDS, evidence);
		row.put(FinancialResultAdapter.COLUMN_FIXTURE_ID, "POC-202601-v1");
		row.put(FinancialResultAdapter.COLUMN_INPUT_HASH, "input-hash");
		row.put(FinancialResultAdapter.COLUMN_PLAN_HASH, "plan-hash");
		row.put(FinancialResultAdapter.COLUMN_SCHEMA_VERSION, "1.0");
		return row;
	}

	private static FinancialMetricResult metric(String code, String value, String... evidence) {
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

	private static String toJson(ResultSetBO resultSet) {
		try {
			return OBJECT_MAPPER.writeValueAsString(resultSet);
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

}
