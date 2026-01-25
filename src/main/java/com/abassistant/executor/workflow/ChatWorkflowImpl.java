package com.abassistant.executor.workflow;

import com.abassistant.executor.ExecutionStatus;
import com.abassistant.executor.loop.ToolCallDecision;
import com.abassistant.executor.loop.ToolExecutionResult;
import com.abassistant.executor.workflow.activities.LoopActivities;
import com.abassistant.executor.workflow.activities.CommonActivities;
import com.abassistant.memory.model.MemoryContext;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Entity Workflow Architecture for Chat Sessions:
 *
 * ONE workflow per ENTIRE session (not per query).
 * Workflow runs forever until session closed.
 *
 * Key differences from Process Workflow:
 * - run() never returns (uses Continue-As-New when Event History large)
 * - User messages sent via Signal (not creating new workflows)
 * - Session state managed within workflow (conversation history, execution history)
 * - Session state exposed via Query method
 *
 * Workflow Lifecycle:
 * 1. Started with first message (Signal-With-Start)
 * 2. Waits for signals via Workflow.await()
 * 3. Processes Plan-Act Loop for each incoming message
 * 4. Returns response via Event Bus (SSE)
 * 5. Continues waiting for next message
 * 6. Uses Continue-As-New when Event History approaches limits
 * 7. Terminated when closeSession signal received
 */
public class ChatWorkflowImpl implements ChatWorkflow {
    private static final Logger log = LoggerFactory.getLogger(ChatWorkflowImpl.class);
    private static final int MAX_ITERATIONS = 10;
    private static final int MAX_EVENTS_BEFORE_CONTINUE_AS_NEW = 40000;

    // Activity stubs
    private final LoopActivities loopActivities =
        Workflow.newActivityStub(
            LoopActivities.class,
            ActivityOptions.newBuilder()
                .setStartToCloseTimeout(Duration.ofMinutes(5))
                .setRetryOptions(RetryOptions.newBuilder().setMaximumAttempts(2).build())
                .build());

    private final CommonActivities commonActivities =
        Workflow.newActivityStub(
            CommonActivities.class,
            ActivityOptions.newBuilder()
                .setStartToCloseTimeout(Duration.ofSeconds(10))
                .setRetryOptions(RetryOptions.newBuilder().setMaximumAttempts(1).build())  // Best-effort, minimal retry
                .build());

    // Unified Workflow Context - One Session = One Context
    private final WorkflowContext context = new WorkflowContext();

    // Session metadata
    private Instant createdAt;
    private Instant lastActivityAt;
    private int messagesProcessed = 0;
    private int totalIterations = 0;

    // Workflow control state
    private boolean paused;
    private String pauseReason;
    private boolean cancelled;
    private String cancelReason;
    private boolean sessionClosed = false;

    // Signal buffer (holds incoming messages while processing)
    private static class PendingMessage {
        String message;
        Map<String, Object> userParams;  // User-provided parameters

        PendingMessage(String message, Map<String, Object> userParams) {
            this.message = message;
            this.userParams = userParams;
        }
    }

    private PendingMessage pendingMessage;

    // Context update buffer (holds context data from updateContext signal)
    private Map<String, Object> pendingContextUpdate;

    // Current processing state
    private ExecutionStatus currentStatus = ExecutionStatus.RUNNING;

    @Override
    public void run(String sessionId) {
        String workflowId = Workflow.getInfo().getWorkflowId();
        context.setSessionId(sessionId);
        context.setWorkflowId(workflowId);
        this.createdAt = Instant.now();
        this.lastActivityAt = Instant.now();

        log.info("ChatWorkflow.run (Entity): workflowId={}, sessionId={}", workflowId, sessionId);

        // Publish WORKFLOW_STARTED event
        commonActivities.emitEvent(workflowId, "WORKFLOW_ATTACHED",
            "Entity workflow started for session: " + sessionId);

        // Main event loop - runs forever until session closed
        while (!sessionClosed && !cancelled) {
            // Check for Continue-As-New condition
            if (shouldContinueAsNew()) {
                log.info("Event history approaching limit, using Continue-As-New");
                continueAsNew(sessionId);
                return;
            }

            // Check pause/cancel
            if (!checkBeforeIteration(workflowId, 0)) {
                break;
            }

            // Wait for incoming message signal
            Workflow.await(() -> pendingMessage != null || sessionClosed || cancelled);

            // Check if we should exit
            if (cancelled || sessionClosed) {
                break;
            }

            // Process the pending message
            if (pendingMessage != null) {
                PendingMessage msg = pendingMessage;
                pendingMessage = null; // Clear buffer

                processMessage(msg.message, msg.userParams);
                messagesProcessed++;
                lastActivityAt = Instant.now();
            }
        }

        // Session closed or cancelled
        log.info("ChatWorkflow ending: workflowId={}, sessionId={}, messagesProcessed={}",
            context.getWorkflowId(), context.getSessionId(), messagesProcessed);

        if (cancelled) {
            commonActivities.emitEvent(workflowId, "WORKFLOW_CANCELLED", safe(cancelReason));
        } else {
            commonActivities.emitEvent(workflowId, "COMPLETED",
                "Session closed after " + messagesProcessed + " messages");
        }
    }

