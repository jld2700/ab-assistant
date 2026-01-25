package com.abassistant.demo.temporal;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Temporal Demo - Shows how to:
 *
 * 1. Start a Temporal Worker (listens for tasks)
 * 2. Start a Workflow (runs business logic)
 * 3. Send Signals to running Workflow
 * 4. Get Workflow Results
 *
 * Prerequisites:
 * - Temporal Server running on localhost:7233
 *   Start with: temporal server start-dev
 */
public class TemporalDemo {

  private static final Logger log = LoggerFactory.getLogger(TemporalDemo.class);

  // Task queue name - workers listen to this queue
  private static final String TASK_QUEUE = "GREETING_TASK_QUEUE";

  public static void main(String[] args) throws Exception {
    log.info("=== Temporal Demo Starting ===");

    // Connect to Temporal Server
    WorkflowServiceStubs service = WorkflowServiceStubs.newServiceStubs(
        WorkflowServiceStubsOptions.newBuilder().setTarget("localhost:7233").build()
    );
    WorkflowClient client = WorkflowClient.newInstance(service);

    // Start a Worker (registers workflow and activity implementations)
    startWorker(client);

    // Run demo scenarios
    runDemo1_BasicWorkflow(client);
    runDemo2_WithSignals(client);

    // Shutdown
    log.info("=== Demo Complete ===");
    System.exit(0);
  }

  /**
   * Start a Worker that listens for workflow tasks.
   *
   * The worker:
   * 1. Polls the task queue for work
   * 2. Executes workflow/activity code
   * 3. Reports results back to Temporal
   */
  private static void startWorker(WorkflowClient client) {
    WorkerFactory factory = WorkerFactory.newInstance(client);
    Worker worker = factory.newWorker(TASK_QUEUE);

    // Register Workflow implementation
    worker.registerWorkflowImplementationTypes(GreetingWorkflowImpl.class);

    // Register Activity implementation
    worker.registerActivitiesImplementations(new GreetingActivitiesImpl());

    // Start polling for tasks
    factory.start();
    log.info("Worker started, listening to task queue: {}", TASK_QUEUE);
  }

  /**
   * Demo 1: Basic Workflow - Start and wait for result.
   */
  private static void runDemo1_BasicWorkflow(WorkflowClient client) {
    log.info("\n--- Demo 1: Basic Workflow ---");

    // Create workflow stub
    WorkflowOptions options = WorkflowOptions.newBuilder()
        .setTaskQueue(TASK_QUEUE)
        .setWorkflowId("demo-greeting-1")
        .build();

    GreetingWorkflow workflow = client.newWorkflowStub(GreetingWorkflow.class, options);

    // Start workflow and wait for result
    String result = workflow.greet("World");
    log.info("Result: {}", result);
  }

  /**
   * Demo 2: Workflow with Signals - Start workflow, send signals, get result.
   */
  private static void runDemo2_WithSignals(WorkflowClient client) throws Exception {
    log.info("\n--- Demo 2: Workflow with Signals ---");

    // Create workflow stub
    WorkflowOptions options = WorkflowOptions.newBuilder()
        .setTaskQueue(TASK_QUEUE)
        .setWorkflowId("demo-greeting-2")
        .build();

    GreetingWorkflow workflow = client.newWorkflowStub(GreetingWorkflow.class, options);

    // Start workflow asynchronously (don't wait)
    WorkflowClient.start(workflow::greet, "Alice");

    // Send signals while workflow is running
    Thread.sleep(1000); // Simulate some delay
    log.info("Sending signal: setGreetingStyle('casual')");
    workflow.setGreetingStyle("casual");

    Thread.sleep(500);
    log.info("Sending signal: addNickname('Ali')");
    workflow.addNickname("Ali");

    // Get the final result
    Thread.sleep(2000); // Wait for workflow to complete
    log.info("Signals sent, workflow processing...");
    log.info("Check workflow result in Temporal UI: http://localhost:8233");
  }
}
