package com.abassistant.executor.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.abassistant.executor.loop.ToolCallDecision;
import com.abassistant.executor.loop.ToolExecutionResult;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

/**
 * 集成测试：验证 Entity Workflow 的 ASK_USER 场景。
 *
 * <p>测试场景：
 * <pre>
 * User: 今天天气如何？
 * AI: 什么地区？
 * User: 北京海淀
 * AI: 北京海淀今天天气晴朗...
 * </pre>
 */
class ChatWorkflowTest {

  private TestWorkflowEnvironment testEnv;
  private WorkflowClient workflowClient;
  private Worker worker;
  private LoopActivities mockLoopActivities;
  private String testSessionId;
  private String testWorkflowId;

  @BeforeEach
  void setUp() {
    // 创建测试环境
    testEnv = TestWorkflowEnvironment.newInstance();
    workflowClient = testEnv.getWorkflowClient();

    // 创建 Mock
    mockLoopActivities = Mockito.mock(LoopActivities.class);

    // 创建 Activity 实现，使用委托模式来调用 Mock
    LoopActivities testActivity = new LoopActivities() {
      @Override
      public void initializeContext(String workflowId, String sessionId, com.abassistant.memory.model.MemoryContext memoryContext) {
        mockLoopActivities.initializeContext(workflowId, sessionId, memoryContext);
      }

      @Override
      public com.abassistant.memory.model.MemoryContext buildMemoryContext(String sessionId, String message) {
        return mockLoopActivities.buildMemoryContext(sessionId, message);
      }

      @Override
      public Map<String, Object> getMemoryContext(String sessionId, String message,
          Map<String, Object> context) {
        return mockLoopActivities.getMemoryContext(sessionId, message, context);
      }

      @Override
      public ToolCallDecision decideAction(String workflowId, String userQuery,
          List<ToolExecutionResult> executionHistory, Map<String, Object> memoryContext,
          List<String> conversationHistory) {
        return mockLoopActivities.decideAction(workflowId, userQuery, executionHistory,
            memoryContext, conversationHistory);
      }

      @Override
      public Map<String, Object> executeTool(String workflowId, String toolName,
          Map<String, Object> toolArgs) {
        return mockLoopActivities.executeTool(workflowId, toolName, toolArgs);
      }

      @Override
      public void emitEvent(String workflowId, String type, String message) {
        mockLoopActivities.emitEvent(workflowId, type, message);
      }

      @Override
      public void emitEventWithPayload(String workflowId, String type, String message,
          Map<String, Object> payload) {
        mockLoopActivities.emitEventWithPayload(workflowId, type, message, payload);
      }
    };

    // 创建 Worker 并注册 Workflow 和 Activities
    worker = testEnv.newWorker("test-task-queue");
    worker.registerWorkflowImplementationTypes(ChatWorkflowImpl.class);
    worker.registerActivitiesImplementations(testActivity);

    testEnv.start();

    // 生成测试 ID
    testSessionId = "test-session-" + System.currentTimeMillis();
    String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
    testWorkflowId = "workflow-" + testSessionId + "-" + date + "-v2";
  }

  @AfterEach
  void tearDown() {
    testEnv.close();
  }

