package com.abassistant.executor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 通用评估结果 - 整合置信度评估和深度审查功能。
 *
 * <p>这是 AB Assistant 的统一评估实体，支持两种评估模式：
 * <ul>
 *   <li><b>快速评估 (Quick)</b>: 类似原 Confidence，提供分数和原因，用于快速决策</li>
 *   <li><b>深度评估 (Deep)</b>: 类似原 CritiqueResult，提供详细分析和改进建议</li>
 * </ul>
 *
 * <p>可用于全链路各个环节的评估，包括：
 * <ul>
 *   <li>用户请求理解评估</li>
 *   <li>Plan 生成评估</li>
 *   <li>工具参数生成评估</li>
 *   <li>工具执行结果评估</li>
 *   <li>LLM 回答评估</li>
 *   <li>SubAgent 执行评估</li>
 * </ul>
 *
 * <p>设计原则：
 * <ul>
 *   <li>通用性：单一实体适配所有评估场景</li>
 *   <li>可扩展性：通过 dimension 和 metadata 支持场景特定信息</li>
 *   <li>灵活性：支持 LLM 自我评估和规则评估两种方式</li>
 *   <li>渐进性：可选字段支持从快速评估到深度评估的平滑升级</li>
 * </ul>
 *
 * <p>基于 SOTA 研究：
 * <ul>
 *   <li>PACE: Actor-Critic Editing (ACL 2024)</li>
 *   <li>COPPER: Reflective Multi-Agent Collaboration (NeurIPS 2024)</li>
 *   <li>Multi-Agent Debate for LLM Judges (OpenReview 2024)</li>
 * </ul>
 */
public class Confidence {
    /**
     * 评估分数，范围 0.0-1.0
     */
    private final double score;

    /**
     * 评估原因说明（自然语言）
     */
    private final String reason;

    /**
     * 评估维度标识（如 "plan_generation", "tool_execution", "llm_answer"）
     * 用于区分不同场景的评估
     */
    private final String dimension;

    /**
     * 影响因素列表（可选）
     * 例如：["结果数量充足", "内容高度相关", "来源可信"]
     */
    private final List<String> factors;

    /**
     * 场景特定的元数据（可选）
     * 例如：对于 web_search 可包含 resultCount
     *       对于 plan_generation 可包含 stepCount
     *       对于深度评估可包含 criteriaScores, overallScore
     */
    private final Map<String, Object> metadata;

    /**
     * 评估方法（LLM 自我评估 或 规则评估）
     */
    private final EvaluationMethod method;

    /**
     * 评估时间戳
     */
    private final long timestamp;

    // ==================== 深度评估字段 (可选) ====================

    /**
     * 原始内容（用于深度评估）
     */
    private final String originalContent;

    /**
     * 详细批评意见（深度评估时提供）
     */
    private final String critique;

    /**
     * 发现的问题列表（深度评估时提供）
     */
    private final List<String> issues;

    /**
     * 改进后的内容（深度评估时提供）
     */
    private final String improvedContent;

    /**
     * 建议的后续操作列表（深度评估时提供）
     */
    private final List<String> suggestedActions;

    /**
     * 改进程度 (0.0-1.0) - 仅深度评估时有效
     * 表示改进后的内容相比原始内容的提升程度
     */
    private final Double improvementScore;

    /**
     * 是否需要改进 - 仅深度评估时有效
     * 如果为 false，表示原始内容已经足够好，不需要改进
     */
    private final Boolean needsImprovement;

    public enum EvaluationMethod {
        /** LLM 自我评估 */
        LLM_SELF_EVALUATION,

        /** 规则评估 */
        RULE_BASED,

        /** 混合评估（LLM + 规则） */
        HYBRID
    }

    // ==================== 构造函数 ====================

    private Confidence(Builder builder) {
        this.score = normalizeScore(builder.score);
        this.reason = builder.reason;
        this.dimension = builder.dimension;
        this.factors = builder.factors != null ? new ArrayList<>(builder.factors) : new ArrayList<>();
        this.metadata = builder.metadata != null ? new HashMap<>(builder.metadata) : new HashMap<>();
        this.method = builder.method != null ? builder.method : EvaluationMethod.LLM_SELF_EVALUATION;
        this.timestamp = builder.timestamp != null ? builder.timestamp : System.currentTimeMillis();

        // 深度评估字段（可选）
        this.originalContent = builder.originalContent;
        this.critique = builder.critique;
        this.issues = builder.issues != null ? new ArrayList<>(builder.issues) : new ArrayList<>();
        this.improvedContent = builder.improvedContent;
        this.suggestedActions = builder.suggestedActions != null ? new ArrayList<>(builder.suggestedActions) : new ArrayList<>();
        this.improvementScore = builder.improvementScore != null ? normalizeScore(builder.improvementScore) : null;
        this.needsImprovement = builder.needsImprovement;
    }

