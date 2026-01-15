package com.abassistant.controller;

import com.abassistant.planner.Plan;
import com.abassistant.planner.PlannerService;
import com.abassistant.planner.model.ChatRequest;
import com.abassistant.planner.model.ChatResponse;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PlannerController {
  private final PlannerService plannerService;

  public PlannerController(PlannerService plannerService) {
    this.plannerService = plannerService;
  }

  @PostMapping("/planner/plan")
  public ChatResponse plan(@RequestBody ChatRequest request) {
    Plan plan = plannerService.plan(request.getMessage(), request.getContext(), request.getSessionId());
    ChatResponse response = new ChatResponse();
    response.setSessionId(request.getSessionId());
    response.setPlan(plan);
    return response;
  }
}
