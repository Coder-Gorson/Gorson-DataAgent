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

import com.alibaba.cloud.ai.dataagent.service.langfuse.LangfuseService;
import com.alibaba.cloud.ai.dataagent.service.langfuse.NodeTracingLifecycleListener;
import com.alibaba.cloud.ai.dataagent.enums.GraphEventType;
import com.alibaba.cloud.ai.dataagent.enums.TextType;
import com.alibaba.cloud.ai.dataagent.workflow.node.PlannerNode;
import com.alibaba.cloud.ai.dataagent.dto.GraphRequest;
import com.alibaba.cloud.ai.dataagent.service.graph.Context.MultiTurnContextManager;
import com.alibaba.cloud.ai.dataagent.service.graph.Context.StreamContext;
import com.alibaba.cloud.ai.dataagent.vo.GraphNodeResponse;
import com.alibaba.cloud.ai.graph.*;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.alibaba.cloud.ai.graph.checkpoint.Checkpoint;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.alibaba.cloud.ai.graph.exception.GraphStateException;
import com.alibaba.cloud.ai.graph.streaming.StreamingOutput;
import io.opentelemetry.api.trace.Span;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

import static com.alibaba.cloud.ai.dataagent.constant.Constant.*;

@Slf4j
@Service
public class GraphServiceImpl implements GraphService {

	private final CompiledGraph compiledGraph;

	private final ExecutorService executor;

	private final BaseCheckpointSaver checkpointSaver;

	private final ConcurrentHashMap<String, StreamContext> streamContextMap = new ConcurrentHashMap<>();

	/**
	 * Graph run ids whose human feedback was already resumed and whose resumed stream has not
	 * terminated yet. A second concurrent resume for the same graph run is rejected explicitly
	 * instead of silently overwriting checkpoints/results.
	 */
	private final Set<String> activeHumanFeedbackResumes = ConcurrentHashMap.newKeySet();

	private final MultiTurnContextManager multiTurnContextManager;

	private final LangfuseService langfuseReporter;

	private final NodeTracingLifecycleListener nodeTracingLifecycleListener;

	public GraphServiceImpl(StateGraph stateGraph, CompileConfig compileConfig, BaseCheckpointSaver checkpointSaver,
			ExecutorService executorService, MultiTurnContextManager multiTurnContextManager,
			LangfuseService langfuseReporter, NodeTracingLifecycleListener nodeTracingLifecycleListener)
			throws GraphStateException {
		this.compiledGraph = stateGraph.compile(compileConfig);
		this.checkpointSaver = checkpointSaver;
		this.executor = executorService;
		this.multiTurnContextManager = multiTurnContextManager;
		this.langfuseReporter = langfuseReporter;
		this.nodeTracingLifecycleListener = nodeTracingLifecycleListener;
	}

	@Override
	public String nl2sql(String naturalQuery, String agentId) throws GraphRunnerException {
		RunnableConfig config = RunnableConfig.builder().threadId(UUID.randomUUID().toString()).build();
		try {
			OverAllState state = compiledGraph
				.invoke(Map.of(IS_ONLY_NL2SQL, true, INPUT_KEY, naturalQuery, AGENT_ID, agentId), config)
				.orElseThrow();
			return state.value(SQL_GENERATE_OUTPUT, "");
		}
		finally {
			releaseCheckpoint(config);
		}
	}

