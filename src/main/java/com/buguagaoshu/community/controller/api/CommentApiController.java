package com.buguagaoshu.community.controller.api;

import com.buguagaoshu.community.annotation.RequirePermission;
import com.buguagaoshu.community.component.ContentGuardService;
import com.buguagaoshu.community.constant.PermissionCodes;
import com.buguagaoshu.community.dto.CommentCreateDto;
import com.buguagaoshu.community.dto.CommentDto;
import com.buguagaoshu.community.dto.CommentEditDto;
import com.buguagaoshu.community.dto.CommentTopDto;
import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.dto.QuestionAccessDto;
import com.buguagaoshu.community.dto.ResultDTO;
import com.buguagaoshu.community.exception.CustomizeErrorCode;
import com.buguagaoshu.community.exception.CustomizeException;
import com.buguagaoshu.community.mapper.CommentMapper;
import com.buguagaoshu.community.mapper.QuestionMapper;
import com.buguagaoshu.community.model.Comment;
import com.buguagaoshu.community.model.Question;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.service.CommentService;
import com.buguagaoshu.community.service.QuestionAccessService;
import com.buguagaoshu.community.service.SiteCacheService;
import com.buguagaoshu.community.service.UserBlockService;
import com.buguagaoshu.community.util.AuthUtil;
import com.buguagaoshu.community.captcha.CaptchaUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;

import static com.buguagaoshu.community.dto.ResultDTO.okOf;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-08-31 14:22
 */
@RestController
@Slf4j
public class CommentApiController {
    private final CommentService commentService;
    private final SiteCacheService siteCache;
    private final QuestionMapper questionMapper;
    private final CommentMapper commentMapper;
    private final QuestionAccessService questionAccessService;
    private final ContentGuardService contentGuardService;
    private final UserBlockService userBlockService;

    @Autowired
    public CommentApiController(CommentService commentService, SiteCacheService siteCache,
                                QuestionMapper questionMapper, CommentMapper commentMapper,
                                QuestionAccessService questionAccessService,
                                ContentGuardService contentGuardService,
                                UserBlockService userBlockService) {
        this.commentService = commentService;
        this.siteCache = siteCache;
        this.questionMapper = questionMapper;
        this.commentMapper = commentMapper;
        this.questionAccessService = questionAccessService;
        this.contentGuardService = contentGuardService;
        this.userBlockService = userBlockService;
    }


    @PostMapping("/api/comment")
    @RequirePermission(PermissionCodes.CONTENT_COMMENT_CREATE)
    public ResultDTO<CommentDto> insertComment(@Valid @RequestBody CommentCreateDto commentDto,
                                               HttpServletRequest request) {
        User user = AuthUtil.requireUser(request);
        // 检查验证码（校验即清除）
        if (!CaptchaUtil.ver(commentDto.getCaptcha(), request)) {
            return ResultDTO.errorOf(CustomizeErrorCode.SIGN_IN_CAPTCHA_ERROR);
        }
        Question question = questionMapper.selectQuestionById(commentDto.getQuestionId(), 1);
        if (question == null) {
            throw new CustomizeException(CustomizeErrorCode.QUESTION_NOT_FOUND);
        }
        requireQuestionContent(question, request);
        // 评论频率限制：新用户阈值更严，管理员不受限制
        contentGuardService.checkCommentRate(user);

        Comment comment = new Comment();
        comment.setQuestionId(commentDto.getQuestionId());
        comment.setParentId(commentDto.getParentId());
        comment.setType(commentDto.getType());
        comment.setCommentator(user.getId());
        comment.setContent(commentDto.getContent().trim());
        comment.setCreateTime(System.currentTimeMillis());
        comment.setModifiedTime(System.currentTimeMillis());

        CommentDto created = commentService.insertComment(comment);
        // 评论数变化会影响首页列表与热门排序
        siteCache.invalidate(SiteCacheService.HOME);
        return okOf(created);
    }

