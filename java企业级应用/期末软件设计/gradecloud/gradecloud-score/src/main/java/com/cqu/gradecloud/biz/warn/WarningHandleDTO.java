package com.cqu.gradecloud.biz.warn;

import jakarta.validation.constraints.NotBlank;

/**
 * 预警处理请求体（PUT /api/warnings/{id}/handle，M7.1）。
 *
 * <p>契约：{@code {status: "READ" | "RESOLVED"}}——状态流转 NEW → READ → RESOLVED，
 * 置 status + handled_at（流转时刻）。非法值由 Service 校验转 400
 * （不收敛进枚举：预警状态是开放字典字符串，Service 单点校验更直白）。</p>
 *
 * @author 20240395严浩睿
 */
public class WarningHandleDTO {

    /** 目标状态：READ 已读 / RESOLVED 已解决 */
    @NotBlank(message = "处理状态不能为空")
    private String status;

    /**
     * 获取目标状态。
     *
     * @return READ / RESOLVED
     */
    public String getStatus() {
        return status;
    }

    /**
     * 设置目标状态。
     *
     * @param status 目标状态
     */
    public void setStatus(String status) {
        this.status = status;
    }
}
