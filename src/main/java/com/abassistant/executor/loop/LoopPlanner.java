package com.abassistant.executor.loop;

import com.abassistant.agent.SubAgentRegistry;
import com.abassistant.llm.LlmService;
import com.abassistant.memory.model.MemoryContext;
import com.abassistant.memory.model.MiddleSummary;
import com.abassistant.memory.model.RecentItem;
import com.abassistant.memory.model.SemanticBullet;
import com.abassistant.planner.prompt.JsonExtractor;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Plan-Act Loop planner that decides next action based on current state.
 * LLM decides whether to CONTINUE (call more tools) or DONE (return answer).
 */
@Component
public class LoopPlanner {
    private static final Logger log = LoggerFactory.getLogger(LoopPlanner.class);

    private final LlmService llmService;
    private final SubAgentRegistry subAgentRegistry;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final String LOOP_SYSTEM_PROMPT =
        "You are an intelligent assistant that helps users by gathering information and answering questions.\n\n" +
        "DECISION OPTIONS:\n" +
        "1. ASK_USER: Need more information from the user before proceeding\n" +
        "2. CONTINUE: Call a tool (web_search) to gather more information\n" +
        "3. SUB_AGENT: Delegate task to a specialized SubAgent for complex multi-step operations\n" +
        "4. DONE: Have enough information to answer the user's question\n\n" +
        "WHEN TO ASK USER:\n" +
        "- User's question is ambiguous or unclear\n" +
        "- Missing critical context (e.g., location for weather, date for events)\n" +
        "- Need clarification on user's preferences or requirements\n" +
        "- User's request is too broad and needs narrowing\n\n" +
        "WHEN TO USE SUB_AGENT:\n" +
        "- Complex multi-step research tasks (e.g., \"Research AI trends in 2025\")\n" +
        "- Tasks requiring specialized expertise (data analysis, API integration)\n" +
        "- Operations needing multiple tool calls with intermediate processing\n\n" +
        "WHEN TO CONTINUE (web_search):\n" +
        "- Simple factual questions (e.g., \"What's the weather today?\")\n" +
        "- Quick lookups (e.g., \"Who won the 2024 World Cup?\")\n\n" +
        "TERMINATION STRATEGY:\n" +
        "- Prefer early termination over over-gathering information\n" +
        "- It's better to provide a good answer with 2-3 searches than 5+ searches\n" +
        "- Users prefer concise answers over exhaustive information\n" +
        "- If you have 70-80% of the needed information, consider terminating\n\n" +
        "SIGNALS THAT YOU SHOULD TERMINATE:\n" +
        "- User's question has been addressed\n" +
        "- Multiple sources confirm the same information\n" +
        "- Additional searches are unlikely to add significant value\n" +
        "- You've reached iteration limit (consider wrapping up)\n";

    public LoopPlanner(LlmService llmService, SubAgentRegistry subAgentRegistry) {
        this.llmService = llmService;
        this.subAgentRegistry = subAgentRegistry;
    }

    /**
     * Let LLM decide the next action.
     * Returns null if LLM decides task is complete (natural termination).
     */
    public ToolCallDecision decideNextAction(
        String originalUserQuery,
        List<ToolExecutionResult> previousResults,
        MemoryContext memoryContext,
        String workflowId,
        String sessionId
    ) {
        return decideNextAction(originalUserQuery, previousResults, memoryContext, null, workflowId, sessionId);
    }

    /**
     * Let LLM decide the next action with conversation history.
     */
    public ToolCallDecision decideNextAction(
        String originalUserQuery,
        List<ToolExecutionResult> previousResults,
        MemoryContext memoryContext,
        List<String> conversationHistory,
        String workflowId,
        String sessionId
    ) {
        String prompt = buildDecisionPrompt(originalUserQuery, previousResults, memoryContext, conversationHistory);

        log.info("LoopPlanner: Calling LLM with tag=loop_planner.decide_action");
        String response = llmService.chatCompletions(
            LOOP_SYSTEM_PROMPT,
            prompt,
            "loop_planner.decide_action",
            workflowId,
            sessionId
        );
        log.info("LoopPlanner: LLM response={}, response length={}",
            response == null ? "null" : "not null",
            response == null ? 0 : response.length());

        if (response == null || response.trim().isEmpty()) {
            // Fallback: consider as DONE
            ToolCallDecision fallback = new ToolCallDecision();
            fallback.setAction(ToolCallDecision.ActionType.DONE);
            fallback.setAnswer("抱歉，我无法做出决策。");
            return fallback;
        }

        return parseDecision(response);
    }


