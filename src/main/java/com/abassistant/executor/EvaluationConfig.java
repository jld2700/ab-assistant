package com.abassistant.executor;

import java.util.ArrayList;
import java.util.List;

/**
 * 评估配置 - 控制评估的深度和行为。
 *
 * <p>支持两种评估模式：
 * <ul>
 *   <li><b>QUICK (快速)</b>: 只获取分数和原因，用于快速决策</li>
 *   <li><b>DEEP (深度)</b>: 获取完整分析，包括问题列表、改进内容、建议操作</li>
 * </ul>
 *
 * <p>使用场景：
 * <ul>
 *   <li>QUICK: 工具执行结果评估、实时监控</li>
 *   <li>DEEP: Plan 生成审查、LLM 答案审查、关键决策点</li>
 * </ul>
 */
public class EvaluationConfig {
    /**
     * 评估模式
     */
    private final EvaluationMode mode;

    /**
     * 是否要求提供改进内容（仅 DEEP 模式有效）
     */
    private final boolean requireImprovement;

    /**
     * 改进阈值（仅 DEEP 模式有效）
     * 如果 improvedContent 的改进分数低于此值，可能不采用改进内容
     */
    private final double improvementThreshold;

    /**
     * 最大评估时长（毫秒）
     */
    private final long timeoutMs;

    /**
     * 是否允许失败时使用默认值
     * 如果为 true，评估失败时返回默认置信度（0.5）
     * 如果为 false，评估失败时抛出异常
     */
    private final boolean fallbackToDefault;

    /**
     * 额外的评估维度（可选）
     * 例如：对于 Plan 评估可以指定 ["completeness", "feasibility", "efficiency"]
     */
    private final List<String> evaluationDimensions;

    private EvaluationConfig(Builder builder) {
        this.mode = builder.mode;
        this.requireImprovement = builder.requireImprovement;
        this.improvementThreshold = builder.improvementThreshold;
        this.timeoutMs = builder.timeoutMs;
        this.fallbackToDefault = builder.fallbackToDefault;
        this.evaluationDimensions = builder.evaluationDimensions != null
            ? new ArrayList<>(builder.evaluationDimensions)
            : new ArrayList<>();
    }

    /**
     * 评估模式枚举
     */
    public enum EvaluationMode {
        /**
         * 快速评估 - 只返回分数和原因
         * 适用于：工具执行结果、实时监控、高频评估场景
         */
        QUICK,

        /**
         * 深度评估 - 返回完整分析（问题、改进内容、建议）
         * 适用于：Plan 生成、LLM 答案、关键决策点
         */
        DEEP
    }

    // ==================== Getter 方法 ====================

    public EvaluationMode getMode() {
        return mode;
    }

    public boolean isRequireImprovement() {
        return requireImprovement;
    }

    public double getImprovementThreshold() {
        return improvementThreshold;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    public boolean isFallbackToDefault() {
        return fallbackToDefault;
    }

    public List<String> getEvaluationDimensions() {
        return new ArrayList<>(evaluationDimensions);
    }

    // ==================== 预定义配置 ====================

    /**
     * 快速评估配置 - 用于实时监控和高频评估
     */
    public static EvaluationConfig quick() {
        return new Builder()
            .mode(EvaluationMode.QUICK)
            .fallbackToDefault(true)
            .build();
    }

    /**
     * 深度评估配置 - 用于关键审查点
     */
    public static EvaluationConfig deep() {
        return new Builder()
            .mode(EvaluationMode.DEEP)
            .requireImprovement(true)
            .improvementThreshold(0.3)
            .fallbackToDefault(false)
            .build();
    }

    /**
     * 自动评估配置 - 根据 threshold 自动选择模式
     * 如果分数低于 threshold，则自动切换到深度评估
     */
    public static EvaluationConfig auto(double threshold) {
        return new Builder()
            .mode(EvaluationMode.QUICK)  // 初始为快速评估
            .improvementThreshold(threshold)
            .fallbackToDefault(true)
            .build();
    }

    // ==================== Builder ====================

    public static class Builder {
        private EvaluationMode mode = EvaluationMode.QUICK;
        private boolean requireImprovement = false;
        private double improvementThreshold = 0.3;
        private long timeoutMs = 30000;  // 默认 30 秒
        private boolean fallbackToDefault = true;
        private List<String> evaluationDimensions;

        public Builder mode(EvaluationMode mode) {
            this.mode = mode;
            return this;
        }

        public Builder requireImprovement(boolean requireImprovement) {
            this.requireImprovement = requireImprovement;
            return this;
        }

        public Builder improvementThreshold(double improvementThreshold) {
            this.improvementThreshold = improvementThreshold;
            return this;
        }

        public Builder timeoutMs(long timeoutMs) {
            this.timeoutMs = timeoutMs;
            return this;
        }

        public Builder fallbackToDefault(boolean fallbackToDefault) {
            this.fallbackToDefault = fallbackToDefault;
            return this;
        }

        public Builder evaluationDimensions(List<String> evaluationDimensions) {
            this.evaluationDimensions = evaluationDimensions;
            return this;
        }

        public Builder addDimension(String dimension) {
            if (this.evaluationDimensions == null) {
                this.evaluationDimensions = new ArrayList<>();
            }
            this.evaluationDimensions.add(dimension);
            return this;
        }

        public EvaluationConfig build() {
            return new EvaluationConfig(this);
        }
    }
}