    /**
     * Process a single message through the Plan-Act Loop.
     * Called by the main event loop when a chatMessage signal is received.
     */
    private void processMessage(String message, Map<String, Object> userParams) {
        String workflowId = context.getWorkflowId();
        log.info("ChatWorkflow.processMessage: workflowId={}, message={}", workflowId, message);

        try {
            // Publish USER_MESSAGE event
            Map<String, Object> userPayload = new HashMap<>();
            userPayload.put("message", message);
            commonActivities.emitEventWithPayload(workflowId, "USER_MESSAGE",
                "User message received", userPayload);

            // WorkflowContext already contains the MemoryContext (set by updateContext signal)
            // Clear execution history for this new Plan-Act Loop
            context.clearExecutionHistory();

            // Run the Plan-Act Loop for this message
            runPlanActLoop(message);

        } catch (Exception e) {
            log.error("Error processing message: {}", e.getMessage(), e);
            commonActivities.emitEvent(workflowId, "ERROR", "Error processing message: " + e.getMessage());
        }
    }

    @Override
    public void chatMessage(String message, Map<String, Object> userParams) {
        String workflowId = context.getWorkflowId();
        log.info("ChatWorkflow.chatMessage signal: workflowId={}, message={}", workflowId, message);

        // Store message in buffer for main loop to process
        this.pendingMessage = new PendingMessage(message, userParams);

        // Publish event
        commonActivities.emitEvent(workflowId, "USER_MESSAGE",
            "Message signal received: " + message);
    }

    @Override
    public void updateContext(Map<String, Object> contextData) {
        String workflowId = context.getWorkflowId();
        log.info("ChatWorkflow.updateContext signal: workflowId={}, contextData={}", workflowId, contextData);

        // Store context update in buffer
        this.pendingContextUpdate = contextData;

        // Apply the context update to WorkflowContext
        if (contextData != null && contextData.containsKey("memoryContext")) {
            Object memContextObj = contextData.get("memoryContext");
            if (memContextObj instanceof MemoryContext) {
                context.setMemoryContext((MemoryContext) memContextObj);
                log.info("WorkflowContext updated with MemoryContext");
            }
        }

        // Publish event
        commonActivities.emitEvent(workflowId, "CONTEXT_UPDATED",
            "Workflow context updated");
    }

    @Override
    public void closeSession() {
        String workflowId = context.getWorkflowId();
        log.info("ChatWorkflow.closeSession signal: workflowId={}", workflowId);
        this.sessionClosed = true;
        commonActivities.emitEvent(workflowId, "WORKFLOW_PAUSED", "Session close requested");
    }

    @Override
    public ChatSessionState getSessionState() {
        ChatSessionState state = new ChatSessionState();
        state.setSessionId(context.getSessionId());
        state.setWorkflowId(context.getWorkflowId());
        state.setStatus(this.currentStatus);
        state.setCreatedAt(this.createdAt);
        state.setLastActivityAt(this.lastActivityAt);
        state.setMessagesProcessed(this.messagesProcessed);
        state.setTotalIterations(this.totalIterations);
        state.setPaused(this.paused);
        state.setCancelled(this.cancelled);

        // Note: conversation history is now in MemoryContext.recent
        // It's loaded on demand and not copied here to avoid stale data

        return state;
    }