	@Override
	public void graphStreamProcess(Sinks.Many<ServerSentEvent<GraphNodeResponse>> sink, GraphRequest graphRequest) {
		boolean resuming = StringUtils.hasText(graphRequest.getHumanFeedbackContent());
		if (!resuming) {
			if (!StringUtils.hasText(graphRequest.getConversationId())) {
				graphRequest.setConversationId(StringUtils.hasText(graphRequest.getThreadId())
						? graphRequest.getThreadId() : UUID.randomUUID().toString());
			}
			graphRequest.setThreadId(UUID.randomUUID().toString());
		}
		else if (!StringUtils.hasText(graphRequest.getThreadId())) {
			throw new IllegalArgumentException("Graph run ID is required when resuming human feedback");
		}
		if (!StringUtils.hasText(graphRequest.getConversationId())) {
			// Compatibility for existing clients: their old threadId was both the
			// conversation ID and graph run ID.
			graphRequest.setConversationId(graphRequest.getThreadId());
		}
		String threadId = graphRequest.getThreadId();
		RunnableConfig resumeBaseConfig = null;
		if (resuming) {
			StreamContext runningContext = streamContextMap.get(threadId);
			boolean rejected = (runningContext != null && !runningContext.isCleaned())
					|| !activeHumanFeedbackResumes.add(threadId);
			if (rejected) {
				log.warn("Rejected concurrent human feedback resume for threadId: {}", threadId);
				emitConcurrentResumeRejected(sink, graphRequest, threadId);
				return;
			}
			try {
				resumeBaseConfig = resolveHumanFeedbackCheckpoint(
						RunnableConfig.builder().threadId(threadId).build(), threadId);
			}
			catch (HumanFeedbackResumeException ex) {
				activeHumanFeedbackResumes.remove(threadId);
				log.warn("Rejected human feedback resume for threadId {}: {}", threadId, ex.getMessage());
				emitHumanFeedbackResumeRejected(sink, graphRequest, threadId, ex.getMessage());
				return;
			}
		}
		// 创建或获取 StreamContext
		StreamContext context = streamContextMap.computeIfAbsent(threadId, k -> new StreamContext());
		context.setConversationId(graphRequest.getConversationId());
		context.setSink(sink);
		try {
			if (StringUtils.hasText(graphRequest.getHumanFeedbackContent())) {
				handleHumanFeedback(graphRequest, resumeBaseConfig);
			}
			else {
				handleNewProcess(graphRequest);
			}
		}
		catch (RuntimeException ex) {
			if (resuming) {
				activeHumanFeedbackResumes.remove(threadId);
			}
			throw ex;
		}
	}

	/**
	 * Explicitly reject a concurrent human feedback resume for a graph run that is already
	 * executing, so that the second caller receives a deterministic error event instead of the
	 * two runs silently overwriting each other's checkpoints and results.
	 */
	private void emitConcurrentResumeRejected(Sinks.Many<ServerSentEvent<GraphNodeResponse>> sink,
			GraphRequest graphRequest, String threadId) {
		if (sink == null) {
			return;
		}
		sink.tryEmitNext(ServerSentEvent
			.builder(GraphNodeResponse.error(graphRequest.getAgentId(), threadId,
					"Concurrent human feedback resume rejected: this graph run is already executing."))
			.event(STREAM_EVENT_ERROR)
			.build());
		sink.tryEmitComplete();
	}

	/**
	 * 停止指定 threadId 的流式处理 线程安全：使用 remove 操作确保只有一个线程能获取到 context
	 * @param threadId 线程ID
	 */
	@Override
	public void stopStreamProcessing(String threadId) {
		if (!StringUtils.hasText(threadId)) {
			return;
		}
		log.info("Stopping stream processing for threadId: {}", threadId);
		StreamContext context = streamContextMap.remove(threadId);
		activeHumanFeedbackResumes.remove(threadId);
		multiTurnContextManager.discardPending(context != null ? context.getConversationId() : threadId);
		if (context != null) {
			// 客户端断开，结束根 Langfuse span。必须在 discardThread 清理累加器之前，
			// 否则根 span 的 token 汇总会被提前清空。
			if (context.getSpan() != null && context.getSpan().isRecording()) {
				langfuseReporter.endSpanSuccess(context.getSpan(), threadId, context.getCollectedOutput());
			}
			context.cleanup();
			log.info("Cleaned up stream context for threadId: {}", threadId);
		}
		// 客户端断开是唯一绕过节点 after/onError 的路径：结束仍挂着的节点 span（标记为断开）
		// 并清理计数器/累加器，否则会内存泄漏，且 Langfuse 上会留下永不结束的 span。
		nodeTracingLifecycleListener.discardThread(threadId);
		// Dispose the graph subscription before releasing its checkpoint so a
		// cancelled run cannot write another checkpoint after the release.
		releaseCheckpoint(RunnableConfig.builder().threadId(threadId).build());
	}

	@Override
	public void stopStreamProcessingByConversationId(String conversationId) {
		if (!StringUtils.hasText(conversationId)) {
			return;
		}
		streamContextMap.forEach((threadId, context) -> {
			if (conversationId.equals(context.getConversationId())) {
				stopStreamProcessing(threadId);
			}
		});
	}

