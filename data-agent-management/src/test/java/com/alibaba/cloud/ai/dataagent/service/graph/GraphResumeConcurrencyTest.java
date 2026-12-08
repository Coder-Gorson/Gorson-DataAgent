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
package com.alibaba.cloud.ai.dataagent.service.graph;

import com.alibaba.cloud.ai.dataagent.dto.GraphRequest;
import com.alibaba.cloud.ai.dataagent.service.graph.Context.MultiTurnContextManager;
import com.alibaba.cloud.ai.dataagent.service.langfuse.LangfuseService;
import com.alibaba.cloud.ai.dataagent.service.langfuse.NodeTracingLifecycleListener;
import com.alibaba.cloud.ai.dataagent.vo.GraphNodeResponse;
import com.alibaba.cloud.ai.graph.CompileConfig;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.alibaba.cloud.ai.graph.checkpoint.Checkpoint;
import io.opentelemetry.api.trace.Span;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.alibaba.cloud.ai.dataagent.constant.Constant.HUMAN_FEEDBACK_NODE;
import static com.alibaba.cloud.ai.dataagent.constant.Constant.PLAN_EXECUTOR_NODE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * S4.7: a graph run can only be resumed once at a time. A concurrent human feedback resume for
 * the same run id is rejected explicitly through an SSE error event instead of silently
 * overwriting the checkpoint or the results of the run that is still executing.
 */
@ExtendWith(MockitoExtension.class)
class GraphResumeConcurrencyTest {

	private static final String RUN_ID = "interrupted-run";

	private static final Duration TIMEOUT = Duration.ofSeconds(2);

	@Mock
	private CompiledGraph compiledGraph;

	@Mock
	private MultiTurnContextManager multiTurnContextManager;

	@Mock
	private LangfuseService langfuseReporter;

	@Mock
	private BaseCheckpointSaver checkpointSaver;

	@Mock
	private NodeTracingLifecycleListener nodeTracingLifecycleListener;

	@Mock
	private Span mockSpan;

	private GraphServiceImpl graphService;

	private ExecutorService executor;

	@BeforeEach
	void setUp() throws Exception {
		executor = Executors.newSingleThreadExecutor();
		StateGraph mockStateGraph = mock(StateGraph.class);
		when(mockStateGraph.compile(any())).thenReturn(compiledGraph);
		CompileConfig compileConfig = CompileConfig.builder().build();
		// The run is paused before HUMAN_FEEDBACK_NODE: one unconsumed pause point that is
		// also the newest checkpoint of the run, as required by the strict resume resolver.
		Checkpoint pausePoint = Checkpoint.builder()
			.id("cp-paused-before-human-feedback")
			.nodeId(PLAN_EXECUTOR_NODE)
			.nextNodeId(HUMAN_FEEDBACK_NODE)
			.state(new HashMap<>())
			.build();
		when(checkpointSaver.list(any(RunnableConfig.class))).thenReturn(List.of(pausePoint));
		graphService = new GraphServiceImpl(mockStateGraph, compileConfig, checkpointSaver, executor,
				multiTurnContextManager, langfuseReporter, nodeTracingLifecycleListener);
	}

	@AfterEach
	void tearDown() {
		executor.shutdownNow();
	}

	@Test
	void concurrentResumeForSameRunIsRejectedExplicitly() throws Exception {
		RunnableConfig updatedConfig = RunnableConfig.builder().threadId(RUN_ID).build();
		when(compiledGraph.updateState(any(RunnableConfig.class), anyMap())).thenReturn(updatedConfig);
		// The first resume keeps running: no completion, no terminal cleanup.
		when(compiledGraph.stream(isNull(), any(RunnableConfig.class))).thenReturn(Flux.never());

		graphService.graphStreamProcess(Sinks.many().unicast().onBackpressureBuffer(), resumeRequest());

		Sinks.Many<ServerSentEvent<GraphNodeResponse>> secondSink = Sinks.many().unicast().onBackpressureBuffer();
		var secondResponses = secondSink.asFlux().map(ServerSentEvent::data).collectList().toFuture();
		graphService.graphStreamProcess(secondSink, resumeRequest());

		List<GraphNodeResponse> responses = secondResponses.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
		assertEquals(1, responses.size(), responses.toString());
		assertTrue(responses.get(0).isError(), responses.toString());
		assertTrue(responses.get(0).getText().contains("Concurrent human feedback resume rejected"), responses.toString());
		verify(compiledGraph, times(1)).updateState(any(RunnableConfig.class), anyMap());
		verify(compiledGraph, times(1)).stream(isNull(), any(RunnableConfig.class));

		graphService.stopStreamProcessing(RUN_ID);
	}

	@Test
	void sequentialResumeAfterThePreviousResumeCompletedIsAccepted() throws Exception {
		when(compiledGraph.updateState(any(RunnableConfig.class), anyMap()))
			.thenReturn(RunnableConfig.builder().threadId(RUN_ID).build());
		when(compiledGraph.stream(isNull(), any(RunnableConfig.class))).thenReturn(Flux.empty());

		Sinks.Many<ServerSentEvent<GraphNodeResponse>> firstSink = Sinks.many().unicast().onBackpressureBuffer();
		var firstResponses = firstSink.asFlux().map(ServerSentEvent::data).collectList().toFuture();
		graphService.graphStreamProcess(firstSink, resumeRequest());
		firstResponses.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
		// allow the asynchronous terminal cleanup (streamContextMap / resume guard) to settle
		Thread.sleep(150);

		Sinks.Many<ServerSentEvent<GraphNodeResponse>> secondSink = Sinks.many().unicast().onBackpressureBuffer();
		var secondResponses = secondSink.asFlux().map(ServerSentEvent::data).collectList().toFuture();
		graphService.graphStreamProcess(secondSink, resumeRequest());
		List<GraphNodeResponse> responses = secondResponses.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);

		assertFalse(responses.stream().anyMatch(GraphNodeResponse::isError), responses.toString());
		verify(compiledGraph, times(2)).updateState(any(RunnableConfig.class), anyMap());
	}

	private GraphRequest resumeRequest() {
		return GraphRequest.builder()
			.agentId("1")
			.conversationId("conversation-1")
			.threadId(RUN_ID)
			.query("review this plan")
			.humanFeedback(true)
			.humanFeedbackContent("approve")
			.build();
	}

}