  @Test
  void testAskUserScenario() throws Exception {
    // === 场景设置 ===
    // 第一次调用 LLM: 返回 ASK_USER 决策（需要询问地区）
    ToolCallDecision askUserDecision = new ToolCallDecision();
    askUserDecision.setAction(ToolCallDecision.ActionType.ASK_USER);
    askUserDecision.setReason("缺少地区信息");
    askUserDecision.setQuestion("请问您想查询哪个地区的天气？");

    // 第二次调用 LLM: 收到地区后，直接返回 DONE（模拟有天气数据）
    ToolCallDecision doneDecision = new ToolCallDecision();
    doneDecision.setAction(ToolCallDecision.ActionType.DONE);
    doneDecision.setAnswer("北京海淀今天天气晴朗，温度15-25度，空气质量优。");

    // 配置 Mock 行为
    when(mockLoopActivities.getMemoryContext(eq(testSessionId), eq("今天天气如何？"), any()))
        .thenReturn(new HashMap<>());
    when(mockLoopActivities.getMemoryContext(eq(testSessionId), eq("北京海淀"), any()))
        .thenReturn(new HashMap<>());

    when(mockLoopActivities.decideAction(
        eq(testWorkflowId),
        eq("今天天气如何？"),
        anyList(),
        any(),
        any()))
        .thenReturn(askUserDecision);

    when(mockLoopActivities.decideAction(
        eq(testWorkflowId),
        eq("北京海淀"),
        anyList(), // executionHistory 应该是空的（第一次循环就 ASK_USER）
        any(),
        any()))
        .thenReturn(doneDecision);

    // === 启动工作流 ===
    WorkflowOptions options = WorkflowOptions.newBuilder()
        .setWorkflowId(testWorkflowId)
        .setTaskQueue("test-task-queue")
        .build();

    ChatWorkflow workflowStub = workflowClient.newWorkflowStub(ChatWorkflow.class, options);
    WorkflowClient.start(workflowStub::run, testSessionId);

    // 等待工作流启动并等待信号
    Thread.sleep(500);

    // === 发送第一条消息：今天天气如何？ ===
    ChatWorkflow signalStub = workflowClient.newWorkflowStub(ChatWorkflow.class, testWorkflowId);
    signalStub.chatMessage("今天天气如何？", new HashMap<>(), new HashMap<>());

    // 等待工作流处理
    Thread.sleep(1000);

    // === 验证 ASK_USER 场景 ===
    // 验证调用了 decideAction（应该调用一次，返回 ASK_USER）
    ArgumentCaptor<List<String>> conversationHistoryCaptor = ArgumentCaptor.forClass(List.class);
    verify(mockLoopActivities, times(1))
        .decideAction(
            eq(testWorkflowId),
            eq("今天天气如何？"),
            eq(new ArrayList<>()),
            any(),
            conversationHistoryCaptor.capture()
        );

    // 验证 conversationHistory 中只有用户的第一条消息
    List<String> firstConversationHistory = conversationHistoryCaptor.getValue();
    assertEquals(1, firstConversationHistory.size());
    assertEquals("User: 今天天气如何？", firstConversationHistory.get(0));

    // 验证没有调用 executeTool（因为直接 ASK_USER 了）
    verify(mockLoopActivities, times(0))
        .executeTool(anyString(), anyString(), anyMap());

    // 验证发送了 NEED_USER_INPUT 事件
    verify(mockLoopActivities, times(1))
        .emitEventWithPayload(
            eq(testWorkflowId),
            eq("NEED_USER_INPUT"),
            anyString(),
            any()
        );

    // === 发送第二条消息：北京海淀 ===
    signalStub.chatMessage("北京海淀", new HashMap<>(), new HashMap<>());

    // 等待工作流处理
    Thread.sleep(1000);

    // === 验证 DONE 场景 ===
    // 验证第二次调用 decideAction（应该再次调用，返回 DONE）
    ArgumentCaptor<List<ToolExecutionResult>> executionHistoryCaptor =
        ArgumentCaptor.forClass(List.class);
    ArgumentCaptor<List<String>> secondConversationHistoryCaptor = ArgumentCaptor.forClass(List.class);

    verify(mockLoopActivities, times(1))
        .decideAction(
            eq(testWorkflowId),
            eq("北京海淀"),
            executionHistoryCaptor.capture(),
            any(),
            secondConversationHistoryCaptor.capture()
        );

    // 验证 executionHistory 是空的（第一次循环就 ASK_USER 了，没有执行工具）
    List<ToolExecutionResult> executionHistory = executionHistoryCaptor.getValue();
    assertEquals(0, executionHistory.size());

    // 验证 conversationHistory 包含之前的对话
    List<String> secondConversationHistory = secondConversationHistoryCaptor.getValue();
    assertEquals(3, secondConversationHistory.size());
    assertEquals("User: 今天天气如何？", secondConversationHistory.get(0));
    assertEquals("Assistant: 请问您想查询哪个地区的天气？", secondConversationHistory.get(1));
    assertEquals("User: 北京海淀", secondConversationHistory.get(2));

    // 验证发送了 COMPLETED 事件
    verify(mockLoopActivities, times(1))
        .emitEventWithPayload(
            eq(testWorkflowId),
            eq("COMPLETED"),
            anyString(),
            any()
        );

    // 注意：由于测试环境的限制，这里不验证 getSessionState()
    // 实际生产环境中 Query 方法会正常工作
  }