    /**
     * 确保分数在 0-1 范围内
     */
    private static double normalizeScore(double score) {
        return Math.max(0.0, Math.min(1.0, score));
    }

    /**
     * 创建 Builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 快速创建低置信度（用于错误情况）
     */
    public static Confidence low(String dimension, String reason) {
        return builder()
            .score(0.0)
            .dimension(dimension)
            .reason(reason)
            .build();
    }

    /**
     * 快速创建默认置信度（用于评估失败情况）
     */
    public static Confidence default_(String dimension) {
        return builder()
            .score(0.5)
            .dimension(dimension)
            .reason("评估失败，使用默认值")
            .build();
    }

    // ==================== Getter 方法 ====================

    public double getScore() {
        return score;
    }

    public String getReason() {
        return reason;
    }

    public String getDimension() {
        return dimension;
    }

    public List<String> getFactors() {
        return new ArrayList<>(factors);
    }

    public Map<String, Object> getMetadata() {
        return new HashMap<>(metadata);
    }

    public EvaluationMethod getMethod() {
        return method;
    }

    public long getTimestamp() {
        return timestamp;
    }

    /**
     * 获取元数据中的指定值
     */
    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object value = metadata.get(key);
        if (value != null && type.isInstance(value)) {
            return (T) value;
        }
        return null;
    }

    // ==================== 深度评估字段 Getter ====================

    public String getOriginalContent() {
        return originalContent;
    }

    public String getCritique() {
        return critique;
    }

    public List<String> getIssues() {
        return new ArrayList<>(issues);
    }

    public String getImprovedContent() {
        return improvedContent;
    }

    public List<String> getSuggestedActions() {
        return new ArrayList<>(suggestedActions);
    }

    public Double getImprovementScore() {
        return improvementScore;
    }

    public Boolean getNeedsImprovement() {
        return needsImprovement;
    }

    // ==================== 便捷方法 ====================

    /**
     * 获取评估等级
     */
    public String getLevel() {
        if (score >= 0.8) {
            return "高";
        } else if (score >= 0.6) {
            return "中";
        } else if (score >= 0.4) {
            return "低";
        } else {
            return "很低";
        }
    }

    /**
     * 判断是否为深度评估
     */
    public boolean isDeepEvaluation() {
        return critique != null && !critique.isEmpty();
    }

    /**
     * 判断是否有显著改进
     */
    public boolean hasSignificantImprovement() {
        return improvementScore != null && improvementScore >= 0.3;
    }

    /**
     * 获取改进程度描述
     */
    public String getImprovementLevel() {
        if (improvementScore == null) {
            return "无改进信息";
        }
        if (improvementScore >= 0.7) {
            return "显著改进";
        } else if (improvementScore >= 0.3) {
            return "适度改进";
        } else if (improvementScore > 0) {
            return "轻微改进";
        } else {
            return "无改进";
        }
    }

    /**
     * 获取建议使用的最终内容
     * 如果是深度评估且有显著改进，返回改进后的内容；否则返回原始内容
     */
    public String getFinalContent() {
        if (hasSignificantImprovement() && improvedContent != null) {
            return improvedContent;
        }
        return originalContent != null ? originalContent : "";
    }

    /**
     * 判断置信度是否可接受
     */
    public boolean isAcceptable(double threshold) {
        return score >= threshold;
    }

    /**
     * 判断置信度是否可接受（默认阈值 0.6）
     */
    public boolean isAcceptable() {
        return isAcceptable(0.6);
    }

    /**
     * 判断是否为高置信度（>= 0.7）
     */
    public boolean isHigh() {
        return score >= 0.7;
    }

    /**
     * 判断是否为低置信度（< 0.5）
     */
    public boolean isLow() {
        return score < 0.5;
    }

    // ==================== Object 方法 ====================

    @Override
    public String toString() {
        if (isDeepEvaluation()) {
            return String.format("Confidence{score=%.2f, level=%s, dimension='%s', isDeep=true, " +
                "improvementScore=%.2f, improvementLevel=%s, issues=%d, method=%s}",
                score, getLevel(), dimension,
                improvementScore != null ? improvementScore : 0.0,
                getImprovementLevel(), issues.size(), method);
        } else {
            return String.format("Confidence{score=%.2f, level=%s, dimension='%s', isDeep=false, method=%s}",
                score, getLevel(), dimension, method);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Confidence)) return false;
        Confidence that = (Confidence) o;
        return Double.compare(that.score, score) == 0 &&
            dimension.equals(that.dimension);
    }

    @Override
    public int hashCode() {
        int result;
        long temp;
        temp = Double.doubleToLongBits(score);
        result = (int) (temp ^ (temp >>> 32));
        result = 31 * result + dimension.hashCode();
        return result;
    }

    // ==================== Builder ====================

    public static class Builder {
        // 基础字段
        private double score = 0.5;
        private String reason = "";
        private String dimension = "general";
        private List<String> factors;
        private Map<String, Object> metadata;
        private EvaluationMethod method;
        private Long timestamp;

        // 深度评估字段
        private String originalContent;
        private String critique;
        private List<String> issues;
        private String improvedContent;
        private List<String> suggestedActions;
        private Double improvementScore;
        private Boolean needsImprovement;

        public Builder score(double score) {
            this.score = score;
            return this;
        }

        public Builder reason(String reason) {
            this.reason = reason;
            return this;
        }

        public Builder dimension(String dimension) {
            this.dimension = dimension;
            return this;
        }

        public Builder factors(List<String> factors) {
            this.factors = factors;
            return this;
        }

        public Builder addFactor(String factor) {
            if (this.factors == null) {
                this.factors = new ArrayList<>();
            }
            this.factors.add(factor);
            return this;
        }

        public Builder metadata(Map<String, Object> metadata) {
            this.metadata = metadata;
            return this;
        }

        public Builder addMetadata(String key, Object value) {
            if (this.metadata == null) {
                this.metadata = new HashMap<>();
            }
            this.metadata.put(key, value);
            return this;
        }

        public Builder method(EvaluationMethod method) {
            this.method = method;
            return this;
        }

        public Builder timestamp(long timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        // ==================== 深度评估字段 Setter ====================

        public Builder originalContent(String originalContent) {
            this.originalContent = originalContent;
            return this;
        }

        public Builder critique(String critique) {
            this.critique = critique;
            return this;
        }

        public Builder issues(List<String> issues) {
            this.issues = issues;
            return this;
        }

        public Builder addIssue(String issue) {
            if (this.issues == null) {
                this.issues = new ArrayList<>();
            }
            this.issues.add(issue);
            return this;
        }

        public Builder improvedContent(String improvedContent) {
            this.improvedContent = improvedContent;
            return this;
        }

        public Builder suggestedActions(List<String> suggestedActions) {
            this.suggestedActions = suggestedActions;
            return this;
        }

        public Builder addSuggestedAction(String action) {
            if (this.suggestedActions == null) {
                this.suggestedActions = new ArrayList<>();
            }
            this.suggestedActions.add(action);
            return this;
        }

        public Builder improvementScore(double improvementScore) {
            this.improvementScore = improvementScore;
            return this;
        }

        public Builder needsImprovement(boolean needsImprovement) {
            this.needsImprovement = needsImprovement;
            return this;
        }

        // ==================== 快速构建方法 ====================

        /**
         * 构建快速评估（只有分数和原因）
         */
        public static Builder quick(String dimension, double score, String reason) {
            return new Builder()
                .dimension(dimension)
                .score(score)
                .reason(reason);
        }

        /**
         * 构建深度评估（包含完整信息）
         */
        public static Builder deep(String dimension, double score, String reason,
                                   String originalContent, String improvedContent,
                                   double improvementScore, List<String> issues) {
            return new Builder()
                .dimension(dimension)
                .score(score)
                .reason(reason)
                .originalContent(originalContent)
                .improvedContent(improvedContent)
                .improvementScore(improvementScore)
                .issues(issues)
                .critique(reason); // 使用 reason 作为 critique
        }

        public Confidence build() {
            return new Confidence(this);
        }
    }

    // ==================== 预定义的维度常量 ====================

    /** 用户请求理解维度 */
    public static final String DIMENSION_REQUEST_UNDERSTANDING = "request_understanding";

    /** Plan 生成维度 */
    public static final String DIMENSION_PLAN_GENERATION = "plan_generation";

    /** 工具参数生成维度 */
    public static final String DIMENSION_TOOL_PARAM_GENERATION = "tool_param_generation";

    /** 工具执行结果维度 */
    public static final String DIMENSION_TOOL_EXECUTION = "tool_execution";

    /** LLM 回答维度 */
    public static final String DIMENSION_LLM_ANSWER = "llm_answer";

    /** SubAgent 执行维度 */
    public static final String DIMENSION_SUB_AGENT_EXECUTION = "sub_agent_execution";
}
