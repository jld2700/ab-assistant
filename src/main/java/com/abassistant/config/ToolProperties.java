package com.abassistant.config;

import com.abassistant.tool.ToolSpec;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "tools")
public class ToolProperties {
  private List<ToolSpec> tools = new ArrayList<ToolSpec>();

  public ToolProperties() {
    ToolSpec kb = new ToolSpec();
    kb.setName("kb_search");
    kb.setDescription("Search in knowledge base");
    tools.add(kb);

    ToolSpec web = new ToolSpec();
    web.setName("web_search");
    web.setDescription("Search on the public web");
    web.setSchemaJson(
        "{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\"},\"topK\":{\"type\":\"integer\"}},\"required\":[\"query\"]}");
    tools.add(web);
  }

  public List<ToolSpec> getTools() {
    return tools;
  }

  public void setTools(List<ToolSpec> tools) {
    this.tools = tools;
  }
}
