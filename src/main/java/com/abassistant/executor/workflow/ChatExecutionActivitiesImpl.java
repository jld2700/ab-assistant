package com.abassistant.executor.workflow;

import com.abassistant.executor.ExecutionStatus;
import com.abassistant.executor.event.ExecutionContextHolder;
import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventPublisher;
import com.abassistant.executor.event.ExecutionEventType;
import com.abassistant.llm.LlmService;
import com.abassistant.memory.MemoryService;
import com.abassistant.planner.Plan;
import com.abassistant.planner.PlanStep;
import com.abassistant.planner.PlannerService;
import com.abassistant.planner.model.ChatRequest;
import com.abassistant.planner.model.StepType;
import com.abassistant.tool.web.TavilyWebSearchClient;
import com.abassistant.tool.web.TavilyWebSearchClient.TavilyWebSearchResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class ChatExecutionActivitiesImpl implements ChatExecutionActivities {
  private final PlannerService plannerService;
  private final LlmService llmService;
  private final MemoryService memoryService;
  private final ExecutionEventPublisher eventPublisher;
  private final TavilyWebSearchClient tavilyWebSearchClient;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public ChatExecutionActivitiesImpl(
      PlannerService plannerService,
      LlmService llmService,
      MemoryService memoryService,
      ExecutionEventPublisher eventPublisher,
      TavilyWebSearchClient tavilyWebSearchClient) {
    this.plannerService = plannerService;
    this.llmService = llmService;
    this.memoryService = memoryService;
    this.eventPublisher = eventPublisher;
    this.tavilyWebSearchClient = tavilyWebSearchClient;
  }

  @Override
  public void emitEvent(String workflowId, String type, String message) {
    ExecutionEventType parsed;
    try {
      parsed = ExecutionEventType.valueOf(type);
    } catch (Exception ignored) {
      parsed = ExecutionEventType.ERROR;
    }
    publish(ExecutionEvent.of(workflowId, parsed, message));
  }

  @Override
  public Plan plan(String workflowId, ChatRequest request) {
    ExecutionContextHolder.set(workflowId, request == null ? null : request.getSessionId());
    try {
      ExecutionEvent userMessage =
          ExecutionEvent.of(workflowId, ExecutionEventType.USER_MESSAGE, safe(request.getMessage()));
      userMessage.getPayload().put("sessionId", request.getSessionId());
      publish(userMessage);
      Plan plan = plannerService.plan(request.getMessage(), request.getContext(), request.getSessionId());
      ExecutionEvent created = ExecutionEvent.of(workflowId, ExecutionEventType.PLAN_CREATED, "plan created");
      created.getPayload().put("plan", plan);
      publish(created);
      return plan;
    } finally {
      ExecutionContextHolder.clear();
    }
  }

  @Override
  public ChatExecutionResult execute(
      String workflowId, ChatRequest request, Plan plan, int startIndex, Map<String, Object> toolResults) {
    ExecutionContextHolder.set(workflowId, request == null ? null : request.getSessionId());
    try {
      ChatExecutionResult result = new ChatExecutionResult();
      result.setWorkflowId(workflowId);
      result.setPlan(plan);
      result.setStatus(ExecutionStatus.RUNNING);

      Map<String, Object> toolResultsCopy =
          toolResults == null ? new HashMap<String, Object>() : new HashMap<String, Object>(toolResults);

      if (plan == null || plan.getSteps() == null) {
        result.setStatus(ExecutionStatus.FAILED);
        ExecutionEvent e = ExecutionEvent.of(workflowId, ExecutionEventType.ERROR, "plan is empty");
        publish(e);
        result.setNextStepIndex(startIndex);
        return result;
      }

      if (startIndex < 0) {
        startIndex = 0;
      }

      for (int i = startIndex; i < plan.getSteps().size(); i++) {
        PlanStep step = plan.getSteps().get(i);
        if (step == null || step.getType() == null) {
          continue;
        }

        if (step.getType() == StepType.TOOL) {
          ExecutionEvent toolCall =
              ExecutionEvent.of(workflowId, ExecutionEventType.TOOL_CALL, safe(step.getToolName()));
          toolCall.getPayload().put("stepId", step.getStepId());
          toolCall.getPayload().put("toolName", step.getToolName());
          toolCall.getPayload().put("toolArgs", step.getToolArgs());
          publish(toolCall);

          Map<String, Object> toolResult =
              executeTool(workflowId, step.getStepId(), step.getToolName(), step.getToolArgs());
          toolResultsCopy.put(step.getStepId(), toolResult);

          ExecutionEvent toolEvent =
              ExecutionEvent.of(workflowId, ExecutionEventType.TOOL_RESULT, step.getToolName());
          toolEvent.getPayload().put("stepId", step.getStepId());
          toolEvent.getPayload().put("toolName", step.getToolName());
          toolEvent.getPayload().put("result", toolResult);
          publish(toolEvent);

          // Return after each TOOL step so the workflow can checkpoint (pause/cancel) between steps.
          result.setStatus(ExecutionStatus.RUNNING);
          result.setToolResults(toolResultsCopy);
          result.setNextStepIndex(i + 1);
          return result;
        } else if (step.getType() == StepType.ASK_USER) {
          String question = buildClarifyQuestion(request, plan, toolResultsCopy);
          result.setStatus(ExecutionStatus.NEED_USER_INPUT);
          result.setQuestion(question);
          result.setToolResults(toolResultsCopy);
          result.setNextStepIndex(i + 1);

          ExecutionEvent ask = ExecutionEvent.of(workflowId, ExecutionEventType.NEED_USER_INPUT, "need user input");
          ask.getPayload().put("question", question);
          publish(ask);
          return result;
        } else if (step.getType() == StepType.GENERATE) {
          String answer = buildFinalAnswer(request, plan, toolResultsCopy);
          result.setAnswer(answer);
          result.setToolResults(toolResultsCopy);
          result.setNextStepIndex(i + 1);
          result.setStatus(ExecutionStatus.COMPLETED);

          ExecutionEvent done = ExecutionEvent.of(workflowId, ExecutionEventType.COMPLETED, "completed");
          done.getPayload().put("answer", answer);
          publish(done);
          return result;
        }
      }

      result.setStatus(ExecutionStatus.COMPLETED);
      result.setToolResults(toolResultsCopy);
      result.setNextStepIndex(plan.getSteps().size());
      publish(ExecutionEvent.of(workflowId, ExecutionEventType.COMPLETED, "completed (no GENERATE step)"));
      return result;
    } finally {
      ExecutionContextHolder.clear();
    }
  }

  private Map<String, Object> executeTool(
      String workflowId, String stepId, String toolName, JsonNode toolArgs) {
    if ("web_search".equals(toolName)) {
      try {
        return executeWebSearch(workflowId, stepId, toolArgs);
      } catch (Exception e) {
        Map<String, Object> out = new HashMap<String, Object>();
        out.put("toolName", "web_search");
        out.put("provider", "tavily");
        out.put("implemented", Boolean.FALSE);
        out.put("rawRef", "");
        out.put("error", String.valueOf(e.getMessage()));
        out.put("args", toJson(toolArgs));
        return out;
      }
    }

    Map<String, Object> out = new HashMap<String, Object>();
    out.put("toolName", toolName);
    out.put("implemented", Boolean.FALSE);
    out.put("rawRef", "");
    out.put("error", "NOT_IMPLEMENTED");
    out.put("args", toJson(toolArgs));
    return out;
  }

  private Map<String, Object> executeWebSearch(String workflowId, String stepId, JsonNode toolArgs) {
    String query = "";
    Integer topK = null;
    if (toolArgs != null && toolArgs.isObject()) {
      query = toolArgs.path("query").asText("");
      if (!toolArgs.path("topK").isMissingNode() && toolArgs.path("topK").canConvertToInt()) {
        topK = Integer.valueOf(toolArgs.path("topK").asInt());
      }
    }

    TavilyWebSearchResponse response = tavilyWebSearchClient.search(query, topK);
    String rawRef = storeToolRaw(workflowId, stepId, response.getRaw());

    Map<String, Object> out = new HashMap<String, Object>();
    out.put("toolName", "web_search");
    out.put("provider", "tavily");
    out.put("implemented", Boolean.TRUE);
    out.put("query", response.getQuery());
    out.put("topK", Integer.valueOf(response.getTopK()));
    out.put("results", response.getResults());
    out.put("rawRef", rawRef);
    return out;
  }

  private String storeToolRaw(String workflowId, String stepId, String rawJson) {
    if (rawJson == null) {
      rawJson = "";
    }

    String safeWorkflowId = workflowId == null ? "unknown" : workflowId.replaceAll("[^a-zA-Z0-9._-]", "_");
    String safeStepId = stepId == null ? "step" : stepId.replaceAll("[^a-zA-Z0-9._-]", "_");
    Path baseDir = Paths.get("data", "tool-raw", safeWorkflowId);
    Path file = baseDir.resolve(safeStepId + ".json");
    try {
      Files.createDirectories(baseDir);
      Files.write(
          file,
          rawJson.getBytes(StandardCharsets.UTF_8),
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.WRITE);
      return file.toString();
    } catch (Exception e) {
      return "";
    }
  }

  private String buildClarifyQuestion(ChatRequest request, Plan plan, Map<String, Object> toolResults) {
    String system =
        "You are a helpful assistant. Ask ONE concise clarifying question to proceed. Do not include reasoning.";
    Map<String, Object> enrichedContext =
        memoryService.enrichContext(request == null ? null : request.getSessionId(), request == null ? "" : request.getMessage(), request == null ? null : request.getContext());
    String user =
        "User message:\n"
            + safe(request.getMessage())
            + "\n\nPlan:\n"
            + toJson(plan)
            + "\n\nMemory:\n"
            + toJson(enrichedContext.get("memory"))
            + "\n\nTool results so far:\n"
            + toJson(expandToolResultsForPrompt(toolResults));
    String out = llmService.chatCompletions(system, user, "executor.ask_user");
    if (out == null || out.trim().isEmpty()) {
      return "我还需要你补充一个关键信息：你期望的输出是什么（例如：排查步骤/可能原因/可执行命令）？";
    }
    return out.trim();
  }

  private String buildFinalAnswer(ChatRequest request, Plan plan, Map<String, Object> toolResults) {
    String system =
        "You are a helpful assistant. Use tool results if present. Be concise and actionable. Do not include reasoning.";
    Map<String, Object> enrichedContext =
        memoryService.enrichContext(request == null ? null : request.getSessionId(), request == null ? "" : request.getMessage(), request == null ? null : request.getContext());
    String user =
        "User message:\n"
            + safe(request.getMessage())
            + "\n\nContext:\n"
            + toJson(enrichedContext)
            + "\n\nPlan:\n"
            + toJson(plan)
            + "\n\nTool results:\n"
            + toJson(expandToolResultsForPrompt(toolResults));
    String out = llmService.chatCompletions(system, user, "executor.generate");
    if (out == null) {
      return "LLM 调用失败，无法生成回答。";
    }
    return out.trim();
  }

  private Map<String, Object> expandToolResultsForPrompt(Map<String, Object> toolResults) {
    if (toolResults == null || toolResults.isEmpty()) {
      return toolResults;
    }

    Map<String, Object> expanded = new HashMap<String, Object>();
    for (Map.Entry<String, Object> entry : toolResults.entrySet()) {
      expanded.put(entry.getKey(), expandOneToolResult(entry.getValue()));
    }
    return expanded;
  }

  @SuppressWarnings("unchecked")
  private Object expandOneToolResult(Object toolResult) {
    if (!(toolResult instanceof Map)) {
      return toolResult;
    }

    Map<String, Object> map = (Map<String, Object>) toolResult;
    Object toolName = map.get("toolName");
    if (!"web_search".equals(toolName)) {
      return toolResult;
    }

    Object rawRef = map.get("rawRef");
    if (!(rawRef instanceof String) || ((String) rawRef).trim().isEmpty()) {
      return toolResult;
    }

    List<Map<String, Object>> documents = loadTavilyDocumentsFromRaw((String) rawRef);
    if (documents.isEmpty()) {
      return toolResult;
    }

    Map<String, Object> copy = new HashMap<String, Object>(map);
    copy.put("documents", documents);
    return copy;
  }

  private List<Map<String, Object>> loadTavilyDocumentsFromRaw(String rawRefPath) {
    List<Map<String, Object>> documents = new ArrayList<Map<String, Object>>();
    if (rawRefPath == null || rawRefPath.trim().isEmpty()) {
      return documents;
    }

    try {
      Path path = Paths.get(rawRefPath);
      if (!Files.exists(path)) {
        return documents;
      }
      String rawJson = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
      JsonNode root = objectMapper.readTree(rawJson);
      JsonNode results = root.path("results");
      if (!results.isArray()) {
        return documents;
      }

      for (int i = 0; i < results.size(); i++) {
        JsonNode item = results.get(i);
        if (item == null || !item.isObject()) {
          continue;
        }
        String title = item.path("title").asText("");
        String url = item.path("url").asText("");
        String content = item.path("raw_content").asText("");
        if (content == null || content.trim().isEmpty()) {
          content = item.path("content").asText("");
        }
        content = truncate(content, 6000);

        if ((title == null || title.isEmpty()) && (url == null || url.isEmpty()) && content.isEmpty()) {
          continue;
        }
        Map<String, Object> doc = new HashMap<String, Object>();
        doc.put("title", title);
        doc.put("url", url);
        doc.put("content", content);
        documents.add(doc);
      }
    } catch (Exception ignored) {
      return documents;
    }

    return documents;
  }

  private static String truncate(String value, int maxChars) {
    if (value == null) {
      return "";
    }
    String v = value.trim();
    if (maxChars <= 0 || v.length() <= maxChars) {
      return v;
    }
    return v.substring(0, maxChars) + "...";
  }

  private String toJson(Object value) {
    if (value == null) {
      return "";
    }
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception e) {
      return String.valueOf(value);
    }
  }

  private static String safe(String value) {
    return value == null ? "" : value;
  }

  private void publish(ExecutionEvent event) {
    if (event == null) {
      return;
    }
    eventPublisher.emit(event);
  }
}
