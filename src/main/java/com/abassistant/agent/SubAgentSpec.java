package com.abassistant.agent;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.ArrayList;
import java.util.List;

/**
 * SubAgent specification defining a specialized agent that can be delegated tasks.
 *
 * <p>SubAgents are autonomous agents with their own planning and execution capabilities,
 * specialized for specific domains or types of tasks.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SubAgentSpec {

    /**
     * Unique name/identifier for this SubAgent (e.g., "research_agent", "api_agent")
     */
    private String name;

    /**
     * Human-readable description of what this SubAgent does
     */
    private String description;

    /**
     * System prompt that defines the SubAgent's behavior and expertise
     */
    private String systemPrompt;

    /**
     * List of tools this SubAgent is allowed to use (e.g., ["web_search", "kb_search"])
     * Empty list means no restrictions
     */
    private List<String> availableTools = new ArrayList<>();

    /**
     * Maximum number of iterations/steps this SubAgent can execute
     * Used for cost and complexity control
     */
    private int maxIterations = 5;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getSystemPrompt() {
        return systemPrompt;
    }

    public void setSystemPrompt(String systemPrompt) {
        this.systemPrompt = systemPrompt;
    }

    public List<String> getAvailableTools() {
        return availableTools;
    }

    public void setAvailableTools(List<String> availableTools) {
        this.availableTools = availableTools;
    }

    public int getMaxIterations() {
        return maxIterations;
    }

    public void setMaxIterations(int maxIterations) {
        this.maxIterations = maxIterations;
    }
}
