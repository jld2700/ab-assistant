package com.abassistant.demo.temporal;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Simple Greeting Workflow Demo.
 *
 * Demonstrates:
 * - @WorkflowMethod: workflow entry point
 * - @SignalMethod: send signals to running workflow
 */
@WorkflowInterface
public interface GreetingWorkflow {

  /**
   * Workflow entry point - called when workflow starts.
   * Returns the final greeting result.
   */
  @WorkflowMethod
  String greet(String name);

  /**
   * Signal method - can be called while workflow is running.
   * Updates the greeting style.
   */
  @SignalMethod
  void setGreetingStyle(String style);

  /**
   * Signal method - adds a nickname to use in greeting.
   */
  @SignalMethod
  void addNickname(String nickname);
}