    /**
     * The Plan-Act Loop runs entirely within the Workflow.
     * Each iteration:
     * 1. Call Activity: LLM decides next action
     * 2. If DONE → return result
     * 3. If ASK_USER → wait for userReply Update, then continue
     * 4. If CONTINUE → call Activity: execute tool, then continue
     */
    private ChatExecutionResult runPlanActLoop(String userMessage) {
        String workflowId = context.getWorkflowId();

        // Publish LOOP_STARTED event
        commonActivities.emitEvent(workflowId, "LOOP_STARTED",
            "Plan-Act Loop started with maxIterations=" + MAX_ITERATIONS);

        for (int iteration = 1; iteration <= MAX_ITERATIONS; iteration++) {
            log.info("Plan-Act Loop iteration {}/{}", iteration, MAX_ITERATIONS);
            totalIterations++;

            // Check for pause/cancel
            if (!checkBeforeIteration(workflowId, iteration)) {
                return buildCancelled(workflowId);
            }

            // Publish LOOP_ITERATION event
            commonActivities.emitEvent(workflowId, "LOOP_ITERATION",
                "Iteration " + iteration + "/" + MAX_ITERATIONS);

            // Activity 1: Let LLM decide the next action
            // Convert MemoryContext.recent to List<String> format for LoopPlanner
            List<String> conversationHistory = convertToConversationHistory(context.getMemoryContext());

            ToolCallDecision decision = loopActivities.decideAction(
                workflowId,
                userMessage,
                context.getExecutionHistory(),
                context.getMemoryContext(),
                conversationHistory
            );

            // Publish LOOP_DECISION event
            Map<String, Object> decisionPayload = new HashMap<>();
            decisionPayload.put("iteration", iteration);
            decisionPayload.put("action", decision.getAction());
            if (decision.getReason() != null) {
                decisionPayload.put("reason", decision.getReason());
            }
            if (decision.getQuestion() != null) {
                decisionPayload.put("question", decision.getQuestion());
            }
            if (decision.getToolName() != null) {
                decisionPayload.put("toolName", decision.getToolName());
            }
            if (decision.getToolArgs() != null) {
                decisionPayload.put("toolArgs", decision.getToolArgs());
            }
            commonActivities.emitEventWithPayload(workflowId, "LOOP_DECISION",
                "Loop decision: " + decision.getAction(), decisionPayload);

            // Handle the decision
            if (decision.getAction() == ToolCallDecision.ActionType.DONE) {
                log.info("LLM decided to terminate after {} iterations", iteration);
                return buildCompleted(workflowId, decision.getAnswer(), iteration);
            }

            if (decision.getAction() == ToolCallDecision.ActionType.ASK_USER) {
                log.info("LLM decided to ask user for clarification");
                return waitForUserReply(workflowId, decision, iteration);
            }

            if (decision.getAction() == ToolCallDecision.ActionType.SUB_AGENT) {
                log.info("LLM decided to delegate to SubAgent: {}", decision.getSubAgentName());
                // Run SubAgent in nested loop (within Workflow, not as Activity)
                runSubAgentLoop(workflowId, decision, iteration);
            }

            if (decision.getAction() == ToolCallDecision.ActionType.CONTINUE) {
                log.info("LLM decided to continue with tool: {}", decision.getToolName());
                executeToolAndContinue(workflowId, decision, iteration);
            }
        }

        // Max iterations reached
        log.warn("Reached max iterations ({}) without completion", MAX_ITERATIONS);
        commonActivities.emitEvent(workflowId, "MAX_ITERATIONS_REACHED",
            "Stopped after " + MAX_ITERATIONS + " iterations");

        ChatExecutionResult result = new ChatExecutionResult();
        result.setWorkflowId(workflowId);
        result.setStatus(ExecutionStatus.FAILED);
        result.setAnswer("达到最大迭代次数 (" + MAX_ITERATIONS + ")，未能完成。如需更多信息请继续提问。");
        return result;
    }

