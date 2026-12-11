package com.buguagaoshu.community.component;

import com.buguagaoshu.community.constant.PermissionCodes;
import com.buguagaoshu.community.exception.CustomizeErrorCode;
import com.buguagaoshu.community.exception.CustomizeException;
import com.buguagaoshu.community.mapper.UserMapper;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.service.SensitiveWordService;
import com.buguagaoshu.community.util.AuthUtil;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 内容反滥用守卫（对应改进建议 10.1）。
 *
 * <p>三道防线：
 * <ol>
 *   <li>发布频率限制：复用 {@link RateLimitService} 的固定窗口计数，新用户阈值更严；</li>
 *   <li>敏感词命中：命中不直接拒绝，而是把内容转入人工审核（机审转人审）；</li>
 *   <li>新手门槛：注册 24 小时内的用户首帖/首评强制进审核，减少小号刷帖成本。</li>
 * </ol>
 */
@Component
public class ContentGuardService {

    /** 新用户判定窗口：注册 24 小时内 */
    private static final long NEW_USER_WINDOW_MILLIS = 24 * 60 * 60 * 1000L;

    private static final Duration POST_WINDOW = Duration.ofMinutes(10);
    private static final Duration COMMENT_WINDOW = Duration.ofMinutes(10);

    /** 正常用户：10 分钟 5 篇帖子、20 条评论 */
    private static final int NORMAL_POST_LIMIT = 5;
    private static final int NORMAL_COMMENT_LIMIT = 20;

    /** 新用户：10 分钟 2 篇帖子、5 条评论 */
    private static final int NEW_USER_POST_LIMIT = 2;
    private static final int NEW_USER_COMMENT_LIMIT = 5;

    private final RateLimitService rateLimitService;

    private final SensitiveWordService sensitiveWordService;

    private final UserMapper userMapper;

    public ContentGuardService(RateLimitService rateLimitService, SensitiveWordService sensitiveWordService,
                               UserMapper userMapper) {
        this.rateLimitService = rateLimitService;
        this.sensitiveWordService = sensitiveWordService;
        this.userMapper = userMapper;
    }

    /**
     * 强制进入人工审核的原因
     */
    public enum ForceReview {
        /** 无需额外审核，按站点审核开关决定 */
        NONE,
        /** 命中敏感词 */
        SENSITIVE_WORD,
        /** 注册 24 小时内的新用户 */
        NEW_USER
    }

    /** 发帖频率限制：管理员不受限制，避免影响运营与审核工作 */
    public void checkQuestionRate(User user) {
        if (user == null || isPrivileged(user)) {
            return;
        }
        int limit = isNewUser(user) ? NEW_USER_POST_LIMIT : NORMAL_POST_LIMIT;
        if (!rateLimitService.tryAcquire("post:question:" + user.getId(), limit, POST_WINDOW)) {
            throw new CustomizeException(CustomizeErrorCode.POST_TOO_FREQUENT.getCode(),
                    isNewUser(user)
                            ? "新账号发帖过于频繁，请稍后再试（每 10 分钟最多 " + limit + " 篇）"
                            : "发帖过于频繁，请稍后再试（每 10 分钟最多 " + limit + " 篇）");
        }
    }

    /** 评论频率限制 */
    public void checkCommentRate(User user) {
        if (user == null || isPrivileged(user)) {
            return;
        }
        int limit = isNewUser(user) ? NEW_USER_COMMENT_LIMIT : NORMAL_COMMENT_LIMIT;
        if (!rateLimitService.tryAcquire("post:comment:" + user.getId(), limit, COMMENT_WINDOW)) {
            throw new CustomizeException(CustomizeErrorCode.POST_TOO_FREQUENT.getCode(),
                    isNewUser(user)
                            ? "新账号评论过于频繁，请稍后再试（每 10 分钟最多 " + limit + " 条）"
                            : "评论过于频繁，请稍后再试（每 10 分钟最多 " + limit + " 条）");
        }
    }

    /**
     * 是否需要强制人工审核：先看敏感词，再看新手门槛。
     */
    public ForceReview decideReview(long userId, String... texts) {
        if (texts != null) {
            for (String text : texts) {
                if (sensitiveWordService.contains(text)) {
                    return ForceReview.SENSITIVE_WORD;
                }
            }
        }
        if (isNewUser(userId)) {
            return ForceReview.NEW_USER;
        }
        return ForceReview.NONE;
    }

    /** 注册未满 24 小时的新用户 */
    public boolean isNewUser(User user) {
        if (user == null || user.getCreationTime() <= 0) {
            return false;
        }
        return System.currentTimeMillis() - user.getCreationTime() < NEW_USER_WINDOW_MILLIS;
    }

    /** 服务层只能拿到用户 ID，这里按主键补一次注册时间查询 */
    public boolean isNewUser(long userId) {
        if (userId <= 0) {
            return false;
        }
        Long creationTime = userMapper.selectCreationTime(userId);
        if (creationTime == null || creationTime <= 0) {
            return false;
        }
        return System.currentTimeMillis() - creationTime < NEW_USER_WINDOW_MILLIS;
    }

    /** 命中敏感词时给作者的说明文案 */
    public String sensitiveWordHint() {
        return "内容命中敏感词，已自动转入人工审核，通过后会自动公开展示";
    }

    /** 新用户强制审核时给作者的说明文案 */
    public String newUserHint() {
        return "新注册账号的内容需先经过人工审核，通过后会自动公开展示";
    }

    private boolean isPrivileged(User user) {
        return AuthUtil.hasPermission(user, PermissionCodes.ADMIN_ACCESS);
    }
}
