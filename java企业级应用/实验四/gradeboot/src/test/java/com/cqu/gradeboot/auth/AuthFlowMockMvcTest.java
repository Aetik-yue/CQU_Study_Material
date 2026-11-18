package com.cqu.gradeboot.auth;

import com.cqu.gradeboot.AbstractMockMvcIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 认证授权全链路 MockMvc 测试（M8 收口，对应 implement.md M8 测试清单第三条；
 * smoke-auth 的代码级回归版）。
 *
 * <p>覆盖链路（与 smoke-auth.bat check 1-8 同口径）：登录 → me → 无 token 401
 * → 越权 403 → refresh 轮换 → 旧 refresh 重放 423 → logout 吊销 → 5 次失败
 * 锁定 423。全部走真实三级鉴权链（JwtAuthInterceptor → PermissionInterceptor
 * → Controller）+ 真实 MySQL。</p>
 *
 * <p>选型与清理理由见 {@link AbstractMockMvcIntegrationTest} 类 Javadoc
 * （真实 MySQL 而非 H2、@SpringBootTest 而非 @WebMvcTest 的完整论证）。
 * 本类副作用：sys_login_token 行（登录/刷新签发，@AfterAll 清理）+
 * sys_audit_log 行（认证留痕，按设计不清）。</p>
 *
 * <p><strong>锁定用例的探针隔离</strong>：LoginGuard 是 JVM 内存态
 * （Caffeine，TTL=lock-minutes），smoke-auth check 8 直接锁 s001（脚本末尾
 * 即杀 jar 故无污染）；本测试同 JVM 内还有多用例要登录 s001，故锁定探针
 * 使用<strong>专用不存在用户名</strong>——checkLocked/recordFailure 对不存在
 * 用户名同样生效（先查锁、后比对），锁的触发逻辑与 smoke 完全同口径，
 * 但不污染其他用例的登录态。</p>
 *
 * @author 20240395严浩睿
 */
class AuthFlowMockMvcTest extends AbstractMockMvcIntegrationTest {

    /** Jackson（解析响应体） */
    @Autowired
    private ObjectMapper objectMapper;

    /** 锁定探针专用用户名（不存在账号，隔离 JVM 内登录态） */
    private static final String LOCK_PROBE_USER = "m8-lock-probe-user";