    @GetMapping("/api/twoLevelComment/{commentId}")
    public ResultDTO<PaginationDto<CommentDto>> backTwoLevelComment(
            @PathVariable("commentId") String commentId,
            @RequestParam(value = "page", defaultValue = "1") String page,
            @RequestParam(value = "size", defaultValue = "10") String size,
            HttpServletRequest request) {
        long id;
        try {
            id = Long.parseLong(commentId);
        } catch (NumberFormatException e) {
            throw new CustomizeException(CustomizeErrorCode.COMMENT_NOT_FOUND);
        }
        Comment comment = commentMapper.selectOneById(id);
        if (comment == null) {
            throw new CustomizeException(CustomizeErrorCode.COMMENT_NOT_FOUND);
        }
        Question question = questionMapper.selectQuestionById(comment.getQuestionId(), 1);
        if (question == null) {
            throw new CustomizeException(CustomizeErrorCode.QUESTION_NOT_FOUND);
        }
        requireQuestionContent(question, request);
        User viewer = AuthUtil.currentUser(request);
        return ResultDTO.okOf(commentService.getTwoLevelCommentByParent(commentId, page, size,
                viewer == null ? null : viewer.getId()));
    }

    /** 评论读写前统一校验问题内容权限，防止通过评论 ID 绕过话题/登录可见限制 */
    private void requireQuestionContent(Question question, HttpServletRequest request) {
        User viewer = AuthUtil.currentUser(request);
        QuestionAccessDto access = questionAccessService.resolve(question,
                viewer, AuthUtil.currentAdmin(request));
        if (!access.visible()) {
            throw new CustomizeException(CustomizeErrorCode.QUESTION_NOT_FOUND);
        }
        if (access.loginRequired()) {
            throw new CustomizeException(CustomizeErrorCode.LOGIN_REQUIRED);
        }
        if (!access.canViewContent()) {
            throw new CustomizeException(CustomizeErrorCode.QUESTION_NOT_FOUND);
        }
        // 拉黑后双方内容互相不可见：评论接口同样按不存在处理
        if (viewer != null && viewer.getId() != question.getUserId()
                && AuthUtil.currentAdmin(request) == null
                && userBlockService.isBlockedEitherWay(viewer.getId(), question.getUserId())) {
            throw new CustomizeException(CustomizeErrorCode.QUESTION_NOT_FOUND);
        }
    }

    /**
     * 作者限时编辑自己的评论（创建后 5 分钟内）。所有权与时间窗校验在服务层，
     * 审核开启时编辑后重新进入审核队列。
     */
    @PutMapping("/api/comment/{commentId}")
    public ResultDTO<CommentDto> editComment(@PathVariable("commentId") @Positive(message = "评论 ID 不合法") long commentId,
                                             @Valid @RequestBody CommentEditDto body,
                                             HttpServletRequest request) {
        User user = AuthUtil.requireUser(request);
        CommentDto edited = commentService.editOwnComment(commentId, body.getContent(), user);
        siteCache.invalidate(SiteCacheService.HOME);
        return okOf(edited);
    }

    /**
     * 置顶 / 取消置顶一级评论。
     *
     * <p>权限：帖子作者本人，或拥有 {@code admin:comment} 权限的管理员。
     * 放在用户侧路径下（而不是 /api/admin）是因为作者本人也需要用；
     * 管理员身份在这里换算成 {@code moderator} 传给服务层，服务层只负责业务规则（一级评论、置顶上限）。
     */
    @PutMapping("/api/comment/{commentId}/top")
    public ResultDTO<CommentDto> topComment(
            @PathVariable("commentId") @Positive(message = "评论 ID 不合法") long commentId,
            @Valid @RequestBody CommentTopDto body,
            HttpServletRequest request) {
        User user = AuthUtil.requireUser(request);
        boolean moderator = AuthUtil.hasPermission(user, PermissionCodes.ADMIN_COMMENT);
        return okOf(commentService.setTop(commentId, body.top(), user, moderator));
    }

    /**
     * 作者删除自己的评论（软删除）。所有权由服务层校验，
     * 管理员删除评论走 {@code /api/admin/comments/{id}/delete}。
     */
    @DeleteMapping("/api/comment/{commentId}")
    public ResultDTO<Object> deleteComment(@PathVariable("commentId") @Positive(message = "评论 ID 不合法") long commentId,
                                          HttpServletRequest request) {
        User user = AuthUtil.requireUser(request);
        commentService.deleteOwnComment(commentId, user);
        siteCache.invalidate(SiteCacheService.HOME);
        return ResultDTO.okOf();
    }
}