    /**
     * Execute a tool and add result to execution history.
     */
    private void executeToolAndContinue(String workflowId, ToolCallDecision decision, int iteration) {
        // Publish TOOL_CALL event
        Map<String, Object> payload = new HashMap<>();
        payload.put("iteration", iteration);
        payload.put("toolName", decision.getToolName());
        payload.put("toolArgs", decision.getToolArgs());
        payload.put("reason", decision.getReason());
        commonActivities.emitEventWithPayload(workflowId, "TOOL_CALL",
            "Calling tool: " + decision.getToolName(), payload);

        // Activity 2: Execute the tool
        Map<String, Object> toolResult = loopActivities.executeTool(
            workflowId,
            decision.getToolName(),
            decision.getToolArgs()
        );

        // Save to execution history
        ToolExecutionResult executionResult = new ToolExecutionResult(
            decision.getToolName(),
            decision.getToolArgs(),
            toolResult
        );
        context.getExecutionHistory().add(executionResult);

        // Publish TOOL_RESULT event
        Map<String, Object> resultPayload = new HashMap<>();
        resultPayload.put("iteration", iteration);
        resultPayload.put("toolName", decision.getToolName());
        resultPayload.put("result", toolResult);
        commonActivities.emitEventWithPayload(workflowId, "TOOL_RESULT",
            "Tool result received", resultPayload);
    }

    /**
     * Run SubAgent's nested Plan-Act Loop within the Workflow.
     * SubAgent loops run as part of Workflow logic (not as Activities).
     */
    private void runSubAgentLoop(String workflowId, ToolCallDecision decision, int mainIteration) {
        String subAgentName = decision.getSubAgentName();
        String subAgentTask = decision.getSubAgentTask();

        // Check nesting level (max 2 levels: 0 = main loop, 1 = sub-agent)
        final int MAX_NESTING_LEVEL = 1;
        if (context.getNestingLevel() > MAX_NESTING_LEVEL) {
            log.warn("Maximum nesting level exceeded for SubAgent: {}", subAgentName);
            Map<String, Object> errorResult = new HashMap<>();
            errorResult.put("error", "Maximum nesting level exceeded");
            errorResult.put("subAgentName", subAgentName);
            errorResult.put("status", "FAILED");
            addSubAgentResultToHistory(subAgentName, subAgentTask, errorResult, mainIteration);
            return;
        }

        // Validate subAgentName (already validated by LoopPlanner, but double-check)
        if (subAgentName == null || subAgentName.trim().isEmpty()) {
            log.warn("Invalid SubAgent name");
            Map<String, Object> errorResult = new HashMap<>();
            errorResult.put("error", "Invalid SubAgent name");
            errorResult.put("subAgentName", subAgentName);
            errorResult.put("status", "FAILED");
            addSubAgentResultToHistory(subAgentName, subAgentTask, errorResult, mainIteration);
            return;
        }

        // Use default max iterations for SubAgent (configurable per SubAgent type in the future)
        int maxSubAgentIterations = getDefaultMaxIterations(subAgentName);

        // Publish SUB_AGENT_CALL event
        Map<String, Object> payload = new HashMap<>();
        payload.put("iteration", mainIteration);
        payload.put("subAgentName", subAgentName);
        payload.put("subAgentTask", subAgentTask);
        payload.put("reason", decision.getReason());
        payload.put("nestingLevel", context.getNestingLevel());
        commonActivities.emitEventWithPayload(workflowId, "SUB_AGENT_CALL",
            "Delegating to SubAgent: " + subAgentName, payload);

        // Create child context for SubAgent execution
        WorkflowContext childContext = context.createChildContext();

        // Run nested Plan-Act Loop for SubAgent
        String subAgentAnswer = null;
        List<ToolExecutionResult> subAgentHistory = new ArrayList<>();

        for (int subIteration = 1; subIteration <= maxSubAgentIterations; subIteration++) {
            log.info("SubAgent '{}' iteration {}/{}", subAgentName, subIteration, maxSubAgentIterations);

            // Check for pause/cancel
            if (!checkBeforeIteration(workflowId, mainIteration)) {
                subAgentAnswer = "SubAgent执行被中断";
                break;
            }

            // Activity: Get LLM decision for SubAgent
            ToolCallDecision subDecision = loopActivities.decideAction(
                workflowId,
                subAgentTask,
                subAgentHistory,
                context.getMemoryContext(),
                null  // No separate conversation history for SubAgent
            );

            // Handle SubAgent decision
            if (subDecision.getAction() == ToolCallDecision.ActionType.DONE) {
                log.info("SubAgent '{}' completed after {} iterations", subAgentName, subIteration);
                subAgentAnswer = subDecision.getAnswer();
                break;
            }

            if (subDecision.getAction() == ToolCallDecision.ActionType.CONTINUE) {
                // Activity: Execute tool
                Map<String, Object> toolResult = loopActivities.executeTool(
                    workflowId,
                    subDecision.getToolName(),
                    subDecision.getToolArgs()
                );

                ToolExecutionResult executionResult = new ToolExecutionResult(
                    subDecision.getToolName(),
                    subDecision.getToolArgs(),
                    toolResult
                );
                subAgentHistory.add(executionResult);
            }

            // ASK_USER and SUB_AGENT not supported in nested loops
            if (subDecision.getAction() == ToolCallDecision.ActionType.ASK_USER ||
                subDecision.getAction() == ToolCallDecision.ActionType.SUB_AGENT) {
                log.warn("SubAgent '{}' cannot perform {} action, terminating",
                    subAgentName, subDecision.getAction());
                subAgentAnswer = "SubAgent执行遇到限制: " + subDecision.getAction();
                break;
            }
        }

        // Build SubAgent result
        Map<String, Object> subAgentResult = new HashMap<>();
        subAgentResult.put("subAgentName", subAgentName);
        subAgentResult.put("status", subAgentAnswer != null ? "COMPLETED" : "FAILED");
        subAgentResult.put("answer", subAgentAnswer != null ? subAgentAnswer : "SubAgent未能完成任务");
        subAgentResult.put("summary", String.format("[%s] %s", subAgentName,
            subAgentAnswer != null ? subAgentAnswer : "执行失败"));

        // Add result to parent execution history
        addSubAgentResultToHistory(subAgentName, subAgentTask, subAgentResult, mainIteration);

        // Publish SUB_AGENT_RESULT event
        Map<String, Object> resultPayload = new HashMap<>();
        resultPayload.put("iteration", mainIteration);
        resultPayload.put("subAgentName", subAgentName);
        resultPayload.put("result", subAgentResult);
        commonActivities.emitEventWithPayload(workflowId, "SUB_AGENT_RESULT",
            "SubAgent result received", resultPayload);
    }

