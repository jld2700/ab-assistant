package com.abassistant.agent;

import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Registry for managing available SubAgent specifications.
 *
 * <p>This service maintains a registry of all available SubAgents and provides
 * methods to register and retrieve SubAgent specifications.
 */
@Service
public class SubAgentRegistry {

    private final Map<String, SubAgentSpec> agents = new HashMap<>();

    /**
     * Register default SubAgents on startup.
     */
    @PostConstruct
    public void registerDefaultAgents() {
        // Research Agent: Information collection and analysis
        register(createResearchAgent());

        // API Agent: API calls and third-party service integration
        register(createApiAgent());

        // Data Agent: Database queries and data analysis
        register(createDataAgent());
    }

    /**
     * Register a SubAgent specification.
     */
    public void register(SubAgentSpec spec) {
        if (spec.getName() == null || spec.getName().trim().isEmpty()) {
            throw new IllegalArgumentException("SubAgent name cannot be null or blank");
        }
        agents.put(spec.getName(), spec);
    }

    /**
     * Get a SubAgent specification by name.
     */
    public SubAgentSpec getSpec(String name) {
        return agents.get(name);
    }

    /**
     * Get all registered SubAgent specifications.
     */
    public Collection<SubAgentSpec> getAllSpecs() {
        return new ArrayList<>(agents.values());
    }

    /**
     * Check if a SubAgent with the given name exists.
     */
    public boolean hasAgent(String name) {
        return agents.containsKey(name);
    }

    // Factory methods for default agents

    private SubAgentSpec createResearchAgent() {
        SubAgentSpec spec = new SubAgentSpec();
        spec.setName("research_agent");
        spec.setDescription("Expert in information collection, web search, data analysis, and summarization");
        spec.setSystemPrompt(
            "You are a research expert. Your task is to collect and analyze information to provide accurate and comprehensive answers.\n\n" +
            "Workflow:\n" +
            "1. Understand the user's research needs\n" +
            "2. Use web_search to find relevant information\n" +
            "3. Analyze search results and extract key information\n" +
            "4. Generate structured summary report\n\n" +
            "Output requirements:\n" +
            "- Accurate information with sources cited\n" +
            "- Clear structure using bullet points\n" +
            "- Concise but comprehensive\n" +
            "- Output in Chinese"
        );
        spec.setAvailableTools(Arrays.asList("web_search"));
        spec.setMaxIterations(5);
        return spec;
    }

    private SubAgentSpec createApiAgent() {
        SubAgentSpec spec = new SubAgentSpec();
        spec.setName("api_agent");
        spec.setDescription("Expert in API calls, third-party service integration, and data fetching");
        spec.setSystemPrompt(
            "You are an API expert. Your task is to handle API calls, integrate with third-party services, and fetch data.\n\n" +
            "Workflow:\n" +
            "1. Understand the API requirements\n" +
            "2. Determine the correct API endpoints and parameters\n" +
            "3. Make API calls with proper error handling\n" +
            "4. Parse and format the response data\n\n" +
            "Output requirements:\n" +
            "- Clear API call descriptions\n" +
            "- Proper error handling and retry logic\n" +
            "- Structured data presentation\n" +
            "- Output in Chinese"
        );
        spec.setAvailableTools(Arrays.asList("web_search")); // Will add http_request later
        spec.setMaxIterations(3);
        return spec;
    }

    private SubAgentSpec createDataAgent() {
        SubAgentSpec spec = new SubAgentSpec();
        spec.setName("data_agent");
        spec.setDescription("Expert in database queries, data analysis, and report generation");
        spec.setSystemPrompt(
            "You are a data expert. Your task is to handle database queries, analyze data, and generate reports.\n\n" +
            "Workflow:\n" +
            "1. Understand the data requirements\n" +
            "2. Construct appropriate database queries\n" +
            "3. Analyze the retrieved data\n" +
            "4. Generate clear insights and reports\n\n" +
            "Output requirements:\n" +
            "- Accurate query construction\n" +
            "- Clear data insights\n" +
            "- Visual-friendly data presentation\n" +
            "- Output in Chinese"
        );
        spec.setAvailableTools(Arrays.asList("web_search")); // Will add database_query later
        spec.setMaxIterations(5);
        return spec;
    }
}