    /**
     * 登录并返回解析后的响应体（{@code {code, message, data:{accessToken,
     * refreshToken, expiresInMinutes}}}）。
     *
     * @param username 登录名
     * @param password 密码
     * @return 响应体 JSON 树
     * @throws Exception MockMvc 执行异常
     */
    private JsonNode login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\""
                                + password + "\"}"))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    /**
     * 无 token 访问 me：401 + 响应体 code=401（JwtAuthInterceptor 第一级认证）。
     */
    @Test
    @DisplayName("无 token 访问 /api/auth/me：401（smoke-auth check 1 代码版）")
    void meWithoutToken401() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    /**
     * 假 token 访问 me：401（签名不存在的 token 被验签拒绝）。
     */
    @Test
    @DisplayName("假 token 访问 /api/auth/me：401（验签拒绝）")
    void meWithFakeToken401() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/auth/me")
                        .header("Authorization", "Bearer not.a.valid-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    /**
     * 登录 → me 全链路：s001 登录拿双 token，me 返回 STUDENT 角色与登录名
     * （claims → AuthorizationFacade 聚合 → UserContext 全链贯通）。
     */
    @Test
    @DisplayName("登录 → me：双 token 签发 + 角色/登录名正确（smoke-auth check 2/3 代码版）")
    void loginThenMe() throws Exception {
        JsonNode body = login("s001", "Student@123");
        assertEquals(0, body.get("code").asInt(), "登录必须成功");
        String access = body.get("data").get("accessToken").asText();
        String refresh = body.get("data").get("refreshToken").asText();
        assertFalse(access.isBlank(), "accessToken 必须非空");
        assertFalse(refresh.isBlank(), "refreshToken 必须非空");

        mockMvc.perform(MockMvcRequestBuilders.get("/api/auth/me")
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.user.username").value("s001"))
                .andExpect(jsonPath("$.data.user.roles[0]").value("STUDENT"));
    }

    /**
     * 越权：学生访问 /api/students（student:list 码不授）→ 403
     * （URL 级 PermissionInterceptor 拦截，先于 Controller）。
     */
    @Test
    @DisplayName("越权：学生访问 /api/students：403（smoke-auth check 4 代码版）")
    void studentForbiddenOnStudents() throws Exception {
        JsonNode body = login("s001", "Student@123");
        String access = body.get("data").get("accessToken").asText();

        mockMvc.perform(MockMvcRequestBuilders.get("/api/students")
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    /**
     * refresh 轮换：旧 refresh 换出全新对（access 与 refresh 均变化），
     * 新 access 立即可用（无状态 JWT 契约）。
     */
    @Test
    @DisplayName("refresh 轮换：旧 token 换新对，新 access 立即可用（smoke-auth check 6 代码版）")
    void refreshRotation() throws Exception {
        JsonNode login = login("s001", "Student@123");
        String oldRefresh = login.get("data").get("refreshToken").asText();

        MvcResult refreshed = mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + oldRefresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode rotated = objectMapper.readTree(
                refreshed.getResponse().getContentAsString());
        String newAccess = rotated.get("data").get("accessToken").asText();
        String newRefresh = rotated.get("data").get("refreshToken").asText();
        // refresh 必换（SecureRandom 256bit，字面量必然不同）
        assertNotEquals(oldRefresh, newRefresh, "轮换必须签发新 refresh");
        // access 不断言字面量不同：JWT 的 iat/exp 是秒级精度，同一秒内
        // 轮换签出的 access 与登录签出的可能逐字节相同（同 subject/uid/
        // roles/iat/exp → 同串）——轮换的安全语义在 refresh 旋转与权限
        // 重聚合，不在 access 字面量；可用性由下方 me 断言保证
        assertFalse(newAccess.isBlank(), "轮换必须签发可用的 access");

        // 新 access 立即可用
        mockMvc.perform(MockMvcRequestBuilders.get("/api/auth/me")
                        .header("Authorization", "Bearer " + newAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.username").value("s001"));
    }

    /**
     * logout 吊销 + 旧 refresh 重放 423（smoke-auth check 6b/7 代码版，附录A 坑 28）。
     *
     * <p>三步断言"旋转幂等窗口"与"logout 真重放"两个口径的<strong>边界</strong>：</p>
     * <ol>
     *   <li><strong>轮换后立即复用旧 token → 200 且返回同一新对</strong>：
     *       旋转成功把 (旧 hash → 新对) 写入 60s 幂等窗口，良性复用
     *       （多标签页并发续期）必须幂等返回同一对，绝不误杀（坑 28 核心口径）；</li>
     *   <li><strong>logout 吊销新 refresh</strong>（需登录态，幂等成功）；</li>
     *   <li><strong>复用被 logout 吊销的 token → 423</strong>：logout 的吊销
     *       <strong>不写</strong>幂等窗口——登出即会话终结，复用一律判真重放
     *       （吊销全部 + 423），无"良性并发"可言。</li>
     * </ol>
     */
    @Test
    @DisplayName("logout 吊销 → 旧 refresh 复用：423 重放（smoke-auth check 7 代码版）")
    void logoutRevokesAndReplayGets423() throws Exception {
        JsonNode login = login("s001", "Student@123");
        String firstRefresh = login.get("data").get("refreshToken").asText();

        // 1) 轮换：firstRefresh 置 revoked，换出新对
        MvcResult refreshed = mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + firstRefresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rotated = objectMapper.readTree(
                refreshed.getResponse().getContentAsString());
        String secondAccess = rotated.get("data").get("accessToken").asText();
        String secondRefresh = rotated.get("data").get("refreshToken").asText();

        // 2) 立即复用旧 token：幂等窗口命中 → 200 且返回同一新对（良性并发复用）
        MvcResult replayed = mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + firstRefresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode replayedBody = objectMapper.readTree(
                replayed.getResponse().getContentAsString());
        assertEquals(secondRefresh, replayedBody.get("data").get("refreshToken").asText(),
                "60s 幂等窗口内复用旧 token 必须返回轮换时的同一新对（坑 28：多标签页良性复用不误杀）");

        // 3) logout 吊销 secondRefresh（需登录态）
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/logout")
                        .header("Authorization", "Bearer " + secondAccess)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + secondRefresh + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 4) 复用被 logout 吊销的 secondRefresh：未进幂等窗口 → 真重放 423
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + secondRefresh + "\"}"))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value(423));
    }

    /**
     * logout 幂等：重复 logout（含无效 refreshToken）仍返回成功
     * （不暴露 token 有效性，前端本地态照常清理）。
     */
    @Test
    @DisplayName("logout 幂等：无效 refresh 的登出同样成功（不暴露 token 有效性）")
    void logoutIsIdempotent() throws Exception {
        JsonNode login = login("t001", "Teacher@123");
        String access = login.get("data").get("accessToken").asText();

        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/logout")
                        .header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"never-existed-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    /**
     * 5 次失败锁定：连续错密码 5 次后，第 6 次即使密码正确也 423
     * （LoginGuard 锁检查先于密码比对；smoke-auth check 8 同口径，
     * 探针用户名隔离见类 Javadoc）。
     */
    @Test
    @DisplayName("5 次失败锁定：第 6 次直接 423（smoke-auth check 8 代码版）")
    void fiveFailuresLockAccount() throws Exception {
        // 连续 5 次错密码：前 5 次均 401
        for (int i = 1; i <= 5; i++) {
            JsonNode body = login(LOCK_PROBE_USER, "wrong-password");
            assertEquals(401, body.get("code").asInt(),
                    "第 " + i + " 次错密码必须 401");
        }
        // 第 6 次（即便"密码正确"）：锁检查先于比对 → 423
        mockMvc.perform(MockMvcRequestBuilders.post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + LOCK_PROBE_USER
                                + "\",\"password\":\"whatever\"}"))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value(423));
    }

    /**
     * 管理员放行对照：admin 访问 /api/students → 200 分页
     * （证明越权 403 不是"端点不存在"，而是权限码判定）。
     */
    @Test
    @DisplayName("放行对照：admin 访问 /api/students：200 分页（smoke-auth check 5 代码版）")
    void adminPassesStudents() throws Exception {
        JsonNode body = login("admin", "Admin@123");
        String access = body.get("data").get("accessToken").asText();

        mockMvc.perform(MockMvcRequestBuilders.get("/api/students?page=1&size=5")
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records").isArray());
    }
}
