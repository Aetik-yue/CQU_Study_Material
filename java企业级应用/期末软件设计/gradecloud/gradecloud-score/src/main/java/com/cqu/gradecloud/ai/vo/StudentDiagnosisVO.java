package com.cqu.gradecloud.ai.vo;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;

/**
 * AI 学生个人学业诊断视图对象。
 *
 * @author 20240395严浩睿
 */
public class StudentDiagnosisVO {

    private Long studentId;
    private String sno;
    private String studentName;
    private String major;
    private String adminClass;

    private String engineMode;
    private BigDecimal currentGpa;
    private BigDecimal totalCredits;
    private Integer publishedCount;
    private BigDecimal avgScore;
    private BigDecimal scoreStdDev;
    private String riskLevel;
    private String strongestDimension;
    private String weakestDimension;

    private BigDecimal targetGpa;
    private BigDecimal plannedCredits;
    private BigDecimal requiredNextGpa;
    private BigDecimal requiredNextAvgScore;
    private Boolean targetAchievable;

    private List<CourseZScoreItem> courseInsights;
    private String summaryNarrative;
    private List<String> actionSuggestions;

    public static class CourseZScoreItem {
        private Long classId;
        private String courseName;
        private BigDecimal credit;
        private BigDecimal score;
        private String grade;
        private BigDecimal classMean;
        @JsonProperty("zScore")
        private BigDecimal zScore;
        private String tag;

        public Long getClassId() { return classId; }
        public void setClassId(Long classId) { this.classId = classId; }
        public String getCourseName() { return courseName; }
        public void setCourseName(String courseName) { this.courseName = courseName; }
        public BigDecimal getCredit() { return credit; }
        public void setCredit(BigDecimal credit) { this.credit = credit; }
        public BigDecimal getScore() { return score; }
        public void setScore(BigDecimal score) { this.score = score; }
        public String getGrade() { return grade; }
        public void setGrade(String grade) { this.grade = grade; }
        public BigDecimal getClassMean() { return classMean; }
        public void setClassMean(BigDecimal classMean) { this.classMean = classMean; }
        public BigDecimal getZScore() { return zScore; }
        public void setZScore(BigDecimal zScore) { this.zScore = zScore; }
        public String getTag() { return tag; }
        public void setTag(String tag) { this.tag = tag; }
    }

    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public String getSno() { return sno; }
    public void setSno(String sno) { this.sno = sno; }
    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }
    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }
    public String getAdminClass() { return adminClass; }
    public void setAdminClass(String adminClass) { this.adminClass = adminClass; }
    public String getEngineMode() { return engineMode; }
    public void setEngineMode(String engineMode) { this.engineMode = engineMode; }
    public BigDecimal getCurrentGpa() { return currentGpa; }
    public void setCurrentGpa(BigDecimal currentGpa) { this.currentGpa = currentGpa; }
    public BigDecimal getTotalCredits() { return totalCredits; }
    public void setTotalCredits(BigDecimal totalCredits) { this.totalCredits = totalCredits; }
    public Integer getPublishedCount() { return publishedCount; }
    public void setPublishedCount(Integer publishedCount) { this.publishedCount = publishedCount; }
    public BigDecimal getAvgScore() { return avgScore; }
    public void setAvgScore(BigDecimal avgScore) { this.avgScore = avgScore; }
    public BigDecimal getScoreStdDev() { return scoreStdDev; }
    public void setScoreStdDev(BigDecimal scoreStdDev) { this.scoreStdDev = scoreStdDev; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    public String getStrongestDimension() { return strongestDimension; }
    public void setStrongestDimension(String strongestDimension) { this.strongestDimension = strongestDimension; }
    public String getWeakestDimension() { return weakestDimension; }
    public void setWeakestDimension(String weakestDimension) { this.weakestDimension = weakestDimension; }
    public BigDecimal getTargetGpa() { return targetGpa; }
    public void setTargetGpa(BigDecimal targetGpa) { this.targetGpa = targetGpa; }
    public BigDecimal getPlannedCredits() { return plannedCredits; }
    public void setPlannedCredits(BigDecimal plannedCredits) { this.plannedCredits = plannedCredits; }
    public BigDecimal getRequiredNextGpa() { return requiredNextGpa; }
    public void setRequiredNextGpa(BigDecimal requiredNextGpa) { this.requiredNextGpa = requiredNextGpa; }
    public BigDecimal getRequiredNextAvgScore() { return requiredNextAvgScore; }
    public void setRequiredNextAvgScore(BigDecimal requiredNextAvgScore) { this.requiredNextAvgScore = requiredNextAvgScore; }
    public Boolean getTargetAchievable() { return targetAchievable; }
    public void setTargetAchievable(Boolean targetAchievable) { this.targetAchievable = targetAchievable; }
    public List<CourseZScoreItem> getCourseInsights() { return courseInsights; }
    public void setCourseInsights(List<CourseZScoreItem> courseInsights) { this.courseInsights = courseInsights; }
    public String getSummaryNarrative() { return summaryNarrative; }
    public void setSummaryNarrative(String summaryNarrative) { this.summaryNarrative = summaryNarrative; }
    public List<String> getActionSuggestions() { return actionSuggestions; }
    public void setActionSuggestions(List<String> actionSuggestions) { this.actionSuggestions = actionSuggestions; }
}
