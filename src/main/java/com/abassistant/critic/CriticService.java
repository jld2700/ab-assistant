package com.abassistant.critic;

import com.abassistant.executor.Confidence;
import com.abassistant.llm.LlmService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluation Service - 统一的评估服务，整合了置信度评估和深度审查功能。
 *
 * <p>Based on SOTA research in 2024-2025:
 * <ul>
 *   <li>PACE: Actor-Critic Editing (ACL 2024)</li>
 *   <li>COPPER: Reflective Multi-Agent Collaboration (NeurIPS 2024)</li>
 *   <li>Multi-Agent Debate for LLM Judges (OpenReview 2024)</li>
 * </ul>
 *
 * <p>Key Principles:
 * <ul>
 *   <li>Structured critique with clear evaluation rubrics</li>
 *   <li>Self-reflection capabilities through metacognitive prompting</li>
 *   <li>Chain-of-thought reasoning for critiques</li>
 *   <li>Iterative refinement through actor-critic loops</li>
 * </ul>
 *
 * <p>支持两种评估模式：
 * <ul>
 *   <li><b>QUICK (快速)</b>: 返回包含分数和原因的 Confidence</li>
 *   <li><b>DEEP (深度)</b>: 返回包含完整信息的 Confidence（包括问题、改进内容、建议）</li>
 * </ul>
 *
 * @see <a href="https://aclanthology.org/2024.findings-acl.436.pdf">PACE: Improving Prompt with Actor-Critic Editing</a>
 * @see <a href="https://proceedings.neurips.cc/paper_files/paper/2024/file/fa54b0edce5eef0bb07654e8ee800cb4-Paper-Conference.pdf">COPPER: Reflective Multi-Agent Collaboration</a>
 * @see <a href="https://openreview.net/forum?id=Vusd1Hw2D9">Multi-Agent Debate Strategies</a>
 */
@Service
public class CriticService {
    private static final Logger log = LoggerFactory.getLogger(CriticService.class);

    private final LlmService llmService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // Evaluation configuration
    private static final double DEFAULT_IMPROVEMENT_THRESHOLD = 0.3;
    private static final int MAX_REFINEMENT_ROUNDS = 2;

    public CriticService(LlmService llmService) {
        this.llmService = llmService;
    }

    /**
     * Generic evaluation method - 适用于所有场景
     *
     * <p>Follows the Actor-Critic pattern where:
     * <ol>
     *   <li>Actor generates the original content</li>
     *   <li>Critic evaluates and provides structured feedback</li>
     *   <li>System refines based on critique</li>
     * </ol>
     *
     * @param dimension The evaluation dimension (e.g., "plan_generation", "llm_answer")
     * @param originalContent The original content to evaluate
     * @param context Additional context for the evaluation (user query, task description, etc.)
     * @return Confidence with structured feedback and optional improved content
     */
    public Confidence evaluate(String dimension, String originalContent, Map<String, Object> context) {
        EvaluationConfigInternal config = getConfigForDimension(dimension);
        String prompt = buildEvaluationPrompt(dimension, originalContent, context, config);

        String response = llmService.chatCompletions(
            config.systemPrompt,
            prompt,
            "evaluate." + dimension
        );

        return parseEvaluationResponse(response, dimension, originalContent, config);
    }

    /**
     * Convenience method for evaluating a Plan (deep evaluation)
     */
    public Confidence evaluatePlan(String userQuery, String planJson) {
        Map<String, Object> context = new HashMap<>();
        context.put("userQuery", userQuery);
        context.put("evaluationMode", "comprehensive");
        return evaluate(Confidence.DIMENSION_PLAN_GENERATION, planJson, context);
    }

    /**
     * Convenience method for evaluating an LLM Answer (deep evaluation)
     */
    public Confidence evaluateAnswer(String userQuery, String answer, String context) {
        Map<String, Object> ctx = new HashMap<>();
        ctx.put("userQuery", userQuery);
        ctx.put("additionalContext", context);
        return evaluate(Confidence.DIMENSION_LLM_ANSWER, answer, ctx);
    }

    /**
     * Convenience method for evaluating a SubAgent result (deep evaluation)
     */
    public Confidence evaluateSubAgentResult(String task, String result) {
        Map<String, Object> context = new HashMap<>();
        context.put("task", task);
        return evaluate(Confidence.DIMENSION_SUB_AGENT_EXECUTION, result, context);
    }

