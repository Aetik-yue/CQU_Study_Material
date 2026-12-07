package com.cqu.gradecloud.excel;

/**
 * 导入行原始数据（{@link ScoreExcelImporter} 解析产出，M6）。
 *
 * <p>只承载 POI 读出的<strong>原始文本</strong>（DataFormatter 格式化后的字符串，
 * 已 trim），不做任何业务校验——数值范围/学号存在性/重复判定在
 * {@code ScoreImportAsyncRunner} 行级处理中完成（excel 包只关心"读准"，
 * task 包只关心"判对"，两层不互相复制职责）。</p>
 *
 * <p>rowNum 为 Excel <strong>1-based 物理行号</strong>（含表头行计数），失败明细
 * 与日志据此定位（契约：rowNum 定位报错）。四个分项文本允许为空串
 * （空单元格）= 该分项不修改（与 PUT 分项录入的部分更新语义一致）。</p>
 *
 * @author 20240395严浩睿
 */
public class ImportRow {

    /** Excel 物理行号（1-based，含表头行；数据行从 2 起） */
    private int rowNum;

    /** 学号原文（trim 后；空串 = 空单元格） */
    private String sno;

    /** 平时成绩原文（空串 = 空单元格 = 不修改） */
    private String ordinary;

    /** 期中成绩原文（空串 = 空单元格 = 不修改） */
    private String midTerm;

    /** 实验成绩原文（空串 = 空单元格 = 不修改） */
    private String experiment;

    /** 期末成绩原文（空串 = 空单元格 = 不修改） */
    private String finalExam;

    /**
     * 获取 Excel 物理行号（1-based）。
     *
     * @return 物理行号（含表头行，数据行从 2 起）
     */
    public int getRowNum() {
        return rowNum;
    }

    /**
     * 设置 Excel 物理行号（1-based）。
     *
     * @param rowNum 物理行号
     */
    public void setRowNum(int rowNum) {
        this.rowNum = rowNum;
    }

    /**
     * 获取学号原文。
     *
     * @return 学号（trim 后；空串 = 空单元格）
     */
    public String getSno() {
        return sno;
    }

    /**
     * 设置学号原文。
     *
     * @param sno 学号
     */
    public void setSno(String sno) {
        this.sno = sno;
    }

    /**
     * 获取平时成绩原文。
     *
     * @return 平时成绩文本（空串 = 空单元格）
     */
    public String getOrdinary() {
        return ordinary;
    }

    /**
     * 设置平时成绩原文。
     *
     * @param ordinary 平时成绩文本
     */
    public void setOrdinary(String ordinary) {
        this.ordinary = ordinary;
    }

    /**
     * 获取期中成绩原文。
     *
     * @return 期中成绩文本（空串 = 空单元格）
     */
    public String getMidTerm() {
        return midTerm;
    }

    /**
     * 设置期中成绩原文。
     *
     * @param midTerm 期中成绩文本
     */
    public void setMidTerm(String midTerm) {
        this.midTerm = midTerm;
    }

    /**
     * 获取实验成绩原文。
     *
     * @return 实验成绩文本（空串 = 空单元格）
     */
    public String getExperiment() {
        return experiment;
    }

    /**
     * 设置实验成绩原文。
     *
     * @param experiment 实验成绩文本
     */
    public void setExperiment(String experiment) {
        this.experiment = experiment;
    }

    /**
     * 获取期末成绩原文。
     *
     * @return 期末成绩文本（空串 = 空单元格）
     */
    public String getFinalExam() {
        return finalExam;
    }

    /**
     * 设置期末成绩原文。
     *
     * @param finalExam 期末成绩文本
     */
    public void setFinalExam(String finalExam) {
        this.finalExam = finalExam;
    }
}
