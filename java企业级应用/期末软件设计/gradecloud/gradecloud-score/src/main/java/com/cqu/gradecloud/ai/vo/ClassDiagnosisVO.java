package com.cqu.gradecloud.ai.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;

/**
 * AI 教学班学情诊断与教师个性化评语视图对象。
 *
 * @author 20240395严浩睿
 */
public class ClassDiagnosisVO {

    private Long classId;
    private String className;
    private String courseName;
    private String engineMode;

    private Integer sampleCount;
    private BigDecimal meanScore;
    private BigDecimal medianScore;
    private BigDecimal stdDev;
    private BigDecimal passRate;
    private BigDecimal excellentRate;
    private String weakestComponent;
    private String classDiagnosisSummary;
    private List<String> teachingRecommendations;
    private List<StudentCommentItem> studentComments;

    public static class StudentCommentItem {
        private Long studentId;
        private String sno;
        private String studentName;
        private BigDecimal total;
        private String grade;
        @JsonProperty("zScore")
        private BigDecimal zScore;
        private String riskTag;
        private String aiComment;

        public Long getStudentId() { return studentId; }
        public void setStudentId(Long studentId) { this.studentId = studentId; }
        public String getSno() { return sno; }
        public void setSno(String sno) { this.sno = sno; }
        public String getStudentName() { return studentName; }
        public void setStudentName(String studentName) { this.studentName = studentName; }
        public BigDecimal getTotal() { return total; }
        public void setTotal(BigDecimal total) { this.total = total; }
        public String getGrade() { return grade; }
        public void setGrade(String grade) { this.grade = grade; }
        public BigDecimal getZScore() { return zScore; }
        public void setZScore(BigDecimal zScore) { this.zScore = zScore; }
        public String getRiskTag() { return riskTag; }
        public void setRiskTag(String riskTag) { this.riskTag = riskTag; }
        public String getAiComment() { return aiComment; }
        public void setAiComment(String aiComment) { this.aiComment = aiComment; }
    }

    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public String getCourseName() { return courseName; }
    public void setCourseName(String courseName) { this.courseName = courseName; }
    public String getEngineMode() { return engineMode; }
    public void setEngineMode(String engineMode) { this.engineMode = engineMode; }
    public Integer getSampleCount() { return sampleCount; }
    public void setSampleCount(Integer sampleCount) { this.sampleCount = sampleCount; }
    public BigDecimal getMeanScore() { return meanScore; }
    public void setMeanScore(BigDecimal meanScore) { this.meanScore = meanScore; }
    public BigDecimal getMedianScore() { return medianScore; }
    public void setMedianScore(BigDecimal medianScore) { this.medianScore = medianScore; }
    public BigDecimal getStdDev() { return stdDev; }
    public void setStdDev(BigDecimal stdDev) { this.stdDev = stdDev; }
    public BigDecimal getPassRate() { return passRate; }
    public void setPassRate(BigDecimal passRate) { this.passRate = passRate; }
    public BigDecimal getExcellentRate() { return excellentRate; }
    public void setExcellentRate(BigDecimal excellentRate) { this.excellentRate = excellentRate; }
    public String getWeakestComponent() { return weakestComponent; }
    public void setWeakestComponent(String weakestComponent) { this.weakestComponent = weakestComponent; }
    public String getClassDiagnosisSummary() { return classDiagnosisSummary; }
    public void setClassDiagnosisSummary(String classDiagnosisSummary) { this.classDiagnosisSummary = classDiagnosisSummary; }
    public List<String> getTeachingRecommendations() { return teachingRecommendations; }
    public void setTeachingRecommendations(List<String> teachingRecommendations) { this.teachingRecommendations = teachingRecommendations; }
    public List<StudentCommentItem> getStudentComments() { return studentComments; }
    public void setStudentComments(List<StudentCommentItem> studentComments) { this.studentComments = studentComments; }
}
