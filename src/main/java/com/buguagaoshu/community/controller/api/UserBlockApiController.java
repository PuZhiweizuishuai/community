package com.buguagaoshu.community.controller.api;

import com.buguagaoshu.community.dto.ResultDTO;
import com.buguagaoshu.community.exception.CustomizeErrorCode;
import com.buguagaoshu.community.exception.CustomizeException;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.service.UserBlockService;
import com.buguagaoshu.community.service.UserService;
import com.buguagaoshu.community.util.AuthUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 用户拉黑：拉黑后双方的内容与评论互相不可见。
 */
@RestController
@RequestMapping("/api/users/{userId}/block")
public class UserBlockApiController {

    private final UserBlockService userBlockService;

    private final UserService userService;

    public UserBlockApiController(UserBlockService userBlockService, UserService userService) {
        this.userBlockService = userBlockService;
        this.userService = userService;
    }

    /** 当前是否已拉黑该用户（用于个人主页按钮状态） */
    @GetMapping
    public ResultDTO<Map<String, Object>> status(@PathVariable("userId") String userId,
                                                 HttpServletRequest request) {
        User me = AuthUtil.requireUser(request);
        User target = requireTarget(userId);
        return ResultDTO.okOf(Map.of("blocked", userBlockService.isBlocked(me.getId(), target.getId())));
    }

    @PostMapping
    public ResultDTO<Object> block(@PathVariable("userId") String userId, HttpServletRequest request) {
        User me = AuthUtil.requireUser(request);
        User target = requireTarget(userId);
        userBlockService.block(me.getId(), target.getId());
        return ResultDTO.okOf();
    }

    @DeleteMapping
    public ResultDTO<Object> unblock(@PathVariable("userId") String userId, HttpServletRequest request) {
        User me = AuthUtil.requireUser(request);
        User target = requireTarget(userId);
        userBlockService.unblock(me.getId(), target.getId());
        return ResultDTO.okOf();
    }

    private User requireTarget(String userId) {
        User target = userService.selectUserByUserId(userId);
        if (target == null) {
            throw new CustomizeException(CustomizeErrorCode.NOT_FOUND);
        }
        return target;
    }
}