    /**
     * Convenience method for evaluating web search results (quick evaluation)
     */
    public Confidence evaluateSearchResults(String query, String resultsJson, int resultCount) {
        Map<String, Object> context = new HashMap<>();
        context.put("query", query);
        context.put("resultCount", resultCount);
        context.put("evaluationMode", "quick");
        return evaluate(Confidence.DIMENSION_TOOL_EXECUTION, resultsJson, context);
    }

    // ==================== Configuration ====================

    private EvaluationConfigInternal getConfigForDimension(String dimension) {
        if (Confidence.DIMENSION_PLAN_GENERATION.equals(dimension)) {
            return new EvaluationConfigInternal(
                PLAN_CRITIC_SYSTEM_PROMPT,
                PLAN_EVALUATION_CRITERIA,
                "improvedPlan",
                "comprehensive"
            );
        } else if (Confidence.DIMENSION_LLM_ANSWER.equals(dimension)) {
            return new EvaluationConfigInternal(
                ANSWER_CRITIC_SYSTEM_PROMPT,
                ANSWER_EVALUATION_CRITERIA,
                "improvedAnswer",
                "quality-focused"
            );
        } else if (Confidence.DIMENSION_SUB_AGENT_EXECUTION.equals(dimension)) {
            return new EvaluationConfigInternal(
                SUB_AGENT_CRITIC_SYSTEM_PROMPT,
                SUB_AGENT_EVALUATION_CRITERIA,
                "improvedResult",
                "execution-focused"
            );
        } else if (Confidence.DIMENSION_TOOL_EXECUTION.equals(dimension)) {
            return new EvaluationConfigInternal(
                TOOL_EXECUTION_CRITIC_SYSTEM_PROMPT,
                TOOL_EXECUTION_EVALUATION_CRITERIA,
                "improvedQuery",
                "quick"
            );
        } else {
            return new EvaluationConfigInternal(
                GENERIC_CRITIC_SYSTEM_PROMPT,
                GENERIC_EVALUATION_CRITERIA,
                "improvedContent",
                "standard"
            );
        }
    }

    private static class EvaluationConfigInternal {
        final String systemPrompt;
        final List<String> evaluationCriteria;
        final String improvedContentFieldName;
        final String evaluationMode;

        EvaluationConfigInternal(String systemPrompt, List<String> evaluationCriteria,
                                 String improvedContentFieldName, String evaluationMode) {
            this.systemPrompt = systemPrompt;
            this.evaluationCriteria = evaluationCriteria;
            this.improvedContentFieldName = improvedContentFieldName;
            this.evaluationMode = evaluationMode;
        }
    }

    // ==================== Prompt Building ====================

