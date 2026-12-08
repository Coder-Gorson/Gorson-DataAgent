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
package com.alibaba.cloud.ai.dataagent.dto.financial;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Verified result of one financial metric.
 *
 * <p>
 * Amounts are kept as canonical decimal strings so that they never pass through a
 * {@code double}. Evidence ids are stored in stable order.
 *
 * @author Gorson POC
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FinancialMetricResult {

	@JsonProperty("metric_code")
	private String metricCode;

	/**
	 * Canonical decimal string with two fraction digits, for example 1500000.00.
	 */
	@JsonProperty("value")
	private String value;

	@JsonProperty("currency")
	private String currency;

	@JsonProperty("period")
	private String period;

	@JsonProperty("scope")
	private String scope;

	@JsonProperty("evidence_ids")
	private List<String> evidenceIds;

	@JsonProperty("fixture_id")
	private String fixtureId;

	@JsonProperty("input_hash")
	private String inputHash;

	@JsonProperty("plan_hash")
	private String planHash;

	@JsonProperty("schema_version")
	private String schemaVersion;

}