	private void handleNewProcess(GraphRequest graphRequest) {
		String query = graphRequest.getQuery();
		String agentId = graphRequest.getAgentId();
		String threadId = graphRequest.getThreadId();
		String conversationId = graphRequest.getConversationId();
		boolean nl2sqlOnly = graphRequest.isNl2sqlOnly();
		boolean humanReviewEnabled = graphRequest.isHumanFeedback() & !(nl2sqlOnly);
		if (!StringUtils.hasText(threadId) || !StringUtils.hasText(conversationId) || !StringUtils.hasText(agentId)
				|| !StringUtils.hasText(query)) {
			throw new IllegalArgumentException("Invalid arguments");
		}
		StreamContext context = streamContextMap.get(threadId);
		if (context == null || context.getSink() == null) {
			throw new IllegalStateException("StreamContext not found for threadId: " + threadId);
		}
		// 检查是否已经清理，如果已清理则不再启动新的流
		if (context.isCleaned()) {
			log.warn("StreamContext already cleaned for threadId: {}, skipping stream start", threadId);
			return;
		}
		// 开始 Langfuse 追踪
		Span span = langfuseReporter.startLLMSpan("graph-stream", graphRequest);
		context.setSpan(span);

		String multiTurnContext = multiTurnContextManager.buildContext(conversationId);
		multiTurnContextManager.beginTurn(conversationId, query);
		Flux<NodeOutput> nodeOutputFlux = compiledGraph.stream(
				Map.of(IS_ONLY_NL2SQL, nl2sqlOnly, INPUT_KEY, query, AGENT_ID, agentId, HUMAN_REVIEW_ENABLED,
						humanReviewEnabled, MULTI_TURN_CONTEXT, multiTurnContext, TRACE_THREAD_ID, threadId),
				RunnableConfig.builder().threadId(threadId).build());
		subscribeToFlux(context, nodeOutputFlux, graphRequest, agentId, threadId);
	}

	/**
	 * Explicitly reject a human feedback resume that cannot be mapped to exactly one
	 * verified pause point, so the caller receives a deterministic error event instead of
	 * silently replaying from a stale, released or ambiguous checkpoint.
	 */
	private void emitHumanFeedbackResumeRejected(Sinks.Many<ServerSentEvent<GraphNodeResponse>> sink,
			GraphRequest graphRequest, String threadId, String reason) {
		if (sink == null) {
			return;
		}
		sink.tryEmitNext(ServerSentEvent
			.builder(GraphNodeResponse.error(graphRequest.getAgentId(), threadId,
					"Human feedback resume rejected: " + reason))
			.event(STREAM_EVENT_ERROR)
			.build());
		sink.tryEmitComplete();
	}

	private void handleHumanFeedback(GraphRequest graphRequest, RunnableConfig resumeBaseConfig) {
		String agentId = graphRequest.getAgentId();
		String threadId = graphRequest.getThreadId();
		String conversationId = graphRequest.getConversationId();
		String feedbackContent = graphRequest.getHumanFeedbackContent();
		if (!StringUtils.hasText(threadId) || !StringUtils.hasText(conversationId) || !StringUtils.hasText(agentId)
				|| !StringUtils.hasText(feedbackContent)) {
			throw new IllegalArgumentException("Invalid arguments");
		}
		StreamContext context = streamContextMap.get(threadId);
		if (context == null || context.getSink() == null) {
			throw new IllegalStateException("StreamContext not found for threadId: " + threadId);
		}
		if (context.isCleaned()) {
			log.warn("StreamContext already cleaned for threadId: {}, skipping stream start", threadId);
			return;
		}
		// 开始 Langfuse 追踪
		Span span = langfuseReporter.startLLMSpan("graph-feedback", graphRequest);
		context.setSpan(span);

		Map<String, Object> feedbackData = Map.of("feedback", !graphRequest.isRejectedPlan(), "feedback_content",
				feedbackContent);
		if (graphRequest.isRejectedPlan()) {
			multiTurnContextManager.restartLastTurn(conversationId);
		}
		Map<String, Object> stateUpdate = new HashMap<>();
		stateUpdate.put(HUMAN_FEEDBACK_DATA, feedbackData);
		stateUpdate.put(MULTI_TURN_CONTEXT, multiTurnContextManager.buildContext(conversationId));

		RunnableConfig updatedConfig;
		try {
			updatedConfig = compiledGraph.updateState(resumeBaseConfig, stateUpdate);
		}
		catch (Exception e) {
			throw new IllegalStateException("Failed to update graph state for human feedback", e);
		}
		RunnableConfig resumeConfig = RunnableConfig.builder(updatedConfig)
			.addMetadata(RunnableConfig.HUMAN_FEEDBACK_METADATA_KEY, feedbackData)
			.build();

		Flux<NodeOutput> nodeOutputFlux = compiledGraph.stream(null, resumeConfig);
		subscribeToFlux(context, nodeOutputFlux, graphRequest, agentId, threadId);
	}

