package com.abassistant.config;

import com.abassistant.executor.workflow.activities.CommonActivities;
import com.abassistant.executor.workflow.activities.LoopActivities;
import com.abassistant.executor.workflow.ChatWorkflowImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import javax.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "temporal", name = "enabled", havingValue = "true", matchIfMissing = false)
public class TemporalConfig {
  private WorkerFactory factory;

  @Bean
  public WorkflowServiceStubs workflowServiceStubs(TemporalProperties props) {
    WorkflowServiceStubsOptions options =
        WorkflowServiceStubsOptions.newBuilder().setTarget(props.getTarget()).build();
    return WorkflowServiceStubs.newServiceStubs(options);
  }

  @Bean
  public WorkflowClient workflowClient(WorkflowServiceStubs service, TemporalProperties props) {
    WorkflowClientOptions options =
        WorkflowClientOptions.newBuilder().setNamespace(props.getNamespace()).build();
    return WorkflowClient.newInstance(service, options);
  }

  @Bean
  public WorkerFactory workerFactory(
      WorkflowClient client, TemporalProperties props, LoopActivities loopActivities, CommonActivities commonActivities) {
    this.factory = WorkerFactory.newInstance(client);
    Worker worker = factory.newWorker(props.getTaskQueue());
    worker.registerWorkflowImplementationTypes(ChatWorkflowImpl.class);
    worker.registerActivitiesImplementations(loopActivities, commonActivities);
    factory.start();
    return factory;
  }

  @PreDestroy
  public void shutdown() {
    if (factory != null) {
      factory.shutdown();
    }
  }
}