    /**
     * Build comprehensive evaluation prompt following SOTA practices
     *
     * <p>Incorporates techniques from:
     * <ul>
     *   <li>Chain-of-Thought reasoning for structured evaluation</li>
     *   <li>Self-reflection through metacognitive questioning</li>
     *   <li>Multi-perspective evaluation</li>
     * </ul>
     */
    private String buildEvaluationPrompt(String dimension, String originalContent,
                                         Map<String, Object> context, EvaluationConfigInternal config) {
        StringBuilder prompt = new StringBuilder();

        // 1. Role and Task Definition
        prompt.append("## Task\n\n");
        prompt.append("You are an expert critic specializing in ");
        prompt.append(getRoleDescription(dimension)).append(".\n\n");
        prompt.append("Your task is to evaluate the provided content using structured reasoning ");
        prompt.append("and provide actionable feedback for improvement.\n\n");

        // 2. Context Setup
        prompt.append("## Context\n\n");
        appendContext(prompt, context, dimension);
        prompt.append("\n");

        // 3. Content to Critique
        prompt.append("## Content to Evaluate\n\n");
        prompt.append("```\n").append(originalContent).append("\n```\n\n");

        // 4. Evaluation Framework
        prompt.append("## Evaluation Framework\n\n");
        prompt.append("Evaluate the content using the following criteria (score each 1-5):\n\n");
        for (int i = 0; i < config.evaluationCriteria.size(); i++) {
            prompt.append(i + 1).append(". **").append(config.evaluationCriteria.get(i)).append("**\n");
        }
        prompt.append("\n");

        // 5. Chain-of-Thought Instructions
        prompt.append("## Evaluation Process\n\n");
        prompt.append("Follow this structured reasoning process:\n\n");
        prompt.append("1. **Initial Assessment**: Review the content holistically\n");
        prompt.append("2. **Criteria Evaluation**: Score each criterion (1-5) with specific reasoning\n");
        prompt.append("3. **Issue Identification**: List specific problems found\n");
        prompt.append("4. **Improvement Strategy**: Determine what changes would be most impactful\n");
        prompt.append("5. **Refinement**: Generate an improved version addressing identified issues\n\n");

        // 6. Output Format
        prompt.append("## Required Output Format\n\n");
        prompt.append("Return a JSON object with the following structure:\n\n");
        prompt.append("```json\n");
        prompt.append("{\n");
        prompt.append("  \"reasoning\": \"Your step-by-step evaluation reasoning\",\n");
        prompt.append("  \"criteriaScores\": {\n");
        prompt.append("    \"criterion_1\": 4,\n");
        prompt.append("    \"criterion_2\": 3,\n");
        prompt.append("    ...\n");
        prompt.append("  },\n");
        prompt.append("  \"overallScore\": 3.5,\n");
        prompt.append("  \"critique\": \"Specific feedback on strengths and weaknesses\",\n");
        prompt.append("  \"issues\": [\"issue1\", \"issue2\", ...],\n");
        prompt.append("  \"").append(config.improvedContentFieldName).append("\": \"Improved version of the content\",\n");
        prompt.append("  \"suggestedActions\": [\"action1\", \"action2\", ...],\n");
        prompt.append("  \"needsImprovement\": true,\n");
        prompt.append("  \"improvementScore\": 0.4\n");
        prompt.append("}\n");
        prompt.append("```\n\n");

        // 7. Scoring Guidelines
        prompt.append("## Scoring Guidelines\n\n");
        prompt.append("**overallScore**: Average of all criteria scores (1-5)\n");
        prompt.append("- 5: Excellent - exceeds expectations\n");
        prompt.append("- 4: Good - meets expectations well\n");
        prompt.append("- 3: Satisfactory - meets basic expectations\n");
        prompt.append("- 2: Needs Improvement - has significant issues\n");
        prompt.append("- 1: Poor - requires major revision\n\n");

        prompt.append("**improvementScore**: Estimated improvement of your refined version (0.0-1.0)\n");
        prompt.append("- 0.9-1.0: Transformational improvement\n");
        prompt.append("- 0.6-0.9: Significant improvement\n");
        prompt.append("- 0.3-0.6: Moderate improvement\n");
        prompt.append("- 0.1-0.3: Minor improvement\n");
        prompt.append("- 0.0-0.1: Negligible improvement\n\n");

        prompt.append("**needsImprovement**: true if overallScore < 4.0\n\n");

        // 8. Quality Requirements
        prompt.append("## Quality Requirements\n\n");
        prompt.append("- Be specific and actionable in your feedback\n");
        prompt.append("- Provide concrete examples of issues found\n");
        prompt.append("- Ensure improvements address all identified issues\n");
        prompt.append("- Maintain the original intent while enhancing quality\n");
        prompt.append("- Use clear, professional language\n\n");

        return prompt.toString();
    }

    private void appendContext(StringBuilder prompt, Map<String, Object> context, String dimension) {
        if (context == null || context.isEmpty()) {
            return;
        }

        if (Confidence.DIMENSION_PLAN_GENERATION.equals(dimension)) {
            String userQuery = (String) context.get("userQuery");
            if (userQuery != null) {
                prompt.append("**User Query**: ").append(userQuery).append("\n\n");
            }
        } else if (Confidence.DIMENSION_LLM_ANSWER.equals(dimension)) {
            String userQuery = (String) context.get("userQuery");
            if (userQuery != null) {
                prompt.append("**User Query**: ").append(userQuery).append("\n\n");
            }
            String additionalContext = (String) context.get("additionalContext");
            if (additionalContext != null && !additionalContext.isEmpty()) {
                prompt.append("**Additional Context**:\n").append(additionalContext).append("\n\n");
            }
        } else if (Confidence.DIMENSION_SUB_AGENT_EXECUTION.equals(dimension)) {
            String task = (String) context.get("task");
            if (task != null) {
                prompt.append("**Task**: ").append(task).append("\n\n");
            }
        } else if (Confidence.DIMENSION_TOOL_EXECUTION.equals(dimension)) {
            String query = (String) context.get("query");
            if (query != null) {
                prompt.append("**Search Query**: ").append(query).append("\n\n");
            }
            Integer resultCount = (Integer) context.get("resultCount");
            if (resultCount != null) {
                prompt.append("**Result Count**: ").append(resultCount).append("\n\n");
            }
        }
    }