    /**
     * Add SubAgent result to parent execution history.
     */
    private void addSubAgentResultToHistory(String subAgentName, String subAgentTask,
            Map<String, Object> subAgentResult, int iteration) {
        Map<String, Object> taskArgs = new HashMap<>();
        taskArgs.put("task", subAgentTask);
        ToolExecutionResult executionResult = new ToolExecutionResult(
            "sub_agent:" + subAgentName,
            taskArgs,
            subAgentResult
        );
        context.getExecutionHistory().add(executionResult);
    }

    /**
     * Get default max iterations for a SubAgent type.
     * In the future, this could be loaded from config or per-SubAgent settings.
     */
    private int getDefaultMaxIterations(String subAgentName) {
        // Different SubAgent types may have different default limits
        switch (subAgentName) {
            case "research_agent":
                return 5;
            case "api_agent":
                return 3;
            case "data_agent":
                return 5;
            default:
                return 3;  // Default for unknown SubAgent types
        }
    }

    /**
     * Wait for user reply via Signal.
     * In Entity Workflow, ASK_USER should NOT return - instead, we break out of the Plan-Act Loop
     * and let the workflow return to the main event loop to wait for the next chatMessage signal.
     */
    private ChatExecutionResult waitForUserReply(String workflowId, ToolCallDecision decision, int iteration) {
        // Publish NEED_USER_INPUT event
        Map<String, Object> payload = new HashMap<>();
        payload.put("iteration", iteration);
        payload.put("reason", decision.getReason());
        payload.put("question", decision.getQuestion());
        commonActivities.emitEventWithPayload(workflowId, "NEED_USER_INPUT",
            "Need user input: " + decision.getQuestion(), payload);

        // Publish WORKFLOW_WAITING_USER event
        commonActivities.emitEvent(workflowId, "WORKFLOW_WAITING_USER",
            "Waiting for user reply via chatMessage signal");

        // Note: Assistant's question will be saved to Memory via MemorySink (processing NEED_USER_INPUT event)

        // Return NEED_USER_INPUT status - this signals the workflow to exit the Plan-Act Loop
        // and return to the main event loop to wait for the next chatMessage signal
        ChatExecutionResult result = new ChatExecutionResult();
        result.setWorkflowId(workflowId);
        result.setStatus(ExecutionStatus.NEED_USER_INPUT);
        result.setAnswer(decision.getQuestion());

        return result;
    }

