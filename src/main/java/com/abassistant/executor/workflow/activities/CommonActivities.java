package com.abassistant.executor.workflow.activities;

import com.abassistant.executor.event.ExecutionEvent;
import com.abassistant.executor.event.ExecutionEventPublisher;
import com.abassistant.executor.event.ExecutionEventType;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Common activities that can be used by any Workflow.
 * General-purpose utilities that are not specific to any particular workflow type.
 */
@Component
@ActivityInterface
public interface CommonActivities {

    @ActivityMethod
    void emitEvent(String workflowId, String type, String message);

    @ActivityMethod
    void emitEventWithPayload(String workflowId, String type, String message, Map<String, Object> payload);
}

/**
 * Implementation of CommonActivities.
 */
@Component
class CommonActivitiesImpl implements CommonActivities {
    private static final Logger log = LoggerFactory.getLogger(CommonActivitiesImpl.class);

    private final ExecutionEventPublisher eventPublisher;

    public CommonActivitiesImpl(ExecutionEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Override
    public void emitEvent(String workflowId, String type, String message) {
        if (eventPublisher != null) {
            try {
                ExecutionEventType eventType = ExecutionEventType.valueOf(type);
                ExecutionEvent event = ExecutionEvent.of(workflowId, eventType, message);
                eventPublisher.emit(event);
            } catch (Exception e) {
                log.debug("Failed to emit event: {} {}", type, e.getMessage());
            }
        }
    }

    @Override
    public void emitEventWithPayload(String workflowId, String type, String message, Map<String, Object> payload) {
        if (eventPublisher != null) {
            try {
                ExecutionEventType eventType = ExecutionEventType.valueOf(type);
                ExecutionEvent event = ExecutionEvent.of(workflowId, eventType, message);
                if (payload != null) {
                    event.getPayload().putAll(payload);
                }
                eventPublisher.emit(event);
            } catch (Exception e) {
                log.debug("Failed to emit event with payload: {} {}", type, e.getMessage());
            }
        }
    }
}
