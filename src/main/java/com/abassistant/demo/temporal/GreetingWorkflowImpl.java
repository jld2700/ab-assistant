package com.abassistant.demo.temporal;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.temporal.workflow.Workflow;

/**
 * Greeting Workflow Implementation.
 *
 * Workflow state:
 * - name: the person's name
 * - greetingStyle: formal or casual
 * - nicknames: list of nicknames to choose from
 */
public class GreetingWorkflowImpl implements GreetingWorkflow {

  private static final Logger log = LoggerFactory.getLogger(GreetingWorkflowImpl.class);

  // Workflow state - these are durable and survive failures
  private String name;
  private String greetingStyle = "formal"; // default
  private final List<String> nicknames = new ArrayList<>();

  @Override
  public String greet(String name) {
    this.name = name;
    log.info("Workflow started for: {}", name);

    // Simulate waiting for signals
    // Workflow will wait here for 10 seconds, allowing signals to be sent
    Workflow.await(Duration.ofSeconds(10), () -> !nicknames.isEmpty() || !"formal".equals(greetingStyle));

    // Build greeting based on state
    String greeting = buildGreeting();
    log.info("Workflow completed with greeting: {}", greeting);

    return greeting;
  }

  @Override
  public void setGreetingStyle(String style) {
    log.info("Signal received: setGreetingStyle={}", style);
    this.greetingStyle = style;
  }

  @Override
  public void addNickname(String nickname) {
    log.info("Signal received: addNickname={}", nickname);
    this.nicknames.add(nickname);
  }

  private String buildGreeting() {
    StringBuilder result = new StringBuilder();

    // Choose greeting based on style
    if ("casual".equals(greetingStyle)) {
      result.append("Hey ");
    } else {
      result.append("Good day, ");
    }

    // Use nickname if available, otherwise use name
    if (!nicknames.isEmpty()) {
      result.append(nicknames.get(0));
    } else {
      result.append(name);
    }

    result.append("!");

    return result.toString();
  }
}