	/**
	 * Resolve the one checkpoint a human feedback submission may resume from.
	 * <p>
	 * MysqlSaver orders checkpoints by {@code saved_at DESC}, and the default column
	 * precision is a second-level TIMESTAMP, so checkpoints written within the same second
	 * have no defined order. Instead of falling back to that ambiguous framework lookup,
	 * this method requires exactly one unconsumed pause point before
	 * {@code HUMAN_FEEDBACK_NODE} that is also the newest checkpoint of the graph run.
	 * Missing, released, completed, consumed, stale or ambiguous pause points are rejected
	 * explicitly.
	 */
	private RunnableConfig resolveHumanFeedbackCheckpoint(RunnableConfig baseConfig, String threadId) {
		Collection<Checkpoint> checkpoints;
		try {
			checkpoints = checkpointSaver.list(baseConfig);
		}
		catch (Exception ex) {
			throw new HumanFeedbackResumeException("failed to read checkpoints for graph run " + threadId,
					ex);
		}
		if (checkpoints == null || checkpoints.isEmpty()) {
			throw new HumanFeedbackResumeException("no checkpoint exists for graph run " + threadId
					+ "; the run may have completed, been released or expired");
		}

		boolean consumedPausePoint = checkpoints.stream()
			.filter(checkpoint -> HUMAN_FEEDBACK_NODE.equals(checkpoint.getNextNodeId()))
			.anyMatch(checkpoint -> checkpoint.getState() != null
					&& checkpoint.getState().containsKey(HUMAN_FEEDBACK_DATA));
		List<Checkpoint> pausedCheckpoints = checkpoints.stream()
			.filter(checkpoint -> HUMAN_FEEDBACK_NODE.equals(checkpoint.getNextNodeId()))
			.filter(checkpoint -> checkpoint.getState() != null
					&& !checkpoint.getState().containsKey(HUMAN_FEEDBACK_DATA))
			.toList();
		if (pausedCheckpoints.isEmpty()) {
			if (consumedPausePoint) {
				throw new HumanFeedbackResumeException("human feedback for graph run " + threadId
						+ " was already applied; a duplicate feedback submission is rejected");
			}
			throw new HumanFeedbackResumeException("graph run " + threadId + " is not waiting for human feedback");
		}
		if (pausedCheckpoints.size() > 1) {
			throw new HumanFeedbackResumeException("graph run " + threadId + " has " + pausedCheckpoints.size()
					+ " pending pause points before " + HUMAN_FEEDBACK_NODE
					+ "; the pause point is ambiguous and cannot be resumed");
		}

		Checkpoint pausePoint = pausedCheckpoints.get(0);
		Checkpoint newestCheckpoint = checkpoints.iterator().next();
		if (newestCheckpoint == null || !pausePoint.getId().equals(newestCheckpoint.getId())) {
			throw new HumanFeedbackResumeException("graph run " + threadId
					+ " has a stale pause point that is not the newest checkpoint; the run already advanced past it");
		}
		return RunnableConfig.builder(baseConfig).checkPointId(pausePoint.getId()).build();
	}

	/**
	 * Thrown when a human feedback submission cannot be mapped to exactly one verified pause
	 * point. The caller gets a deterministic error event and the run is not resumed.
	 */
	static class HumanFeedbackResumeException extends IllegalStateException {

		HumanFeedbackResumeException(String message) {
			super(message);
		}

		HumanFeedbackResumeException(String message, Throwable cause) {
			super(message, cause);
		}

	}

