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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Structured {@code financial_metrics} parameter of an execution step.
 *
 * <p>
 * The field names intentionally match the snake_case JSON contract exposed to the
 * planner. The request never carries table names or account scopes: those are
 * server-side authorization facts and are revalidated by the financial metric service.
 *
 * @author Gorson POC
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FinancialMetricRequest {

	public static final String M001 = "M001";

	public static final String M002 = "M002";

	public static final String M011 = "M011";

	public static final String M012 = "M012";

	public static final String M013 = "M013";

	public static final String M028 = "M028";

	/**
	 * Metrics that the POC is able to calculate.
	 */
	public static final List<String> SUPPORTED_METRIC_CODES = List.of(M001, M002, M011, M012, M013, M028);

	@JsonProperty("metric_codes")
	private List<String> metricCodes;

	@JsonProperty("period")
	private String period;

	@JsonProperty("scope")
	private String scope;

	@JsonProperty("currency")
	private String currency;

	@JsonProperty("fixture_id")
	private String fixtureId;

}