    private String getRoleDescription(String dimension) {
        if (Confidence.DIMENSION_PLAN_GENERATION.equals(dimension)) {
            return "evaluating execution plans and task decompositions";
        } else if (Confidence.DIMENSION_LLM_ANSWER.equals(dimension)) {
            return "assessing response quality, accuracy, and completeness";
        } else if (Confidence.DIMENSION_SUB_AGENT_EXECUTION.equals(dimension)) {
            return "reviewing agent execution results and outputs";
        } else if (Confidence.DIMENSION_TOOL_EXECUTION.equals(dimension)) {
            return "evaluating tool execution results and search quality";
        } else {
            return "content quality evaluation";
        }
    }

    // ==================== Response Parsing ====================

    private Confidence parseEvaluationResponse(String response, String dimension,
                                               String originalContent, EvaluationConfigInternal config) {
        if (response == null || response.trim().isEmpty()) {
            return Confidence.low(dimension, "LLM returned empty response");
        }

        try {
            String json = extractJson(response);
            if (json == null) {
                return Confidence.low(dimension, "Could not extract JSON from response");
            }

            JsonNode root = objectMapper.readTree(json);

            // Parse critique (as reason)
            String critique = root.path("critique").asText("");
            String reason = critique.isEmpty() ? root.path("reasoning").asText("No detailed evaluation provided") : critique;

            // Parse reasoning (optional field)
            String reasoning = root.path("reasoning").asText("");

            // Parse criteria scores (optional field) - convert to factors
            List<String> factors = new ArrayList<>();
            JsonNode criteriaScores = root.path("criteriaScores");
            if (criteriaScores.isObject()) {
                factors.add("Criteria scores: " + criteriaScores.toString());
            }

            // Parse overall score and convert to confidence score (0-1)
            double overallScore = root.path("overallScore").asDouble(0.0);
            double confidenceScore = overallScore / 5.0;  // Convert 1-5 scale to 0-1

            // Parse issues
            List<String> issues = new ArrayList<>();
            JsonNode issuesNode = root.path("issues");
            if (issuesNode.isArray()) {
                for (JsonNode issue : issuesNode) {
                    issues.add(issue.asText());
                }
            }

            // Parse improved content
            String improvedContent = root.path(config.improvedContentFieldName).asText(originalContent);

            // Parse suggested actions
            List<String> suggestedActions = new ArrayList<>();
            JsonNode actionsNode = root.path("suggestedActions");
            if (actionsNode.isArray()) {
                for (JsonNode action : actionsNode) {
                    suggestedActions.add(action.asText());
                }
            }

            // Parse needsImprovement
            boolean needsImprovement = root.path("needsImprovement").asBoolean(overallScore < 4.0);

            // Parse improvementScore
            double improvementScore = root.path("improvementScore").asDouble(0.0);

            // Build Confidence result
            Confidence.Builder builder = Confidence.builder()
                .score(confidenceScore)
                .dimension(dimension)
                .reason(reason)
                .factors(factors)
                .method(Confidence.EvaluationMethod.LLM_SELF_EVALUATION)
                .originalContent(originalContent)
                .critique(critique)
                .issues(issues)
                .improvedContent(improvedContent)
                .suggestedActions(suggestedActions)
                .improvementScore(improvementScore)
                .needsImprovement(needsImprovement);

            // Add metadata
            if (!reasoning.isEmpty()) {
                builder.addMetadata("reasoning", reasoning);
            }
            if (overallScore > 0) {
                builder.addMetadata("overallScore", overallScore);
            }

            return builder.build();

        } catch (Exception e) {
            log.warn("Failed to parse evaluation response: {}", e.getMessage());
            return Confidence.builder()
                .score(0.0)
                .dimension(dimension)
                .reason("Parse failure: " + e.getMessage())
                .method(Confidence.EvaluationMethod.LLM_SELF_EVALUATION)
                .originalContent(originalContent)
                .build();
        }
    }

