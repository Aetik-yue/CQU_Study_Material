package com.cqu.gradecloud.biz.dto;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 选课记录分页查询参数（GET /api/selects，M4；评审整改 B6 与
 * StudentPageQuery/TeacherPageQuery 等命名统一）。
 *
 * <p>classId 精确过滤（教师按班查看选课名单）；keyword 对学生姓名/学号模糊匹配
 * （Service 先解析出匹配学生 id 集合再过滤成绩行）。
 * 数据权限在 Service 内强制追加：STUDENT 仅本人、TEACHER 仅本人任教班、ADMIN 全部。</p>
 *
 * @author 20240395严浩睿
 */
public class SelectPageQuery extends PageQuery {

    /** 教学班 id 精确过滤（null 不过滤） */
    private Long classId;

    /**
     * 获取教学班 id 过滤值。
     *
     * @return 班级 id 或 null
     */
    public Long getClassId() {
        return classId;
    }

    /**
     * 设置教学班 id 过滤值。
     *
     * @param classId 班级 id
     */
    public void setClassId(Long classId) {
        this.classId = classId;
    }
}