	/**
	 * 订阅 Flux 并原子性地设置 Disposable 线程安全：使用 synchronized 确保 Disposable 设置的原子性
	 * @param context 流式处理上下文
	 * @param nodeOutputFlux 节点输出流
	 * @param graphRequest 图请求
	 * @param agentId 代理ID
	 * @param threadId 线程ID
	 */
	private void subscribeToFlux(StreamContext context, Flux<NodeOutput> nodeOutputFlux, GraphRequest graphRequest,
			String agentId, String threadId) {
		CompletableFuture.runAsync(() -> {
			// 在订阅之前检查上下文是否仍然有效
			if (context.isCleaned()) {
				log.debug("StreamContext cleaned before subscription for threadId: {}", threadId);
				return;
			}
			Disposable disposable = nodeOutputFlux.subscribe(output -> handleNodeOutput(graphRequest, output),
					error -> handleStreamError(graphRequest, error), () -> handleStreamComplete(graphRequest));
			// 原子性地设置 Disposable，如果已经清理则立即释放
			synchronized (context) {
				if (context.isCleaned()) {
					// 如果已经清理，立即释放刚创建的 Disposable
					if (disposable != null && !disposable.isDisposed()) {
						disposable.dispose();
					}
				}
				else {
					// 只有在未清理的情况下才设置 Disposable
					context.setDisposable(disposable);
				}
			}
		}, executor);
	}

	/**
	 * 处理流式错误 线程安全：使用 remove 操作确保只有一个线程能获取到 context
	 */
	private void handleStreamError(GraphRequest request, Throwable error) {
		String agentId = request.getAgentId();
		String threadId = request.getThreadId();
		log.error("Error in stream processing for threadId: {}: ", threadId, error);
		StreamContext context = streamContextMap.remove(threadId);
		activeHumanFeedbackResumes.remove(threadId);
		multiTurnContextManager.discardPending(request.getConversationId());
		releaseCheckpoint(RunnableConfig.builder().threadId(threadId).build());
		if (context != null && !context.isCleaned()) {
			// 结束 Langfuse span（失败）。先结束根 span 取走 token 汇总，再清理 listener 侧残留。
			if (context.getSpan() != null) {
				langfuseReporter.endSpanError(context.getSpan(), threadId,
						error instanceof Exception ? (Exception) error : new RuntimeException(error));
			}
			// 清理 listener 侧的 attempt 计数器与仍挂着的节点 span，避免无界增长。
			nodeTracingLifecycleListener.finishThread(threadId);
			if (context.getSink() != null && context.getSink().currentSubscriberCount() > 0) {
				context.getSink()
					.tryEmitNext(ServerSentEvent
						.builder(GraphNodeResponse.error(agentId, threadId,
								"Error in stream processing: " + error.getMessage()))
						.event(STREAM_EVENT_ERROR)
						.build());
				context.getSink().tryEmitComplete();
			}
			// 清理资源（cleanup 内部已经保证只执行一次）
			context.cleanup();
		}
	}

	/**
	 * 处理流式完成 线程安全：使用 remove 操作确保只有一个线程能获取到 context
	 */
	private void handleStreamComplete(GraphRequest request) {
		String agentId = request.getAgentId();
		String threadId = request.getThreadId();
		log.info("Stream processing completed successfully for threadId: {}", threadId);
		multiTurnContextManager.finishTurn(request.getConversationId());
		RunnableConfig config = RunnableConfig.builder().threadId(threadId).build();
		boolean awaitingHumanFeedback = isAwaitingHumanFeedback(request, config);
		if (!awaitingHumanFeedback) {
			releaseCheckpoint(config);
		}
		StreamContext context = streamContextMap.remove(threadId);
		activeHumanFeedbackResumes.remove(threadId);
		if (context != null && !context.isCleaned()) {
			// 结束 Langfuse span（成功）。必须在清理节点级 accumulator 之前，否则根 span 拿不到 token 汇总。
			if (context.getSpan() != null) {
				langfuseReporter.endSpanSuccess(context.getSpan(), threadId, context.getCollectedOutput());
			}
			// 正常终止（非等待人工反馈）时清理 listener 侧的 attempt 计数器残留，避免无界增长。
			// 等待人工反馈时保留计数器，让反馈恢复后的 attempt 能接着上一轮递增。
			if (!awaitingHumanFeedback) {
				nodeTracingLifecycleListener.finishThread(threadId);
			}
			if (context.getSink() != null && context.getSink().currentSubscriberCount() > 0) {
				if (awaitingHumanFeedback) {
					context.getSink()
						.tryEmitNext(ServerSentEvent
							.builder(GraphNodeResponse.builder()
								.agentId(agentId)
								.threadId(threadId)
								.eventType(GraphEventType.HUMAN_FEEDBACK_REQUIRED)
								.textType(TextType.TEXT)
								.build())
							.build());
				}
				if (StringUtils.hasText(context.getFinalAnswer())) {
					context.getSink()
						.tryEmitNext(ServerSentEvent
							.builder(GraphNodeResponse.finalAnswer(agentId, threadId, context.getFinalAnswer()))
							.build());
				}
				context.getSink()
					.tryEmitNext(ServerSentEvent.builder(GraphNodeResponse.complete(agentId, threadId))
						.event(STREAM_EVENT_COMPLETE)
						.build());
				context.getSink().tryEmitComplete();
			}
			context.cleanup();
		}
	}

