package com.abassistant.tool;

import com.abassistant.config.ToolProperties;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ToolRegistry {
  private final ToolProperties properties;

  public ToolRegistry(ToolProperties properties) {
    this.properties = properties;
  }

  public List<String> getAvailableToolNames() {
    if (properties.getTools() == null) {
      return Collections.emptyList();
    }
    List<String> names = new ArrayList<String>();
    for (ToolSpec spec : properties.getTools()) {
      if (spec != null && spec.getName() != null && !spec.getName().trim().isEmpty()) {
        names.add(spec.getName().trim());
      }
    }
    return names;
  }

  public String formatAvailableTools() {
    List<String> names = getAvailableToolNames();
    if (names.isEmpty()) {
      return "(none)";
    }
    StringBuilder sb = new StringBuilder();
    for (ToolSpec tool : properties.getTools()) {
      if (tool == null || tool.getName() == null || tool.getName().trim().isEmpty()) {
        continue;
      }
      sb.append("- ").append(tool.getName().trim());
      if (tool.getDescription() != null && !tool.getDescription().trim().isEmpty()) {
        sb.append(": ").append(tool.getDescription().trim());
      }
      sb.append("\n");
    }
    return sb.toString().trim();
  }

  public String formatToolSchemasJson() {
    if (properties.getTools() == null) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    for (ToolSpec tool : properties.getTools()) {
      if (tool == null || tool.getSchemaJson() == null || tool.getSchemaJson().trim().isEmpty()) {
        continue;
      }
      sb.append(tool.getName()).append(": ").append(tool.getSchemaJson().trim()).append("\n");
    }
    return sb.toString().trim();
  }
}
