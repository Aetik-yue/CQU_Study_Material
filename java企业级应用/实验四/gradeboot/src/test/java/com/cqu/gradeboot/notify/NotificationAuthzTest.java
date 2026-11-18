package com.cqu.gradeboot.notify;

import com.cqu.gradeboot.AbstractMockMvcIntegrationTest;
import com.cqu.gradeboot.rbac.entity.SysNotification;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 通知中心 + 预警处理的越权 MockMvc 测试（M8 收口，NotificationAuthzTest）。
 *
 * <p>覆盖口径（implement.md M7.1/M7.2 本人强制与数据权限）：</p>
 * <ul>
 *   <li><strong>markRead 非本人 403</strong>：s001 读 id=3 的通知（属 t001）
 *       → 403"只能操作本人通知"（NotificationService 本人强制，不信任请求参数）；</li>
 *   <li><strong>markRead 本人 200</strong>：s001 读自己的 id=1 → 200
 *       （@AfterAll 恢复种子 is_read=0/read_at=NULL，保持种子纯净）；</li>
 *   <li><strong>warnings handle 教师越权 403</strong>：t001 处理 id=3 的
 *       GPA_LOW 预警（class_id 为 NULL，不对应任何任教班）→ 403
 *       （WarningService.assertHandable：教师仅限任教班，smoke-m7 check 15 同口径）；</li>
 *   <li><strong>学生本人预警可见</strong>：s001 GET /api/my/warnings → 200
 *       （my:score 码，只读本人，smoke-m7 check 17 同口径）。</li>
 * </ul>
 *
 * <p>本类全部为<strong>只读断言 + 一次幂等已读写</strong>（随即恢复），
 * 无结构性数据变更；登录 token 由基类 @AfterAll 清理。</p>
 *
 * @author 20240395严浩睿
 */
class NotificationAuthzTest extends AbstractMockMvcIntegrationTest {

    /** Jackson（本类以状态码/信封断言为主，保留以备扩展） */
    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 登录并取 accessToken。
     *
     * @param username 登录名
     * @param password 密码
     * @return accessToken
     * @throws Exception MockMvc 执行异常
     */
    private String loginAccess(String username, String password) throws Exception {
        return objectMapper.readTree(mockMvc.perform(MockMvcRequestBuilders
                        .post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\""
                                + password + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }

    /**
     * markRead 非本人：s001 读 t001 的通知（id=3）→ 403。
     */
    @Test
    @DisplayName("markRead 非本人：读他人通知 403（本人强制，smoke-m7 同口径）")
    void markReadOthersNotification403() throws Exception {
        String studentAccess = loginAccess("s001", "Student@123");
        mockMvc.perform(MockMvcRequestBuilders.put("/api/notifications/3/read")
                        .header("Authorization", "Bearer " + studentAccess))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * markRead 本人：s001 读自己的通知（id=1）→ 200（恢复动作在 @AfterAll）。
     */
    @Test
    @DisplayName("markRead 本人：读自己的通知 200（种子行 @AfterAll 恢复）")
    void markReadOwnNotificationOk() throws Exception {
        String studentAccess = loginAccess("s001", "Student@123");
        mockMvc.perform(MockMvcRequestBuilders.put("/api/notifications/1/read")
                        .header("Authorization", "Bearer " + studentAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    /**
     * markRead 幂等：重复读同一条已读通知仍 200（read_at 保持首次已读时刻）。
     */
    @Test
    @DisplayName("markRead 幂等：重复已读仍 200")
    void markReadIsIdempotent() throws Exception {
        String studentAccess = loginAccess("s001", "Student@123");
        mockMvc.perform(MockMvcRequestBuilders.put("/api/notifications/1/read")
                        .header("Authorization", "Bearer " + studentAccess))
                .andExpect(status().isOk());
        mockMvc.perform(MockMvcRequestBuilders.put("/api/notifications/1/read")
                        .header("Authorization", "Bearer " + studentAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    /**
     * warnings handle 教师越权：t001 处理 GPA_LOW 预警（id=3，class_id NULL）
     * → 403（教师仅限任教班预警；smoke-m7 check 15 代码版）。
     */
    @Test
    @DisplayName("warnings handle 越权：教师处理非任教班（GPA_LOW）预警 403")
    void teacherHandleGpaLowWarning403() throws Exception {
        String teacherAccess = loginAccess("t001", "Teacher@123");
        mockMvc.perform(MockMvcRequestBuilders.put("/api/warnings/3/handle")
                        .header("Authorization", "Bearer " + teacherAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 学生无 warn:view：s001 访问预警管理列表 → 403（URL 级拦截）。
     */
    @Test
    @DisplayName("学生无 warn:view：访问预警列表 403（smoke-m7 check 16 代码版）")
    void studentWarningList403() throws Exception {
        String studentAccess = loginAccess("s001", "Student@123");
        mockMvc.perform(MockMvcRequestBuilders.get("/api/warnings")
                        .header("Authorization", "Bearer " + studentAccess))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * 学生本人预警可见：s001 GET /api/my/warnings → 200（my:score，只读本人；
     * smoke-m7 check 17 代码版）。
     */
    @Test
    @DisplayName("学生本人预警：/api/my/warnings 200（my:score，本人数据）")
    void studentOwnWarningsOk() throws Exception {
        String studentAccess = loginAccess("s001", "Student@123");
        mockMvc.perform(MockMvcRequestBuilders.get("/api/my/warnings")
                        .header("Authorization", "Bearer " + studentAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").isArray());
    }

    /**
     * 恢复种子：id=1 通知还原为未读（is_read=0、read_at=NULL）。
     *
     * <p>markRead 用例把种子通知 id=1 置为已读；自检口径 notification=3 只数
     * 行数，但 is_read/read_at 也属种子语义，一并还原保持"测试前后种子一致"。</p>
     */
    @AfterAll
    void restoreSeedNotification() {
        sysNotificationMapper.update(null, new LambdaUpdateWrapper<SysNotification>()
                .eq(SysNotification::getId, 1)
                .set(SysNotification::getIsRead, 0)
                .set(SysNotification::getReadAt, null));
    }
}