	/**
	 * 处理节点输出
	 */
	private void handleNodeOutput(GraphRequest request, NodeOutput output) {
		log.debug("Received output: {}", output.getClass().getSimpleName());
		StreamContext context = streamContextMap.get(request.getThreadId());
		if (context != null) {
			output.state()
				.value(FINAL_ANSWER)
				.map(Object::toString)
				.filter(StringUtils::hasText)
				.ifPresent(context::setFinalAnswer);
		}
		if (output instanceof StreamingOutput streamingOutput) {
			handleStreamNodeOutput(request, streamingOutput);
		}
	}

	private void handleStreamNodeOutput(GraphRequest request, StreamingOutput output) {
		String threadId = request.getThreadId();
		StreamContext context = streamContextMap.get(threadId);
		// 检查是否已经停止处理
		if (context == null || context.getSink() == null) {
			log.debug("Stream processing already stopped for threadId: {}, skipping output", threadId);
			return;
		}
		String node = output.node();
		String chunk = output.chunk();
		log.debug("Received Stream output: {}", chunk);

		if (chunk == null || chunk.isEmpty()) {
			return;
		}

		// 如果是文本标记符号，则更新文本类型
		TextType originType = context.getTextType();
		TextType textType;
		boolean isTypeSign = false;
		if (originType == null) {
			textType = TextType.getTypeByStratSign(chunk);
			if (textType != TextType.TEXT) {
				isTypeSign = true;
			}
			context.setTextType(textType);
		}
		else {
			textType = TextType.getType(originType, chunk);
			if (textType != originType) {
				isTypeSign = true;
			}
			context.setTextType(textType);
		}
		// 文本标记符号不返回给前端
		if (!isTypeSign) {
			context.appendOutput(chunk);
			StreamContext.StepIdentity stepIdentity = context.resolveStep(node);
			if (PlannerNode.class.getSimpleName().equals(node)) {
				multiTurnContextManager.appendPlannerChunk(request.getConversationId(), chunk);
			}
			GraphNodeResponse response = GraphNodeResponse.builder()
				.agentId(request.getAgentId())
				.threadId(threadId)
				.stepId(stepIdentity.stepId())
				.attempt(stepIdentity.attempt())
				.nodeName(node)
				.text(chunk)
				.textType(textType)
				.build();
			// 检查发送是否成功，如果失败说明客户端已断开
			Sinks.EmitResult result = context.getSink().tryEmitNext(ServerSentEvent.builder(response).build());
			if (result.isFailure()) {
				log.warn("Failed to emit data to sink for threadId: {}, result: {}. Stopping stream processing.",
						threadId, result);
				// 如果发送失败，停止处理
				stopStreamProcessing(threadId);
			}
		}
	}

	private boolean isAwaitingHumanFeedback(GraphRequest request, RunnableConfig config) {
		if (!request.isHumanFeedback()) {
			return false;
		}
		try {
			return checkpointSaver.get(config)
				.map(checkpoint -> HUMAN_FEEDBACK_NODE.equals(checkpoint.getNextNodeId()))
				.orElse(false);
		}
		catch (Exception e) {
			log.warn("Unable to inspect checkpoint for threadId: {}", request.getThreadId(), e);
			return false;
		}
	}

	private void releaseCheckpoint(RunnableConfig config) {
		try {
			checkpointSaver.release(config);
		}
		catch (Exception e) {
			log.warn("Unable to release checkpoint for threadId: {}", config.threadId().orElse("unknown"), e);
		}
	}

}
