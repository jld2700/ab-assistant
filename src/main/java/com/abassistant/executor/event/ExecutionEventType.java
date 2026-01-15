package com.abassistant.executor.event;

/**
 * 执行过程中的事件类型（写入 {@code ExecutionEventLog}，也用于 SSE 推送）。
 *
 * <p>约定：
 *
 * <ul>
 *   <li>以 WORKFLOW_* / *_STARTED / *_COMPLETED 表达流程状态
 *   <li>以 TOOL_RESULT / NEED_USER_INPUT 表达关键中间产物与阻塞点
 * </ul>
 */
public enum ExecutionEventType {
  /** SSE 已绑定到一个 workflow（可能是 start，也可能是 signal attach）。 */
  WORKFLOW_ATTACHED,

  /** Workflow 被暂停（由 signal 触发，实际暂停发生在检查点）。 */
  WORKFLOW_PAUSED,

  /** Workflow 已恢复（由 signal 触发，实际恢复发生在检查点）。 */
  WORKFLOW_RESUMED,

  /** Workflow 已取消（由 signal 触发，实际取消发生在检查点）。 */
  WORKFLOW_CANCELLED,

  /** 系统正在处理中（不包含推理细节，用于 UI 显示“正在思考/处理中”的阶段提示）。 */
  THINK,

  /** 已生成 Plan。 */
  PLAN_CREATED,

  /** 工具执行完成并产出结果（payload 通常包含 stepId/toolName/result）。 */
  TOOL_RESULT,

  /** 工具将要执行（相当于 tool call；payload 通常包含 stepId/toolName/toolArgs）。 */
  TOOL_CALL,

  /** 发起一次 LLM 调用（payload 通常包含 providerId/model/url/systemPrompt/userPrompt）。 */
  LLM_CALL,

  /** LLM 调用返回（payload 通常包含 content/raw）。 */
  LLM_RESULT,

  /** LLM 调用失败（payload 通常包含 error）。 */
  LLM_ERROR,

  /** 用户本轮首次输入（用于构建 SessionMemory 全量对话）。 */
  USER_MESSAGE,

  /** Workflow 等待用户补充信息时，用户通过 signal 提交的回复。 */
  USER_REPLY_RECEIVED,

  /** 需要用户输入才能继续（payload 通常包含 question）。 */
  NEED_USER_INPUT,

  /** 执行过程发生错误（通常会导致 workflow 失败或提前结束）。 */
  ERROR,

  /** Workflow 已完成（成功结束）。 */
  COMPLETED
}
