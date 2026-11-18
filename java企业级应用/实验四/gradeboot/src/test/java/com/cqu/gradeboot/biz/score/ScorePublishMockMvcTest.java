package com.cqu.gradeboot.biz.score;

import com.cqu.gradeboot.AbstractMockMvcIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 成绩发布全链路 MockMvc 测试（M8 收口，smoke-score 的代码级回归版）。
 *
 * <p>覆盖链路（与 smoke-score check 6-13 同口径）：教师录入（两次单分项 PUT）
 * → 发布 → 学生可见 + 名次非空；草稿 rank=null；已发布禁改 400；
 * 顺序双 PUT 字段不互相覆盖（smoke check 11b 的代码版）。</p>
 *
 * <p><strong>测试数据构造（与 smoke-score 完全同模式）</strong>：admin 动态建
 * EXPERIMENT 课程（courseId=8）教学班挂 teacherId=1（t001 任教）→ s001 选课
 * 建草稿行 → t001 录分发布。选用 EXPERIMENT 课程使加权走 15/15/30/40
 * （80/70/90/65 → 75.5，与 smoke-score check 11 钉死同一数值）。</p>
 *
 * <p><strong>数据清理策略（严禁污染种子）</strong>：@AfterAll 删除动态教学班
 * 及其 biz_score 行、id>3 的通知/预警（与 smoke-m7 cleanup 同口径：
 * notifications/warnings 只留种子 id 1-3）、sys_login_token 全删
 * （基类）。清理前先等待异步监听器落库完成——publish 触发 AFTER_COMMIT
 * 的 ScorePublishedListener/WarningEvaluator（notifyExecutor/warnExecutor），
 * 若清理先于插入会留下残留行破坏"notification=3/warning=3"种子口径。</p>
 *
 * <p>本类副作用（清理后归零）：动态班 1 个 + 草稿/已发布成绩行 1 条 +
 * 发布通知 1 条（类型 SCORE）+ 登录 token 若干；sys_audit_log 按设计不清。</p>
 *
 * @author 20240395严浩睿
 */
class ScorePublishMockMvcTest extends AbstractMockMvcIntegrationTest {

    /** Jackson（解析响应体） */
    @Autowired
    private ObjectMapper objectMapper;

    /** 动态教学班编号（与 smoke-score 的 CL240951 保持不同的独立命名空间） */
    private static final String CLASS_NO = "CL2409M8";

    /** 动态班 id（prepareDynamicClass 写入，cleanDynamicClass 读取清理） */
    private static final AtomicLong CLASS_ID = new AtomicLong(0);

    /** 动态班中 s001 的成绩行 id */
    private static final AtomicLong SCORE_ID = new AtomicLong(0);

    /**
     * 登录并取 accessToken。
     *
     * @param username 登录名
     * @param password 密码
     * @return accessToken
     * @throws Exception MockMvc 执行异常
     */
    private String loginAccess(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\""
                                + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }

    /**
     * 预置：admin 建动态 EXPERIMENT 班（teacherId=1 t001 任教）+ s001 选课建草稿行
     * + t001 定位 s001 的成绩行 id。三步任一失败，后续断言全部失去意义，
     * 故在此fail-fast（与 smoke-score check 6/9/10 同口径）。
     *
     * @throws Exception MockMvc 执行异常
     */
    private void prepareDynamicClass() throws Exception {
        String adminAccess = loginAccess("admin", "Admin@123");

        // admin 建班：EXPERIMENT 课程（courseId=8）、t001 任教（teacherId=1）
        MvcResult created = mockMvc.perform(MockMvcRequestBuilders.post("/api/classes")
                        .header("Authorization", "Bearer " + adminAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"classNo\":\"" + CLASS_NO + "\",\"name\":\"M8ScorePublishClass\","
                                + "\"courseId\":8,\"teacherId\":1,\"term\":\"2024-2025-2\","
                                + "\"capacity\":10,\"status\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        long classId = objectMapper.readTree(
                created.getResponse().getContentAsString())
                .get("data").get("id").asLong();
        CLASS_ID.set(classId);

        // s001 选课：建 status=0 草稿成绩行（四项 null）
        String studentAccess = loginAccess("s001", "Student@123");
        mockMvc.perform(MockMvcRequestBuilders.post("/api/selects/" + classId)
                        .header("Authorization", "Bearer " + studentAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // t001 查班成绩表：定位 s001（studentId=1）的成绩行 id
        String teacherAccess = loginAccess("t001", "Teacher@123");
        MvcResult sheet = mockMvc.perform(MockMvcRequestBuilders
                        .get("/api/classes/" + classId + "/scores")
                        .header("Authorization", "Bearer " + teacherAccess))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rows = objectMapper.readTree(
                sheet.getResponse().getContentAsString()).get("data");
        Long scoreId = null;
        for (JsonNode row : rows) {
            if ("1".equals(row.get("studentId").asText())) {
                scoreId = row.get("scoreId").asLong();
                break;
            }
        }
        assertNotNull(scoreId, "动态班成绩表必须含 s001（studentId=1）的草稿行");
        SCORE_ID.set(scoreId);
    }

    /**
     * 全链路主用例：录入（双 PUT 不互相覆盖）→ 草稿 rank=null → 补齐发布 →
     * 已发布禁改 400 → 学生可见 + 名次非空 + 总分 75.5。
     *
     * <p>单方法内按序断言（步骤间强依赖，拆成多方法会重复建班/污染种子），
     * 每步注释标注对应的 smoke-score check 编号。</p>
     *
     * @throws Exception MockMvc 执行异常
     */
    @Test
    @DisplayName("成绩全链路：双 PUT 不覆盖 → 草稿 rank=null → 发布 → 学生可见名次非空 → 禁改 400")
    void publishFlowEndToEnd() throws Exception {
        prepareDynamicClass();
        long classId = CLASS_ID.get();
        long scoreId = SCORE_ID.get();
        String teacherAccess = loginAccess("t001", "Teacher@123");
        String studentAccess = loginAccess("s001", "Student@123");

        // ---- check 11b 代码版：两次单分项 PUT，字段不互相覆盖 ----
        mockMvc.perform(MockMvcRequestBuilders.put("/api/scores/" + scoreId)
                        .header("Authorization", "Bearer " + teacherAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ordinary\":80}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(MockMvcRequestBuilders.put("/api/scores/" + scoreId)
                        .header("Authorization", "Bearer " + teacherAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"midTerm\":70}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        // 两次 PUT 后回查：ordinary=80 与 midTerm=70 必须都在（字段级条件更新，无整行回写覆盖）
        JsonNode afterTwoPuts = classSheetRow(classId, teacherAccess, scoreId);
        assertEquals(0, afterTwoPuts.get("ordinary").decimalValue()
                        .compareTo(new java.math.BigDecimal("80")),
                "第一次 PUT 的 ordinary 必须存活");
        assertEquals(0, afterTwoPuts.get("midTerm").decimalValue()
                        .compareTo(new java.math.BigDecimal("70")),
                "第二次 PUT 的 midTerm 必须存活（不得被覆盖）");

        // ---- 草稿契约：status=0 且 total 未录完不计（缺 experiment/finalExam）----
        // 注意：JSON null 节点的 decimalValue() 是 0 而非 null，故判 isNull()
        assertTrue(afterTwoPuts.get("total").isNull(),
                "四分项未录完时 total 必须为 null（未录完不计）");

        // ---- 补齐剩余两项 → total=75.5（EXPERIMENT 15/15/30/40，smoke check 11 同口径）----
        mockMvc.perform(MockMvcRequestBuilders.put("/api/scores/" + scoreId)
                        .header("Authorization", "Bearer " + teacherAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experiment\":90,\"finalExam\":65}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode completed = classSheetRow(classId, teacherAccess, scoreId);
        assertEquals(0, completed.get("total").decimalValue()
                        .compareTo(new java.math.BigDecimal("75.5")),
                "EXPERIMENT 权重下总分必须为 75.5");
        assertEquals("C", completed.get("grade").asText(), "75.5 落在 [70,80) → C");

        // ---- 学生视角：草稿行 rank/totalCount 恒 null（隐私口径：看不到未发布名次）----
        JsonNode draftRow = myScoreRowForClass(studentAccess, classId);
        assertTrue(draftRow.get("rank").isNull(),
                "草稿行（status=0）rank 必须为 null（隐私口径）");
        assertEquals(0, draftRow.get("status").asInt(), "发布前状态必须为草稿 0");

        // ---- 发布 ----
        mockMvc.perform(MockMvcRequestBuilders.post("/api/scores/publish")
                        .header("Authorization", "Bearer " + teacherAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"classId\":" + classId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // ---- 已发布禁改：再 PUT 同一行 → 400（CAS 落到数据库行上，禁改 TOCTOU 消除）----
        mockMvc.perform(MockMvcRequestBuilders.put("/api/scores/" + scoreId)
                        .header("Authorization", "Bearer " + teacherAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ordinary\":99}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        // ---- 学生可见 + 名次非空：status=1、rank=1（本班仅 1 人）、totalCount=1 ----
        JsonNode publishedRow = myScoreRowForClass(studentAccess, classId);
        assertEquals(1, publishedRow.get("status").asInt(), "发布后状态必须为 1");
        assertFalse(publishedRow.get("rank").isNull(),
                "已发布行 rank 必须非空（学生可见名次）");
        assertTrue(publishedRow.get("rank").isNumber(),
                "rank 必须是 JSON 数值（坑 25：计数/名次类不得字符串化）");
        assertEquals(1L, publishedRow.get("rank").asLong(), "本班仅 1 人，名次必须为 1");
        assertEquals(1L, publishedRow.get("totalCount").asLong(), "参与排名总人数必须为 1");
        assertEquals(0, publishedRow.get("total").decimalValue()
                        .compareTo(new java.math.BigDecimal("75.5")),
                "学生端看到的总分必须与教师端一致");

        // ---- 教师端班级排名：RANK() 窗口结果非空且名次正确 ----
        MvcResult rankResult = mockMvc.perform(MockMvcRequestBuilders
                        .get("/api/rank/class/" + classId)
                        .header("Authorization", "Bearer " + teacherAccess))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rankRows = objectMapper.readTree(
                rankResult.getResponse().getContentAsString()).get("data");
        assertEquals(1, rankRows.size(), "班级排名必须只含已发布行");
        assertEquals(1L, rankRows.get(0).get("rank").asLong(), "唯一学生名次为 1");
    }

    /**
     * 读班级成绩表中指定成绩行（教师视角）。
     *
     * @param classId       教学班 id
     * @param teacherAccess 教师 accessToken
     * @param scoreId       成绩行 id
     * @return 成绩行 JSON 节点
     * @throws Exception MockMvc 执行异常
     */
    private JsonNode classSheetRow(long classId, String teacherAccess, long scoreId)
            throws Exception {
        MvcResult sheet = mockMvc.perform(MockMvcRequestBuilders
                        .get("/api/classes/" + classId + "/scores")
                        .header("Authorization", "Bearer " + teacherAccess))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rows = objectMapper.readTree(
                sheet.getResponse().getContentAsString()).get("data");
        for (JsonNode row : rows) {
            if (row.get("scoreId").asLong() == scoreId) {
                return row;
            }
        }
        throw new IllegalStateException("成绩表中找不到 scoreId=" + scoreId);
    }

    /**
     * 读学生本人成绩单中指定教学班的行。
     *
     * @param studentAccess 学生 accessToken
     * @param classId       教学班 id
     * @return 成绩行 JSON 节点
     * @throws Exception MockMvc 执行异常
     */
    private JsonNode myScoreRowForClass(String studentAccess, long classId)
            throws Exception {
        MvcResult mine = mockMvc.perform(MockMvcRequestBuilders.get("/api/my/scores")
                        .header("Authorization", "Bearer " + studentAccess))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rows = objectMapper.readTree(
                mine.getResponse().getContentAsString()).get("data");
        for (JsonNode row : rows) {
            if (row.get("classId").asLong() == classId) {
                return row;
            }
        }
        throw new IllegalStateException("本人成绩单中找不到 classId=" + classId);
    }

    /**
     * 收尾清理：等待异步监听器落库 → 删动态班成绩行/教学班 → 通知/预警只留种子 1-3。
     *
     * <p>等待理由：publish 的 AFTER_COMMIT 监听器（ScorePublishedListener 写
     * SCORE 通知、WarningEvaluator upsert 预警）跑在 notifyExecutor/warnExecutor
     * 异步线程，@AfterAll 若先于它们执行，清理后再插入的行将成为残留
     * （破坏 notification=3/warning=3 种子口径）。轮询等待最多 10 秒：
     * 通知表出现 user_id=3 的 SCORE 类新行（id>3）即视为落库完成。</p>
     */
    @AfterAll
    void cleanDynamicClass() throws InterruptedException {
        long classId = CLASS_ID.get();
        if (classId > 0) {
            waitForAsyncNotifications();
            // 顺序删：先成绩行（先子后父口径）再教学班
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<
                    com.cqu.gradeboot.biz.entity.BizScore> scoreWrap =
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
            scoreWrap.eq(com.cqu.gradeboot.biz.entity.BizScore::getClassId, classId);
            bizScoreMapper.delete(scoreWrap);
            bizClassMapper.deleteById(classId);
        }
        // 通知/预警只留种子 id 1-3（与 smoke-m7 cleanup 同口径）
        sysNotificationMapper.delete(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<
                        com.cqu.gradeboot.rbac.entity.SysNotification>()
                        .gt(com.cqu.gradeboot.rbac.entity.SysNotification::getId, 3));
        bizWarningMapper.delete(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<
                        com.cqu.gradeboot.biz.entity.BizWarning>()
                        .gt(com.cqu.gradeboot.biz.entity.BizWarning::getId, 3));
    }

    /**
     * 轮询等待 AFTER_COMMIT 异步监听器落库（最多 10 秒）。
     *
     * @throws InterruptedException 等待被中断
     */
    private void waitForAsyncNotifications() throws InterruptedException {
        for (int i = 0; i < 50; i++) {
            Long count = sysNotificationMapper.selectCount(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<
                            com.cqu.gradeboot.rbac.entity.SysNotification>()
                            .gt(com.cqu.gradeboot.rbac.entity.SysNotification::getId, 3));
            if (count != null && count > 0) {
                // 异步行已落库；再给预警评估留一个短窗口（同类线程池，量级相同）
                Thread.sleep(500);
                return;
            }
            Thread.sleep(200);
        }
        // 超时不失败（监听器失败有 log.error 留痕），清理照常执行——残留由下次
        // 运行的清理兜底（id>3 口径），不阻塞测试结论
    }
}
