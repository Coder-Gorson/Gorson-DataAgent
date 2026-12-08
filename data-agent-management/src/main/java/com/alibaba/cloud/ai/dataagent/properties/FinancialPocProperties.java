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
package com.alibaba.cloud.ai.dataagent.properties;

import com.alibaba.cloud.ai.dataagent.constant.Constant;
import com.alibaba.cloud.ai.dataagent.dto.financial.FinancialMetricRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Server-side authorization and scope configuration for the financial metric POC
 * capability.
 *
 * <p>
 * The capability is disabled by default. Only the agents, datasource and fixture
 * explicitly configured on the server side are allowed to execute the financial metric
 * node. The configuration is the single source of truth for the authorized range; values
 * provided by the LLM, the client or a historical checkpoint are never trusted.
 *
 * @author Gorson POC
 */
@Getter
@Setter
@ConfigurationProperties(prefix = FinancialPocProperties.CONFIG_PREFIX)
public class FinancialPocProperties {

	public static final String CONFIG_PREFIX = Constant.PROJECT_PROPERTIES_PREFIX + ".financial-poc";

	public static final String DEFAULT_TABLE_NAME = "poc_transaction";

	public static final String DEFAULT_ACCOUNT_ID = "POC_ACCOUNT_01";

	public static final String DEFAULT_SCOPE = "GROSS";

	public static final String DEFAULT_CURRENCY = "CNY";

	private static final String TABLE_NAME_PATTERN = "[A-Za-z_][A-Za-z0-9_]*";

	/**
	 * Whether the financial metric capability is enabled at all.
	 */
	private boolean enabled = false;

	/**
	 * Agent ids authorized to use the financial metric node.
	 */
	private List<Long> allowedAgents = new ArrayList<>();

	/**
	 * Datasource ids authorized to be used as the financial data source.
	 */
	private List<Integer> allowedDatasourceIds = new ArrayList<>();

	/**
	 * Hosts authorized for the financial JDBC datasource. {@code localhost} and
	 * {@code 127.0.0.1} are treated as the same host. This pins the real JDBC target so a
	 * datasource whose id did not change but whose connection settings were modified is
	 * rejected.
	 */
	private List<String> allowedJdbcHosts = new ArrayList<>();

	/**
	 * Port authorized for the financial JDBC datasource.
	 */
	private Integer allowedJdbcPort;

	/**
	 * Physical database (schema) authorized for the financial JDBC datasource.
	 */
	private String allowedDatabase = "";

	/**
	 * Read-only JDBC account authorized for the financial JDBC datasource.
	 */
	private String allowedJdbcUsername = "";

	/**
	 * Physical table that stores the POC transactions.
	 */
	private String tableName = DEFAULT_TABLE_NAME;

	/**
	 * Account scope authorized for the POC.
	 */
	private String accountId = DEFAULT_ACCOUNT_ID;

	/**
	 * Accounting period authorized for the POC, for example 2026-01.
	 */
	private String period = "";

	/**
	 * Metric scope authorized for the POC. Only GROSS is supported.
	 */
	private String scope = DEFAULT_SCOPE;

	/**
	 * Currency authorized for the POC.
	 */
	private String currency = DEFAULT_CURRENCY;

	/**
	 * Fixture id the authorized range belongs to.
	 */
	private String fixtureId = "";

	/**
	 * Metric codes allowed to be requested. Defaults to the six POC metrics.
	 */
	private List<String> metricCodes = new ArrayList<>(FinancialMetricRequest.SUPPORTED_METRIC_CODES);

	/**
	 * Defensive upper bound for the number of rows loaded from the fixture table.
	 */
	private int maxTransactions = 1000;

	public boolean isAgentAllowed(Long agentId) {
		return agentId != null && this.allowedAgents.contains(agentId);
	}

	public boolean isDatasourceAllowed(Integer datasourceId) {
		return datasourceId != null && this.allowedDatasourceIds.contains(datasourceId);
	}

	/**
	 * Whether the given host is part of the authorized JDBC host list.
	 * @param host parsed JDBC host
	 * @return true when the host is authorized or no host pin is configured
	 */
	public boolean isJdbcHostAllowed(String host) {
		if (this.allowedJdbcHosts.isEmpty()) {
			return true;
		}
		String normalized = normalizeJdbcHost(host);
		return this.allowedJdbcHosts.stream()
			.filter(StringUtils::hasText)
			.map(FinancialPocProperties::normalizeJdbcHost)
			.anyMatch(normalized::equals);
	}

