package com.cqu.webgrade.domain.entity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * 成绩实体（biz_score）：实验一 Score 模型落库版。
 * <p>
 * 四分项（平时/期中/实验/期末）可为 null 表示尚未录入；
 * 综合成绩由 {@link com.cqu.webgrade.strategy.ScorePolicy} 按权重计算，
 * 全部四项齐后才有值；status=1 表示已发布（学生可见）。
 */
public class Score extends BaseEntity {

    public static final int STATUS_DRAFT = 0;
    public static final int STATUS_PUBLISHED = 1;

    private Long studentId;
    private Long classId;

    private BigDecimal ordinary;
    private BigDecimal mid;
    private BigDecimal experiment;
    private BigDecimal finalExam;
    private BigDecimal total;
    private String gradeLevel;
    private Integer status;
    private LocalDateTime publishTime;

    /** 各分项录入时间 */
    private LocalDateTime ordinaryTime;
    private LocalDateTime midTime;
    private LocalDateTime experimentTime;
    private LocalDateTime finalTime;

    /** 关联展示字段（JOIN 填充） */
    private String studentName;
    private String studentSno;
    private String className;

    /** 四分项是否全部已录 */
    public boolean isComplete() {
        return ordinary != null && mid != null && experiment != null && finalExam != null;
    }

    /**
     * 按权重策略计算综合成绩并定级（A≥90 B≥80 C≥70 D≥60 F）。
     *
     * @param weights 四分项权重，顺序：平时/期中/实验/期末，和为 1
     */
    public void calcTotal(BigDecimal[] weights) {
        if (!isComplete()) {
            return;
        }
        BigDecimal sum = ordinary.multiply(weights[0])
                .add(mid.multiply(weights[1]))
                .add(experiment.multiply(weights[2]))
                .add(finalExam.multiply(weights[3]));
        this.total = sum.setScale(1, RoundingMode.HALF_UP);
        double t = this.total.doubleValue();
        this.gradeLevel = t >= 90 ? "A" : t >= 80 ? "B" : t >= 70 ? "C" : t >= 60 ? "D" : "F";
    }

    // ===== getters/setters =====
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }
    public BigDecimal getOrdinary() { return ordinary; }
    public void setOrdinary(BigDecimal ordinary) { this.ordinary = ordinary; }
    public BigDecimal getMid() { return mid; }
    public void setMid(BigDecimal mid) { this.mid = mid; }
    public BigDecimal getExperiment() { return experiment; }
    public void setExperiment(BigDecimal experiment) { this.experiment = experiment; }
    public BigDecimal getFinalExam() { return finalExam; }
    public void setFinalExam(BigDecimal finalExam) { this.finalExam = finalExam; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public String getGradeLevel() { return gradeLevel; }
    public void setGradeLevel(String gradeLevel) { this.gradeLevel = gradeLevel; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public LocalDateTime getPublishTime() { return publishTime; }
    public void setPublishTime(LocalDateTime publishTime) { this.publishTime = publishTime; }
    public LocalDateTime getOrdinaryTime() { return ordinaryTime; }
    public void setOrdinaryTime(LocalDateTime ordinaryTime) { this.ordinaryTime = ordinaryTime; }
    public LocalDateTime getMidTime() { return midTime; }
    public void setMidTime(LocalDateTime midTime) { this.midTime = midTime; }
    public LocalDateTime getExperimentTime() { return experimentTime; }
    public void setExperimentTime(LocalDateTime experimentTime) { this.experimentTime = experimentTime; }
    public LocalDateTime getFinalTime() { return finalTime; }
    public void setFinalTime(LocalDateTime finalTime) { this.finalTime = finalTime; }
    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }
    public String getStudentSno() { return studentSno; }
    public void setStudentSno(String studentSno) { this.studentSno = studentSno; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
}
