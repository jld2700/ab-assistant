package com.abassistant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.abassistant.llm.LlmService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ChatControllerTests {
  @Autowired private MockMvc mockMvc;

  @MockBean private LlmService llmService;

  @Test
  void chatReturnsPlan() throws Exception {
    Mockito.when(llmService.isEnabled()).thenReturn(true);
    Mockito.when(llmService.chatCompletions(Mockito.anyString(), Mockito.anyString(), Mockito.anyString()))
        .thenReturn(
            "{"
                + "\"id\":\"plan_test_1\","
                + "\"goal\":\"g\","
                + "\"complexityScore\":0.7,"
                + "\"confidence\":0.55,"
                + "\"cognitiveStrategy\":\"MULTI_STEP\","
                + "\"executionStrategy\":\"LINEAR\","
                + "\"assumptions\":[],"
                + "\"steps\":["
                + "{\"stepId\":\"s1\",\"title\":\"clarify\",\"type\":\"ASK_USER\",\"dependsOn\":[]},"
                + "{\"stepId\":\"s2\",\"title\":\"generate\",\"type\":\"GENERATE\",\"dependsOn\":[\"s1\"]}"
                + "],"
                + "\"stopCondition\":\"done\""
                + "}");

    mockMvc
        .perform(
            post("/planner/plan")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{"
                        + "\"sessionId\":\"demo\","
                        + "\"message\":\"如何排查接口延迟升高？\","
                        + "\"context\":{},"
                        + "\"metadata\":{}"
                        + "}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessionId").value("demo"))
        .andExpect(jsonPath("$.plan.id").isNotEmpty())
        .andExpect(jsonPath("$.plan.goal").isNotEmpty())
        .andExpect(jsonPath("$.plan.cognitiveStrategy").value("MULTI_STEP"))
        .andExpect(jsonPath("$.plan.steps[0].type").value("ASK_USER"));
  }

  @Test
  void chatSingleActionUsesTool() throws Exception {
    Mockito.when(llmService.isEnabled()).thenReturn(true);
    Mockito.when(llmService.chatCompletions(Mockito.anyString(), Mockito.anyString(), Mockito.anyString()))
        .thenReturn(
            "{"
                + "\"id\":\"plan_test_2\","
                + "\"goal\":\"g\","
                + "\"complexityScore\":0.6,"
                + "\"confidence\":0.6,"
                + "\"cognitiveStrategy\":\"SINGLE_ACTION\","
                + "\"executionStrategy\":\"LINEAR\","
                + "\"assumptions\":[],"
                + "\"steps\":["
                + "{\"stepId\":\"s1\",\"title\":\"kb\",\"type\":\"TOOL\",\"toolName\":\"kb_search\",\"toolArgs\":{\"query\":\"x\",\"topK\":5},\"dependsOn\":[]},"
                + "{\"stepId\":\"s2\",\"title\":\"gen\",\"type\":\"GENERATE\",\"dependsOn\":[\"s1\"]}"
                + "],"
                + "\"stopCondition\":\"done\""
                + "}");

    mockMvc
        .perform(
            post("/planner/plan")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{"
                        + "\"sessionId\":\"demo\","
                        + "\"message\":\"搜索一下 Spring Boot 2.7 的启动方式\","
                        + "\"context\":{},"
                        + "\"metadata\":{}"
                        + "}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.plan.cognitiveStrategy").value("SINGLE_ACTION"))
        .andExpect(jsonPath("$.plan.steps[0].type").value("TOOL"))
        .andExpect(jsonPath("$.plan.steps[1].type").value("GENERATE"));
  }
}
