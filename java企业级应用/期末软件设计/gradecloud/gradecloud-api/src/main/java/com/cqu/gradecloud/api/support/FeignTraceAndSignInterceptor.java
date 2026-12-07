package com.cqu.gradecloud.api.support;

import com.cqu.gradecloud.security.InternalSignUtil;
import com.cqu.gradecloud.security.JwtProperties;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.TraceConstants;
import com.cqu.gradecloud.security.UserContext;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.beans.factory.annotation.Value;

/**
 * OpenFeign 请求透传与内部 HMAC 自动签名拦截器。
 *
 * <p>每次跨服务 Feign 调用自动携带当前线程的 {@code X-Trace-Id}、当前用户身份上下文，
 * 并由调用方服务名重新签发一次有效期为 5 分钟的 {@code X-Internal-Sign}，
 * 保证整个服务调用网均满足零信任签名要求。</p>
 *
 * @author 20240395严浩睿
 */
public class FeignTraceAndSignInterceptor implements RequestInterceptor {

    private final JwtProperties jwtProperties;

    @Value("${spring.application.name:gradecloud-service}")
    private String serviceName;

    public FeignTraceAndSignInterceptor(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
    }

    @Override
    public void apply(RequestTemplate template) {
        String traceId = UserContext.getTraceId();
        if (traceId != null && !traceId.isBlank()) {
            template.header(TraceConstants.HEADER_TRACE_ID, traceId);
        }
        LoginUser user = UserContext.get();
        String uid = user == null ? "" : String.valueOf(user.getUserId());
        String uname = user == null ? "" : user.getUsername();
        if (user != null) {
            template.header(TraceConstants.HEADER_USER_ID, uid);
            template.header(TraceConstants.HEADER_USERNAME, uname);
            template.header(TraceConstants.HEADER_USER_ROLES, String.join(",", user.getRoles()));
        }
        String ts = String.valueOf(System.currentTimeMillis());
        String sig = InternalSignUtil.sign(jwtProperties.getInternalSecret(), serviceName, uid, uname, ts);
        template.header(TraceConstants.HEADER_INTERNAL_CALLER, serviceName);
        template.header(TraceConstants.HEADER_INTERNAL_TS, ts);
        template.header(TraceConstants.HEADER_INTERNAL_SIGN, sig);
    }
}