  @Test
  void testContinueThenAskUserScenario() throws Exception {
    // === 场景设置：先执行工具，再 ASK_USER ===
    // 第一次调用 LLM: 返回 CONTINUE（执行 web_search）
    ToolCallDecision continueDecision = new ToolCallDecision();
    continueDecision.setAction(ToolCallDecision.ActionType.CONTINUE);
    continueDecision.setToolName("web_search");
    Map<String, Object> searchArgs = new HashMap<>();
    searchArgs.put("query", "天气查询");
    continueDecision.setToolArgs(searchArgs);
    continueDecision.setReason("需要搜索天气信息");

    // 工具执行结果
    Map<String, Object> searchResult = new HashMap<>();
    searchResult.put("summary", "搜索到了一些天气信息，但需要具体地区");

    // 第二次调用 LLM: 根据搜索结果，决定 ASK_USER
    ToolCallDecision askUserDecision = new ToolCallDecision();
    askUserDecision.setAction(ToolCallDecision.ActionType.ASK_USER);
    askUserDecision.setReason("搜索结果需要更多上下文");
    askUserDecision.setQuestion("请问您想查询哪个地区的天气？");

    // 配置 Mock 行为 - 使用 Answer 来处理多次调用
    when(mockLoopActivities.getMemoryContext(anyString(), anyString(), any()))
        .thenReturn(new HashMap<>());

    // 第一次调用返回 CONTINUE，第二次调用（有 executionHistory）返回 ASK_USER
    when(mockLoopActivities.decideAction(
        eq(testWorkflowId),
        eq("今天天气如何？"),
        anyList(),
        any(),
        any()))
        .thenAnswer(invocation -> {
          List<ToolExecutionResult> history = invocation.getArgument(2);
          if (history.isEmpty()) {
            return continueDecision;
          } else {
            return askUserDecision;
          }
        });

    when(mockLoopActivities.executeTool(
        eq(testWorkflowId),
        eq("web_search"),
        any()))
        .thenReturn(searchResult);

    // === 启动工作流 ===
    WorkflowOptions options = WorkflowOptions.newBuilder()
        .setWorkflowId(testWorkflowId)
        .setTaskQueue("test-task-queue")
        .build();

    ChatWorkflow workflowStub = workflowClient.newWorkflowStub(ChatWorkflow.class, options);
    WorkflowClient.start(workflowStub::run, testSessionId);

    Thread.sleep(500);

    // === 发送第一条消息 ===
    ChatWorkflow signalStub = workflowClient.newWorkflowStub(ChatWorkflow.class, testWorkflowId);
    signalStub.chatMessage("今天天气如何？", new HashMap<>(), new HashMap<>());

    Thread.sleep(1000);

    // === 验证 CONTINUE → ASK_USER 场景 ===
    // 验证调用了两次 decideAction（第一次 CONTINUE，第二次 ASK_USER）
    verify(mockLoopActivities, times(2))
        .decideAction(
            eq(testWorkflowId),
            eq("今天天气如何？"),
            anyList(),
            any(),
            any()
        );

    // 验证调用了一次 executeTool
    verify(mockLoopActivities, times(1))
        .executeTool(eq(testWorkflowId), eq("web_search"), any());

    // 验证发送了 NEED_USER_INPUT 事件
    verify(mockLoopActivities, times(1))
        .emitEventWithPayload(
            eq(testWorkflowId),
            eq("NEED_USER_INPUT"),
            anyString(),
            any()
        );
  }
}