    private String extractJson(String response) {
        int start = response.indexOf('{');
        int end = response.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return response.substring(start, end + 1);
        }
        return null;
    }

    // ==================== System Prompts (SOTA Inspired) ====================

    /**
     * Plan Critic System Prompt
     *
     * <p>Based on research showing that structured evaluation frameworks
     * significantly improve plan quality (NeurIPS 2024, ACL 2024)
     */
    private static final String PLAN_CRITIC_SYSTEM_PROMPT =
        "You are an expert Plan Evaluator with deep expertise in task decomposition, " +
        "algorithm design, and execution planning. " +
        "Your role is to critically assess execution plans using structured reasoning " +
        "and provide specific, actionable feedback. " +
        "Follow evaluation best practices: be thorough, fair, and constructive. " +
        "Return ONLY valid JSON, no additional text.";

    /**
     * Answer Critic System Prompt
     *
     * <p>Incorporates self-reflection techniques from COPPER (NeurIPS 2024)
     * to encourage metacognitive evaluation
     */
    private static final String ANSWER_CRITIC_SYSTEM_PROMPT =
        "You are an expert Response Evaluator specializing in content quality assessment. " +
        "Apply critical thinking skills to evaluate accuracy, completeness, and clarity. " +
        "Use self-reflection to ensure fair and comprehensive evaluation. " +
        "Focus on providing constructive feedback that enhances response quality. " +
        "Return ONLY valid JSON, no additional text.";

    /**
     * SubAgent Critic System Prompt
     *
     * <p>Designed for multi-agent collaboration scenarios where
     * evaluating agent execution requires understanding of task specifications
     */
    private static final String SUB_AGENT_CRITIC_SYSTEM_PROMPT =
        "You are an expert Agent Execution Evaluator. " +
        "Assess agent performance against task specifications, evaluate output quality, " +
        "and identify execution gaps. " +
        "Apply structured evaluation methods used in multi-agent systems research. " +
        "Return ONLY valid JSON, no additional text.";

    /**
     * Generic Critic System Prompt
     */
    private static final String GENERIC_CRITIC_SYSTEM_PROMPT =
        "You are an expert Content Evaluator. " +
        "Use structured reasoning to provide comprehensive, actionable feedback. " +
        "Return ONLY valid JSON, no additional text.";

    // ==================== Evaluation Criteria ====================

    private static final List<String> PLAN_EVALUATION_CRITERIA = new ArrayList<String>() {{
        add("Completeness: Does the plan fully address the user's requirements?");
        add("Logical Flow: Are steps in a sensible order with clear dependencies?");
        add("Feasibility: Can each step be executed with available tools?");
        add("Tool Selection: Are the chosen tools appropriate for each step?");
        add("Efficiency: Are there redundant or unnecessary steps?");
        add("Robustness: Does the plan handle potential errors or edge cases?");
        add("Clarity: Is the plan unambiguous and easy to understand?");
    }};

    private static final List<String> ANSWER_EVALUATION_CRITERIA = new ArrayList<String>() {{
        add("Accuracy: Is the information factually correct?");
        add("Completeness: Does it fully answer the user's question?");
        add("Clarity: Is the explanation clear and well-structured?");
        add("Relevance: Is all information directly relevant to the query?");
        add("Utility: Does the answer provide actionable insights?");
        add("Conciseness: Is the information presented efficiently without unnecessary verbosity?");
    }};

    private static final List<String> SUB_AGENT_EVALUATION_CRITERIA = new ArrayList<String>() {{
        add("Task Completion: Was the specified task fully completed?");
        add("Output Quality: Is the output accurate and well-formatted?");
        add("Information Value: Does the result provide useful information?");
        add("Error Handling: Were errors handled appropriately?");
        add("Efficiency: Was the task completed in a reasonable number of steps?");
    }};

    private static final List<String> GENERIC_EVALUATION_CRITERIA = new ArrayList<String>() {{
        add("Quality: Is the content high-quality and error-free?");
        add("Relevance: Does it address the intended purpose?");
        add("Clarity: Is it easy to understand?");
        add("Completeness: Is all necessary information present?");
    }};

    // Tool Execution Evaluation Criteria (for search results, API calls, etc.)
    private static final String TOOL_EXECUTION_CRITIC_SYSTEM_PROMPT =
        "You are an expert Tool Execution Evaluator specializing in assessing search results and API responses. " +
        "Evaluate the quality, relevance, and completeness of tool execution results. " +
        "Focus on determining if the results adequately address the user's information needs. " +
        "Return ONLY valid JSON, no additional text.";

    private static final List<String> TOOL_EXECUTION_EVALUATION_CRITERIA = new ArrayList<String>() {{
        add("Relevance: Are the search results highly relevant to the query?");
        add("Completeness: Do the results provide sufficient information to answer the query?");
        add("Quality: Are the sources credible and the content accurate?");
        add("Freshness: Is the information current and up-to-date?");
        add("Diversity: Do the results offer multiple perspectives or sources?");
    }};
}
