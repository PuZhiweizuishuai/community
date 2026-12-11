package com.buguagaoshu.community.controller.api;

import com.buguagaoshu.community.component.RateLimitService;
import com.buguagaoshu.community.dto.ResultDTO;
import com.buguagaoshu.community.exception.CustomizeErrorCode;
import com.buguagaoshu.community.service.UserService;
import com.buguagaoshu.community.util.IpUtil;
import com.buguagaoshu.community.util.StringUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Map;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-08-13 15:22
 * 一些工具栏 api 接口
 */
@RestController
public class ApiUtilController {

    /** 邮箱可用性查询的 IP 限流阈值：注册页失焦校验正常使用远低于该值 */
    private static final int CHECK_EMAIL_LIMIT = 20;
    private static final Duration CHECK_EMAIL_WINDOW = Duration.ofMinutes(15);

    private final UserService userService;

    private final RateLimitService rateLimitService;

    @Autowired
    public ApiUtilController(UserService userService, RateLimitService rateLimitService) {
        this.userService = userService;
        this.rateLimitService = rateLimitService;
    }

    /**
     * 返回该用户当前访问的 ip
     */
    @GetMapping("/api/getUserIp")
    public ResultDTO<String> getUserIP(HttpServletRequest request) {
        return ResultDTO.okOf(IpUtil.getIpAddr(request));
    }


    /**
     * 检查邮箱是否可注册：data.available=false 时 data.message 为原因。
     *
     * <p>该接口按 IP 限流：邮箱是否已注册本身是可枚举信息，不加限制会被脚本批量探测
     * 站点用户邮箱，属于隐私泄露面。
     */
    @GetMapping("/api/checkEmail")
    public ResultDTO<Map<String, Object>> checkEmail(String email, HttpServletRequest request) {
        if (!rateLimitService.tryAcquire("checkEmail:" + IpUtil.getIpAddr(request),
                CHECK_EMAIL_LIMIT, CHECK_EMAIL_WINDOW)) {
            return ResultDTO.errorOf(CustomizeErrorCode.TOO_MANY_ATTEMPTS);
        }
        if (email == null || !StringUtil.checkEmail(email)) {
            return ResultDTO.okOf(Map.of("available", false, "message", "该邮箱格式错误！"));
        }
        if (userService.selectUserByEmail(email) != null) {
            return ResultDTO.okOf(Map.of("available", false, "message", "该邮箱已被注册，请重新输入，或登陆"));
        }
        return ResultDTO.okOf(Map.of("available", true, "message", "该邮箱可用"));
    }


    /**
     * 检查账号是否可注册
     */
    @GetMapping("/api/checkUserId")
    public ResultDTO<Map<String, Object>> checkUserId(String userId) {
        if (userId == null || !StringUtil.checkUserId(userId)) {
            return ResultDTO.okOf(Map.of("available", false, "message", "该账号格式错误！"));
        }
        if (userService.selectUserByUserId(userId) != null) {
            return ResultDTO.okOf(Map.of("available", false, "message", "该账号已被注册，请重新输入,或更换账号！"));
        }
        return ResultDTO.okOf(Map.of("available", true, "message", "该账号可用"));
    }
}