    private String buildDecisionPrompt(
        String userQuery,
        List<ToolExecutionResult> previousResults,
        MemoryContext memoryContext,
        List<String> conversationHistory
    ) {
        StringBuilder prompt = new StringBuilder();

        // 添加对话历史
        if (conversationHistory != null && !conversationHistory.isEmpty()) {
            prompt.append("Conversation History:\n");
            for (String entry : conversationHistory) {
                prompt.append(entry).append("\n");
            }
            prompt.append("\n");
        }

        prompt.append("Current User Query:\n").append(userQuery).append("\n\n");

        prompt.append("Previous Actions and Results:\n");
        if (previousResults == null || previousResults.isEmpty()) {
            prompt.append("(None - this is the first action)\n");
        } else {
            for (int i = 0; i < previousResults.size(); i++) {
                ToolExecutionResult result = previousResults.get(i);
                prompt.append(String.format("\n[Action %d]\n", i + 1));
                prompt.append(String.format("Tool: %s\n", result.getToolName()));
                prompt.append("Result: ").append(summarizeResult(result)).append("\n");
            }
        }

        // 添加 MemoryContext（包含会话历史、语义检索等）
        if (memoryContext != null) {
            prompt.append("\nSession Context:\n");

            // Recent messages
            List<RecentItem> recent = memoryContext.getRecent();
            if (recent != null && !recent.isEmpty()) {
                prompt.append("Recent messages:\n");
                for (RecentItem msg : recent) {
                    prompt.append(String.format("- %s: %s\n", msg.getRole(), msg.getText()));
                }
                prompt.append("\n");
            }

            // Middle summary
            MiddleSummary middleSummary = memoryContext.getMiddleSummary();
            if (middleSummary != null && middleSummary.getBullets() != null && !middleSummary.getBullets().isEmpty()) {
                prompt.append("Previous conversation summary:\n");
                for (String bullet : middleSummary.getBullets()) {
                    if (bullet != null && !bullet.trim().isEmpty()) {
                        prompt.append("- ").append(bullet).append("\n");
                    }
                }
                prompt.append("\n");
            }

            // Semantic search results
            List<SemanticBullet> semantic = memoryContext.getSemantic();
            if (semantic != null && !semantic.isEmpty()) {
                prompt.append("Relevant information from past conversations:\n");
                for (SemanticBullet bullet : semantic) {
                    if (bullet.getText() != null && !bullet.getText().trim().isEmpty()) {
                        prompt.append(String.format("- %s\n", bullet.getText()));
                    }
                }
                prompt.append("\n");
            }
        }

        prompt.append("\n\nDECISION TIME:\n");
        prompt.append("Based on the above information, decide:\n\n");
        prompt.append("1. Is the user's query clear and complete?\n");
        prompt.append("   - If NO (missing critical info like location, date, etc.): \n");
        prompt.append("     Return JSON with {\"action\": \"ASK_USER\", \"reason\": \"what information you need\", \"question\": \"clarifying question to user (in Chinese)\"}\n\n");
        prompt.append("2. Is this a complex multi-step task requiring specialized processing?\n");
        prompt.append("   - If YES (research, data analysis, multi-step operations):\n");
        prompt.append("     Return JSON with {\"action\": \"SUB_AGENT\", \"subAgentName\": \"agent_name\", \"subAgentTask\": \"specific task description\", \"reason\": \"why delegating\"}\n");
        prompt.append("     Available SubAgents:\n");

        // Add available SubAgents to prompt
        if (subAgentRegistry != null && subAgentRegistry.getAllSpecs() != null) {
            for (com.abassistant.agent.SubAgentSpec spec : subAgentRegistry.getAllSpecs()) {
                prompt.append(String.format("     - %s: %s\n",
                    spec.getName(), spec.getDescription()));
            }
        }

        prompt.append("\n");
        prompt.append("3. Do you have ENOUGH information to answer the user's query?\n");
        prompt.append("   - If YES: Return JSON with {\"action\": \"DONE\", \"answer\": \"你的最终答案（中文）\"}\n");
        prompt.append("   - If NO: Return JSON with {\"action\": \"CONTINUE\", \"tool\": \"web_search\", ");
        prompt.append("\"toolArgs\": {\"query\": \"your search query\"}, \"reason\": \"为什么还需要更多信息\"}\n\n");
        prompt.append("Available tools:\n");
        prompt.append("- web_search: Search the web for information\n\n");
        prompt.append("Return ONLY valid JSON, no other text.");

        return prompt.toString();
    }

    private String summarizeResult(ToolExecutionResult result) {
        if (result.getResult() == null) {
            return "(no result)";
        }

        // Check for built-in summary
        Object summary = result.getResult().get("summary");
        if (summary != null) {
            return summary.toString();
        }

        // Fallback: truncate
        String resultStr = result.getResult().toString();
        if (resultStr.length() > 500) {
            return resultStr.substring(0, 500) + "...";
        }
        return resultStr;
    }

    private ToolCallDecision parseDecision(String response) {
        try {
            // Extract JSON from response
            String json = JsonExtractor.extractFirstJsonObject(response);
            if (json == null) {
                log.warn("Failed to extract JSON from LLM response: {}", response);
                return createErrorDecision("无法解析 LLM 响应");
            }

            ToolCallDecision decision = objectMapper.readValue(json, ToolCallDecision.class);

            // Validate
            if (decision.getAction() == null) {
                log.warn("Missing action in decision: {}", json);
                return createErrorDecision("LLM 决策缺少 action 字段");
            }

            // Validate SUB_AGENT action has required fields
            if (decision.getAction() == ToolCallDecision.ActionType.SUB_AGENT) {
                if (decision.getSubAgentName() == null || decision.getSubAgentName().trim().isEmpty()) {
                    log.warn("SUB_AGENT action missing subAgentName: {}", json);
                    return createErrorDecision("SUB_AGENT 决策缺少 subAgentName 字段");
                }
                if (decision.getSubAgentTask() == null || decision.getSubAgentTask().trim().isEmpty()) {
                    log.warn("SUB_AGENT action missing subAgentTask: {}", json);
                    return createErrorDecision("SUB_AGENT 决策缺少 subAgentTask 字段");
                }
            }

            return decision;

        } catch (Exception e) {
            log.error("Failed to parse decision from LLM response: {}", response, e);
            return createErrorDecision("解析 LLM 决策失败: " + e.getMessage());
        }
    }

    private ToolCallDecision createErrorDecision(String error) {
        ToolCallDecision fallback = new ToolCallDecision();
        fallback.setAction(ToolCallDecision.ActionType.DONE);
        fallback.setAnswer("抱歉，处理过程中出现错误：" + error);
        return fallback;
    }
}
