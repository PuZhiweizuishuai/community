package com.buguagaoshu.community.component;

import com.buguagaoshu.community.annotation.AdminOperation;
import com.buguagaoshu.community.mapper.AdminOperationLogMapper;
import com.buguagaoshu.community.model.AdminOperationLog;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.util.AuthUtil;
import com.buguagaoshu.community.util.IpUtil;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.regex.Pattern;

/**
 * 管理操作审计切面（对应改进建议 10.3）。
 *
 * <p>统一拦截标注了 {@link AdminOperation} 的后台接口，记录「谁在什么时候对什么做了什么、
 * 是否成功」。审计写入失败只记日志，绝不影响业务主流程。
 */
@Aspect
@Component
@Slf4j
public class AdminOperationAspect {

    /** 敏感字段脱敏：Lombok toString 形如 password=xxx，统一打码避免审计表泄露凭据 */
    private static final Pattern SECRET_PATTERN = Pattern.compile(
            "(?i)(password|secret|token|accessKey|secretKey|apikey|apiKey)=([^,)\\]]*)");

    /** detail 列长度 1000，预留脱敏后的余量 */
    private static final int MAX_DETAIL_LENGTH = 900;

    private final AdminOperationLogMapper logMapper;

    public AdminOperationAspect(AdminOperationLogMapper logMapper) {
        this.logMapper = logMapper;
    }

    @Around("@annotation(operation)")
    public Object around(ProceedingJoinPoint joinPoint, AdminOperation operation) throws Throwable {
        long start = System.currentTimeMillis();
        boolean success = true;
        String errorMsg = "";
        try {
            return joinPoint.proceed();
        } catch (Throwable e) {
            success = false;
            errorMsg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            throw e;
        } finally {
            write(joinPoint, operation, success, errorMsg, start);
        }
    }

    private void write(ProceedingJoinPoint joinPoint, AdminOperation operation,
                       boolean success, String errorMsg, long start) {
        try {
            HttpServletRequest request = currentRequest();
            User operator = request == null ? null : AuthUtil.currentUser(request);
            AdminOperationLog entity = new AdminOperationLog();
            entity.setOperatorId(operator == null ? 0 : operator.getId());
            entity.setOperatorName(operator == null ? "" : operator.getUserName());
            entity.setOperation(operation.value());
            entity.setTarget(operation.target());
            entity.setTargetId(readTargetId(joinPoint, operation));
            entity.setDetail(describe(joinPoint));
            entity.setIp(request == null ? "" : IpUtil.getIpAddr(request));
            entity.setSuccess(success ? 1 : 0);
            entity.setErrorMsg(truncate(errorMsg, 250));
            entity.setCreateTime(start);
            logMapper.insertSelective(entity);
        } catch (Exception e) {
            log.warn("管理操作审计写入失败 operation={}: {}", operation.value(), e.getMessage());
        }
    }

    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private long readTargetId(ProceedingJoinPoint joinPoint, AdminOperation operation) {
        int index = operation.targetIdIndex();
        Object[] args = joinPoint.getArgs();
        if (index < 0 || index >= args.length) {
            return 0;
        }
        Object value = args[index];
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    /**
     * 请求参数摘要：只记录方法名与参数值，跳过 Servlet 对象，敏感字段统一打码。
     */
    private String describe(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        StringBuilder builder = new StringBuilder(signature.getMethod().getName()).append('(');
        Object[] args = joinPoint.getArgs();
        boolean first = true;
        for (Object arg : args) {
            if (arg instanceof ServletRequest || arg instanceof ServletResponse) {
                continue;
            }
            if (!first) {
                builder.append(", ");
            }
            first = false;
            builder.append(mask(String.valueOf(arg)));
        }
        builder.append(')');
        return truncate(builder.toString(), MAX_DETAIL_LENGTH);
    }

    private String mask(String text) {
        if (text == null) {
            return "";
        }
        return SECRET_PATTERN.matcher(text).replaceAll("$1=***");
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