	private static String normalizeJdbcHost(String host) {
		if (host == null) {
			return "";
		}
		String normalized = host.trim().toLowerCase(Locale.ROOT);
		if ("localhost".equals(normalized)) {
			return "127.0.0.1";
		}
		return normalized;
	}

	/**
	 * Whether the capability is enabled and the given agent is authorized.
	 * @param agentId agent id
	 * @return true when the agent may use the financial capability
	 */
	public boolean isFinancialCapabilityAllowed(Long agentId) {
		return this.enabled && isAgentAllowed(agentId);
	}

	/**
	 * Validate that the server-side configuration is complete enough to run the POC.
	 * @throws IllegalStateException when the configuration is incomplete or invalid
	 */
	public void validateConfiguration() {
		if (!this.enabled) {
			return;
		}
		if (this.allowedAgents.isEmpty()) {
			throw new IllegalStateException("金融 POC 未配置授权 Agent（financial-poc.allowed-agents 为空）");
		}
		if (this.allowedDatasourceIds.isEmpty()) {
			throw new IllegalStateException("金融 POC 未配置授权数据源（financial-poc.allowed-datasource-ids 为空）");
		}
		if (this.allowedJdbcHosts.isEmpty()) {
			throw new IllegalStateException("金融 POC 未配置授权 JDBC 主机（financial-poc.allowed-jdbc-hosts 为空）");
		}
		if (this.allowedJdbcPort == null || this.allowedJdbcPort <= 0 || this.allowedJdbcPort > 65535) {
			throw new IllegalStateException("金融 POC 授权 JDBC 端口非法: " + this.allowedJdbcPort);
		}
		if (!StringUtils.hasText(this.allowedDatabase)) {
			throw new IllegalStateException("金融 POC 未配置授权数据库（financial-poc.allowed-database 为空）");
		}
		if (!StringUtils.hasText(this.allowedJdbcUsername)) {
			throw new IllegalStateException("金融 POC 未配置授权 JDBC 账号（financial-poc.allowed-jdbc-username 为空）");
		}
		if (!StringUtils.hasText(this.tableName) || !this.tableName.matches(TABLE_NAME_PATTERN)) {
			throw new IllegalStateException("金融 POC 表名非法: " + this.tableName);
		}
		if (!StringUtils.hasText(this.accountId)) {
			throw new IllegalStateException("金融 POC 未配置授权账户（financial-poc.account-id 为空）");
		}
		if (!StringUtils.hasText(this.period)) {
			throw new IllegalStateException("金融 POC 未配置授权期间（financial-poc.period 为空）");
		}
		if (!StringUtils.hasText(this.scope)) {
			throw new IllegalStateException("金融 POC 未配置授权口径（financial-poc.scope 为空）");
		}
		if (!StringUtils.hasText(this.currency)) {
			throw new IllegalStateException("金融 POC 未配置授权币种（financial-poc.currency 为空）");
		}
		if (!StringUtils.hasText(this.fixtureId)) {
			throw new IllegalStateException("金融 POC 未配置 fixture（financial-poc.fixture-id 为空）");
		}
		if (this.metricCodes.isEmpty()) {
			throw new IllegalStateException("金融 POC 未配置授权指标（financial-poc.metric-codes 为空）");
		}
		for (String metricCode : this.metricCodes) {
			if (!FinancialMetricRequest.SUPPORTED_METRIC_CODES.contains(metricCode)) {
				throw new IllegalStateException("金融 POC 配置了未知指标: " + metricCode);
			}
		}
	}

	/**
	 * Build the authorized request defaults from the server-side configuration.
	 * @return request carrying the authorized range
	 */
	public FinancialMetricRequest toRequest() {
		FinancialMetricRequest request = new FinancialMetricRequest();
		request.setMetricCodes(new ArrayList<>(this.metricCodes));
		request.setPeriod(this.period);
		request.setScope(this.scope);
		request.setCurrency(this.currency);
		request.setFixtureId(this.fixtureId);
		return request;
	}

}