    @Override
    public void pause(String reason) {
        this.pauseReason = safe(reason);
        this.paused = true;
    }

    @Override
    public void resume() {
        this.paused = false;
        this.pauseReason = "";
    }

    @Override
    public void cancel(String reason) {
        this.cancelled = true;
        this.cancelReason = safe(reason);
    }

    private boolean checkBeforeIteration(String workflowId, int iteration) {
        Workflow.sleep(Duration.ZERO);

        if (cancelled) {
            return false;
        }

        if (!paused) {
            return true;
        }

        String msg = "paused at iteration " + iteration;
        if (pauseReason != null && !pauseReason.trim().isEmpty()) {
            msg = msg + " (" + pauseReason.trim() + ")";
        }
        commonActivities.emitEvent(workflowId, "WORKFLOW_PAUSED", msg);

        Workflow.await(() -> !paused || cancelled);
        if (cancelled) {
            return false;
        }

        commonActivities.emitEvent(workflowId, "WORKFLOW_RESUMED", "resumed");
        return true;
    }

    private ChatExecutionResult buildCompleted(String workflowId, String answer, int iterations) {
        commonActivities.emitEvent(workflowId, "TASK_COMPLETED",
            "Task completed after " + iterations + " iterations");

        ChatExecutionResult result = new ChatExecutionResult();
        result.setWorkflowId(workflowId);
        result.setStatus(ExecutionStatus.COMPLETED);
        result.setAnswer(answer);

        // Publish COMPLETED event
        Map<String, Object> payload = new HashMap<>();
        payload.put("answer", answer);
        payload.put("iterations", iterations);
        commonActivities.emitEventWithPayload(workflowId, "COMPLETED",
            "Plan-Act Loop completed", payload);

        return result;
    }

    private ChatExecutionResult buildCancelled(String workflowId) {
        commonActivities.emitEvent(workflowId, "WORKFLOW_CANCELLED", safe(cancelReason));

        ChatExecutionResult result = new ChatExecutionResult();
        result.setWorkflowId(workflowId);
        result.setStatus(ExecutionStatus.CANCELLED);
        result.setAnswer("操作已取消。");
        return result;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    /**
     * Convert MemoryContext.recent to List<String> format for LoopPlanner.
     * RecentItem format: {role: "user/assistant", text: "message"}
     * Output format: ["User: message", "Assistant: response"]
     */
    private List<String> convertToConversationHistory(MemoryContext memoryContext) {
        List<String> history = new ArrayList<>();
        if (memoryContext == null || memoryContext.getRecent() == null) {
            return history;
        }

        for (com.abassistant.memory.model.RecentItem item : memoryContext.getRecent()) {
            String role = item.getRole();
            String text = item.getText();
            if (role != null && text != null) {
                // Capitalize first letter for consistency
                String formattedRole = role.substring(0, 1).toUpperCase() + role.substring(1);
                history.add(formattedRole + ": " + text);
            }
        }
        return history;
    }

    /**
     * Check if Event History is approaching limits and Continue-As-New is needed.
     * Temporal limit: 50,000 events or 50MB.
     * We trigger at 40,000 events to be safe.
     */
    private boolean shouldContinueAsNew() {
        long currentEventCount = Workflow.getInfo().getHistorySize();
        return currentEventCount >= MAX_EVENTS_BEFORE_CONTINUE_AS_NEW;
    }

    /**
     * Continue workflow execution with a new Workflow Execution.
     * Resets Event History while preserving the Workflow ID.
     * All conversation history and execution results are stored in MemoryService,
     * so only sessionId is needed to restore state.
     */
    private void continueAsNew(String sessionId) {
        log.info("Continuing workflow as new: sessionId={}, events={}, messagesProcessed={}",
            sessionId, Workflow.getInfo().getHistorySize(), messagesProcessed);

        // All state is stored in MemoryService (conversation history, episodic memory)
        // New workflow execution will reload from MemoryService on next message
        Workflow.continueAsNew(sessionId);
    }
}
