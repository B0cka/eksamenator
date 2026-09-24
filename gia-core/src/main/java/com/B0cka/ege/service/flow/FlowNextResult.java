package com.B0cka.ege.service.flow;

import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.enums.FlowReason;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Flow service and HTTP response: task/reason are null outside TASK.
 * remainingFree is the number left after this request, or null for active Pro.
 * DAILY_COMPLETED has remainingFree=0; NO_TASKS_AVAILABLE does not spend quota.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record FlowNextResult(State state, TaskDto task, FlowReason reason, Integer remainingFree) {
    public enum State { TASK, DAILY_COMPLETED, NO_TASKS_AVAILABLE }
}