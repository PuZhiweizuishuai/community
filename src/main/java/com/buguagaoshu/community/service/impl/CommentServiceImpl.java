package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.component.ContentGuardService;
import com.buguagaoshu.community.component.UserBatchLoader;
import com.buguagaoshu.community.dto.CommentDto;
import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.enums.CommentSortTypeEnum;
import com.buguagaoshu.community.enums.CommentTypeEnum;
import com.buguagaoshu.community.enums.NotificationStatusEnum;
import com.buguagaoshu.community.enums.NotificationTypeEnum;
import com.buguagaoshu.community.enums.ReviewStatusEnum;
import com.buguagaoshu.community.exception.CustomizeErrorCode;
import com.buguagaoshu.community.exception.CustomizeException;
import com.buguagaoshu.community.mapper.CommentMapper;
import com.buguagaoshu.community.mapper.NotificationMapper;
import com.buguagaoshu.community.mapper.QuestionMapper;
import com.buguagaoshu.community.model.*;
import com.buguagaoshu.community.service.CommentService;
import com.buguagaoshu.community.service.NotificationService;
import com.buguagaoshu.community.service.SiteCacheService;
import com.buguagaoshu.community.service.SystemConfigService;
import com.buguagaoshu.community.service.UserBlockService;
import com.buguagaoshu.community.util.NotificationTextUtil;
import com.buguagaoshu.community.util.NumberUtils;
import com.buguagaoshu.community.util.StringUtil;
import com.mybatisflex.core.query.QueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.buguagaoshu.community.model.table.CommentTableDef.COMMENT;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-08-25 19:19
 */
@Service
@Slf4j
public class CommentServiceImpl implements CommentService {
    private final CommentMapper commentMapper;

    private final QuestionMapper questionMapper;

    private final NotificationMapper notificationMapper;

    private final NotificationService notificationService;

    private final UserBatchLoader userBatchLoader;

    private final SystemConfigService systemConfigService;

    private final SiteCacheService siteCache;

    private final ContentGuardService contentGuardService;

    private final UserBlockService userBlockService;

    /** 一级评论 total 缓存时长：评论数短暂滞后不影响翻页 */
    private static final long COUNT_CACHE_MILLIS = 30_000L;

    /** 评论可编辑窗口：创建后 5 分钟内 */
    private static final long COMMENT_EDIT_WINDOW_MILLIS = 5 * 60 * 1000L;

    /** 与 CommentCreateDto 的 @Size(max = 5000) 保持一致 */
    private static final int MAX_COMMENT_LENGTH = 5000;

    /**
     * 热门排序候选集上限：BEST_LIKE / BEST_COMMENT 按计数列排序无法走索引（filesort），
     * 改为取最近 N 条一级评论后在内存排序，避免全量排序拖垮热点帖子。
     */
    private static final int HOT_SORT_CANDIDATE_LIMIT = 500;


    @Autowired
    public CommentServiceImpl(CommentMapper commentMapper, QuestionMapper questionMapper,
                              NotificationMapper notificationMapper, NotificationService notificationService,
                              UserBatchLoader userBatchLoader, SystemConfigService systemConfigService,
                              SiteCacheService siteCache, ContentGuardService contentGuardService,
                              UserBlockService userBlockService) {
        this.commentMapper = commentMapper;
        this.questionMapper = questionMapper;
        this.notificationMapper = notificationMapper;
        this.notificationService = notificationService;
        this.userBatchLoader = userBatchLoader;
        this.systemConfigService = systemConfigService;
        this.siteCache = siteCache;
        this.contentGuardService = contentGuardService;
        this.userBlockService = userBlockService;
    }


    /**
     * @Transactional spring 事务注解
     * 插入评论：审核开启时先进入待审核区，通过后才计数并通知被回复人
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CommentDto insertComment(Comment comment) {
        if (comment.getParentId() <= 0) {
            throw new CustomizeException(CustomizeErrorCode.TARGET_PARAM_NOT_FOUND);
        }
        if (!CommentTypeEnum.isExist(comment.getType())) {
            throw new CustomizeException(CustomizeErrorCode.TYPE_PARAM_WRONG);
        }

        Question question = questionMapper.selectQuestionById(comment.getQuestionId(), 1);
        if (question == null) {
            throw new CustomizeException(CustomizeErrorCode.QUESTION_NOT_FOUND);
        }
        // 未公开的问题不允许继续产生评论，避免绕过审核在待审帖子下互动
        if (question.getReviewStatus() != ReviewStatusEnum.APPROVED.getStatus()) {
            throw new CustomizeException(CustomizeErrorCode.CONTENT_UNDER_REVIEW);
        }

        // 机审转人审：命中敏感词或新用户首评时，即使站点关闭审核也强制进入待审队列
        ContentGuardService.ForceReview forceReview = contentGuardService.decideReview(
                comment.getCommentator(), comment.getContent());
        boolean reviewRequired = systemConfigService.isReviewEnabled()
                || forceReview != ContentGuardService.ForceReview.NONE;
        comment.setReviewStatus(reviewRequired
                ? ReviewStatusEnum.PENDING.getStatus() : ReviewStatusEnum.APPROVED.getStatus());
        // 回复链路只加载一次目标与根评论，后续计数/通知直接复用内存对象
        Comment target = null;
        Comment root = null;
        if (CommentTypeEnum.COMMENT.getType().equals(comment.getType())) {
            target = selectCommentByCommentId(comment.getParentId());
            if (target == null || target.getQuestionId() != question.getQuestionId()) {
                throw new CustomizeException(CustomizeErrorCode.COMMENT_NOT_FOUND);
            }
            root = resolveRootComment(target);
            if (root == null || root.getType() != CommentTypeEnum.QUESTION.getType()) {
                throw new CustomizeException(CustomizeErrorCode.COMMENT_NOT_FOUND);
            }
            comment.setParentCommentId(root.getCommentId());
            comment.setParentId(target.getCommentId());
        } else {
            if (comment.getParentId() != question.getQuestionId()) {
                throw new CustomizeException(CustomizeErrorCode.QUESTION_NOT_FOUND);
            }
            comment.setParentCommentId(-1);
        }
        commentMapper.insertComment(comment);
        // 数据库默认 status=1，内存对象同步该值，避免直接组装 DTO 时状态为 0
        comment.setStatus(1);

        if (reviewRequired) {
            notifyReviewSubmitted(comment, forceReview);
        } else {
            publishApprovedComment(comment, question, target, root);
        }

        return toCommentDtos(List.of(comment)).get(0);
    }

    /**
     * 审核通过后的发布副作用：问题最后活跃时间、问题/根评论回复数、回复通知。
     * 该方法只应在评论真正公开时调用一次（审核关闭时插入后立即调用，审核开启时审核通过后调用）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publishApprovedComment(Comment comment) {
        Question question = questionMapper.selectQuestionById(comment.getQuestionId(), 1);
        if (question == null) {
            return;
        }
        Comment target = null;
        Comment root = null;
        if (comment.getType() == CommentTypeEnum.COMMENT.getType()) {
            root = selectCommentByCommentId(comment.getParentCommentId());
            target = selectCommentByCommentId(comment.getParentId());
        }
        publishApprovedComment(comment, question, target, root);
    }

    /** 发布副作用内部实现：question/target/root 由调用方预先加载，避免重复 SELECT */
    private void publishApprovedComment(Comment comment, Question question, Comment target, Comment root) {
        // 新评论会改变问题的最后活跃时间与回复总数
        questionMapper.alterQuestionAlterTime(System.currentTimeMillis(), comment.getQuestionId());
        Question countUpdate = new Question();
        countUpdate.setQuestionId(question.getQuestionId());
        countUpdate.setCommentCount(1);
        questionMapper.updateQuestionCommentCount(countUpdate);

        if (comment.getType() == CommentTypeEnum.COMMENT.getType()) {
            // 只累加根评论的回复数；二级评论不再承载回复计数
            if (root != null) {
                Comment rootCount = new Comment();
                rootCount.setCommentId(root.getCommentId());
                rootCount.setCommentCount(1);
                commentMapper.updateCommentCount(rootCount);
            }
            if (target != null) {
                createNotification(comment, target.getCommentator(), "",
                        NotificationTextUtil.shortText(comment.getContent(), 120),
                        NotificationTypeEnum.REPLY_COMMENT, question.getQuestionId(), target.getCommentId());
            }
        } else {
            // 记下这条评论的 id：消息中心里「回复他」才能挂在他的评论下，对方也能收到回复通知
            createNotification(comment, question.getUserId(), "",
                    NotificationTextUtil.shortText(comment.getContent(), 120),
                    NotificationTypeEnum.REPLY_QUESTION, question.getQuestionId(), comment.getCommentId());
        }
        // @提及：评论正文里被点名的用户同样收到提醒
        notificationService.notifyMentions(question.getQuestionId(), comment.getCommentId(),
                comment.getCommentator(), comment.getContent());
    }

    /**
     * 评论进入审核区时给作者一条系统消息，解释为什么暂时看不到自己的评论。
     * 标题是「你的评论已提交审核」，详情只留评论摘要，不再复述标题。
     */
    private void notifyReviewSubmitted(Comment comment, ContentGuardService.ForceReview forceReview) {
        String content;
        if (forceReview == ContentGuardService.ForceReview.SENSITIVE_WORD) {
            content = contentGuardService.sensitiveWordHint();
        } else if (forceReview == ContentGuardService.ForceReview.NEW_USER) {
            content = contentGuardService.newUserHint();
        } else {
            content = "通过审核后会自动公开展示：" + NotificationTextUtil.shortText(comment.getContent(), 120);
        }
        notificationService.createSystemNotification(comment.getCommentator(), comment.getCommentator(),
                comment.getQuestionId(), comment.getCommentId(),
                NotificationTypeEnum.REVIEW_COMMENT_PENDING.getType(), content);
    }

    /**
     * 向上查找根评论：一次递归查询完成，兼容历史上「回复二级评论」把 parentCommentId
     * 写成二级评论 ID 的数据（递归上限 10 层）。
     */
    private Comment resolveRootComment(Comment comment) {
        return commentMapper.selectRootComment(comment.getCommentId());
    }

    @Override
    public Comment selectCommentByCommentId(long commentId) {
        return commentMapper.selectCommentByCommentId(commentId, 1);
    }

    /**
     * 作者删除自己的评论：软删除 + 计数回退。
     *
     * <p>与管理员删除的区别：不发送「已被管理员删除」通知，仅作者本人可操作。
     * 被删除评论下的二级回复保留（与后台删除行为一致），前端按评论状态过滤展示。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOwnComment(long commentId, User user) {
        Comment comment = commentMapper.selectOneById(commentId);
        if (comment == null || comment.getStatus() != 1) {
            throw new CustomizeException(CustomizeErrorCode.NOT_FOUND.getCode(), "评论不存在或已被删除");
        }
        if (comment.getCommentator() != user.getId()) {
            throw new CustomizeException(CustomizeErrorCode.FORBIDDEN);
        }
        // 条件更新：并发下只有一个请求能把 1 改成 0
        if (commentMapper.alterStatus(commentId, 0, 1) != 1) {
            throw new CustomizeException(CustomizeErrorCode.CONFLICT);
        }
        if (comment.getReviewStatus() == ReviewStatusEnum.APPROVED.getStatus()) {
            adjustCommentCount(comment, -1);
        }
    }

    /**
     * 作者限时编辑评论：只允许创建后 5 分钟内修改，编辑后打上「已编辑」标记。
     *
     * <p>站点开启审核（或命中敏感词 / 新用户）时，编辑后重新进入待审核队列并回退计数，
     * 审核通过时由审核流程重新计数与通知，防止编辑成为绕过审核的后门。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CommentDto editOwnComment(long commentId, String content, User user) {
        String clean = content == null ? "" : content.trim();
        if (clean.isEmpty()) {
            throw new CustomizeException(CustomizeErrorCode.CONTENT_IS_EMPTY);
        }
        if (clean.length() > MAX_COMMENT_LENGTH) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(),
                    "评论内容不能超过 " + MAX_COMMENT_LENGTH + " 个字符");
        }
        Comment comment = commentMapper.selectOneById(commentId);
        if (comment == null || comment.getStatus() != 1) {
            throw new CustomizeException(CustomizeErrorCode.NOT_FOUND.getCode(), "评论不存在或已被删除");
        }
        if (comment.getCommentator() != user.getId()) {
            throw new CustomizeException(CustomizeErrorCode.FORBIDDEN);
        }
        long now = System.currentTimeMillis();
        if (now - comment.getCreateTime() > COMMENT_EDIT_WINDOW_MILLIS) {
            throw new CustomizeException(CustomizeErrorCode.COMMENT_EDIT_EXPIRED);
        }
        if (clean.equals(comment.getContent())) {
            return toCommentDtos(List.of(comment)).get(0);
        }

        boolean wasApproved = comment.getReviewStatus() == ReviewStatusEnum.APPROVED.getStatus();
        ContentGuardService.ForceReview forceReview = contentGuardService.decideReview(user.getId(), clean);
        boolean pending = systemConfigService.isReviewEnabled()
                || forceReview != ContentGuardService.ForceReview.NONE;
        int reviewStatus = pending
                ? ReviewStatusEnum.PENDING.getStatus() : ReviewStatusEnum.APPROVED.getStatus();

        if (commentMapper.updateOwnContent(commentId, user.getId(), clean, now, reviewStatus) != 1) {
            throw new CustomizeException(CustomizeErrorCode.CONFLICT);
        }
        // 已公开评论重新进入审核：先回退计数，审核通过时会重新计数并通知被回复人
        if (wasApproved && pending) {
            adjustCommentCount(comment, -1);
        }
        comment.setContent(clean);
        comment.setModifiedTime(now);
        comment.setEdited(1);
        comment.setReviewStatus(reviewStatus);
        comment.setReviewReason(null);
        comment.setReviewSuggestion(null);

        if (pending) {
            String hint;
            if (forceReview == ContentGuardService.ForceReview.SENSITIVE_WORD) {
                hint = contentGuardService.sensitiveWordHint();
            } else if (forceReview == ContentGuardService.ForceReview.NEW_USER) {
                hint = contentGuardService.newUserHint();
            } else {
                hint = "修改后的内容已提交审核，通过后会重新公开展示："
                        + NotificationTextUtil.shortText(clean, 120);
            }
            notificationService.createSystemNotification(comment.getCommentator(), comment.getCommentator(),
                    comment.getQuestionId(), commentId,
                    NotificationTypeEnum.REVIEW_COMMENT_PENDING.getType(), hint);
        } else {
            notificationService.notifyMentions(comment.getQuestionId(), commentId,
                    comment.getCommentator(), clean);
        }
        return toCommentDtos(List.of(comment)).get(0);
    }

    /**
     * 置顶 / 取消置顶一级评论。
     *
     * <p>权限只给两种人：帖子作者本人、具备 {@code admin:comment} 权限的管理员。
     * 只允许一级评论（回复某条评论的二级回复置顶没有展示意义）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CommentDto setTop(long commentId, boolean top, User operator, boolean moderator) {
        Comment comment = commentMapper.selectOneById(commentId);
        if (comment == null || comment.getStatus() != 1) {
            throw new CustomizeException(CustomizeErrorCode.NOT_FOUND.getCode(), "评论不存在或已被删除");
        }
        if (comment.getType() != CommentTypeEnum.QUESTION.getType()) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(), "只能置顶一级评论");
        }
        Question question = questionMapper.selectQuestionById(comment.getQuestionId(), 1);
        if (question == null) {
            throw new CustomizeException(CustomizeErrorCode.QUESTION_NOT_FOUND);
        }
        if (!moderator && question.getUserId() != operator.getId()) {
            throw new CustomizeException(CustomizeErrorCode.FORBIDDEN);
        }
        // 状态没变化就别写库，避免无意义的 UPDATE 与前端抖动
        if ((comment.getIsTop() == 1) == top) {
            return toCommentDtos(List.of(comment)).get(0);
        }
        if (top && commentMapper.countTopByQuestion(comment.getQuestionId()) >= MAX_TOP_COMMENTS) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(),
                    "每条内容最多置顶 " + MAX_TOP_COMMENTS + " 条评论");
        }
        if (commentMapper.updateTop(commentId, top ? 1 : 0) != 1) {
            throw new CustomizeException(CustomizeErrorCode.CONFLICT);
        }
        comment.setIsTop(top ? 1 : 0);
        return toCommentDtos(List.of(comment)).get(0);
    }

    /** 删除评论后回退计数：问题回复数始终回退，二级回复同时回退根评论的回复数 */
    private void adjustCommentCount(Comment comment, int delta) {
        Question questionUpdate = new Question();
        questionUpdate.setQuestionId(comment.getQuestionId());
        questionUpdate.setCommentCount(delta);
        questionMapper.updateQuestionCommentCount(questionUpdate);

        if (comment.getType() == CommentTypeEnum.COMMENT.getType() && comment.getParentCommentId() > 0) {
            Comment rootUpdate = new Comment();
            rootUpdate.setCommentId(comment.getParentCommentId());
            rootUpdate.setCommentCount(delta);
            commentMapper.updateCommentCount(rootUpdate);
        }
    }

    @Override
    public PaginationDto<CommentDto> getCommentDtoByQuestionIdForQuestion(String questionId, String page, String size, CommentSortTypeEnum commentSortTypeEnum) {
        return getCommentDtoByQuestionIdForQuestion(questionId, page, size, commentSortTypeEnum, null);
    }

    @Override
    public PaginationDto<CommentDto> getCommentDtoByQuestionIdForQuestion(
            String questionId, String page, String size, CommentSortTypeEnum commentSortTypeEnum, Long viewerId) {
        long qId;
        try {
            qId = Long.valueOf(questionId);
        } catch (Exception e) {
            throw new CustomizeException(CustomizeErrorCode.QUESTION_NOT_FOUND);
        }
        Set<Long> hidden = userBlockService.hiddenUserIds(viewerId);
        // 有屏蔽关系时总数必须按访问者实时统计，不能复用公共缓存
        long allCommentNumber = hidden.isEmpty()
                ? countRootComments(qId)
                : commentMapper.selectCountByQuery(excludeHidden(rootCommentCondition(qId), hidden));
        // 计算分页参数
        long[] param = NumberUtils.getPageAndSize(page, size, allCommentNumber);
        List<Comment> comments;
        if (commentSortTypeEnum == CommentSortTypeEnum.BEST_LIKE
                || commentSortTypeEnum == CommentSortTypeEnum.BEST_COMMENT) {
            comments = hotComments(qId, commentSortTypeEnum, param, hidden);
        } else {
            comments = commentMapper.selectListByQuery(
                    excludeHidden(rootCommentQuery(qId, commentSortTypeEnum), hidden)
                            .limit(param[0], param[1]));
        }

        PaginationDto<CommentDto> paginationDto = new PaginationDto<>();
        paginationDto.setData(toCommentDtos(comments));
        paginationDto.setAllCount(allCommentNumber);
        paginationDto.setPagination(param[2], param[3], param[1]);
        return paginationDto;
    }

    /**
     * 屏蔽关系过滤：我拉黑的人 ∪ 拉黑我的人，双方评论互相不可见。
     * 用原生条件拼接，避免为每个访问者生成不同形态的 SQL 缓存。
     */
    private QueryWrapper excludeHidden(QueryWrapper query, Set<Long> hidden) {
        if (hidden == null || hidden.isEmpty()) {
            return query;
        }
        StringBuilder sql = new StringBuilder("commentator not in (");
        Object[] params = new Object[hidden.size()];
        int index = 0;
        for (Long id : hidden) {
            if (index > 0) {
                sql.append(',');
            }
            sql.append('?');
            params[index++] = id;
        }
        sql.append(')');
        return query.and(sql.toString(), params);
    }

    /** 一级评论过滤条件：问题 + 根类型 + 未删除 + 已通过审核 */
    private QueryWrapper rootCommentCondition(long questionId) {
        return QueryWrapper.create()
                .where(COMMENT.QUESTION_ID.eq(questionId))
                .and(COMMENT.TYPE.eq(CommentTypeEnum.QUESTION.getType()))
                .and(COMMENT.STATUS.eq(1))
                .and(COMMENT.REVIEW_STATUS.eq(ReviewStatusEnum.APPROVED.getStatus()));
    }

    /**
     * 一级评论列表查询：置顶评论永远排最前，其余按所选排序，值相同时用时间与 ID 兜底。
     * 置顶数量上限由 {@link #setTop} 控制（最多 3 条），不会把整页挤满。
     */
    private QueryWrapper rootCommentQuery(long questionId, CommentSortTypeEnum sort) {
        QueryWrapper query = rootCommentCondition(questionId);
        switch (sort) {
            case NEW -> query.orderBy(COMMENT.IS_TOP.desc(), COMMENT.CREATE_TIME.desc(), COMMENT.COMMENT_ID.desc());
            case BEST_LIKE -> query.orderBy(COMMENT.IS_TOP.desc(), COMMENT.LIKE_COUNT.desc(),
                    COMMENT.CREATE_TIME.asc(), COMMENT.COMMENT_ID.asc());
            case BEST_COMMENT -> query.orderBy(COMMENT.IS_TOP.desc(), COMMENT.COMMENT_COUNT.desc(),
                    COMMENT.CREATE_TIME.asc(), COMMENT.COMMENT_ID.asc());
            default -> query.orderBy(COMMENT.IS_TOP.desc(), COMMENT.CREATE_TIME.asc(), COMMENT.COMMENT_ID.asc());
        }
        return query;
    }

    /** 一级评论总数：30 秒内复用，避免每次翻页都对全部评论 COUNT */
    private long countRootComments(long questionId) {
        return siteCache.getCount(SiteCacheService.COUNT + "comment:" + questionId, COUNT_CACHE_MILLIS,
                () -> commentMapper.selectCountByQuery(rootCommentCondition(questionId)));
    }

    /**
     * 热门排序：计数列上没有索引，直接 order by 会对该问题下全部评论做 filesort。
     * 改为取最近 {@link #HOT_SORT_CANDIDATE_LIMIT} 条一级评论后内存排序，再按页截取。
     */
    private List<Comment> hotComments(long questionId, CommentSortTypeEnum sort, long[] param, Set<Long> hidden) {
        // 候选集先按置顶再按时间截取：置顶评论条数很少（<=3），这样保证它们一定落在候选里，
        // 不会因为「按点赞排序只取最近 500 条」而把一条很早的置顶评论挤掉
        List<Comment> candidates = new ArrayList<>(commentMapper.selectListByQuery(
                excludeHidden(rootCommentCondition(questionId), hidden)
                        .orderBy(COMMENT.IS_TOP.desc(), COMMENT.CREATE_TIME.desc(), COMMENT.COMMENT_ID.desc())
                        .limit(HOT_SORT_CANDIDATE_LIMIT)));
        Comparator<Comment> comparator = sort == CommentSortTypeEnum.BEST_LIKE
                ? Comparator.comparingLong(Comment::getLikeCount).reversed()
                : Comparator.comparingLong(Comment::getCommentCount).reversed();
        candidates.sort(Comparator.<Comment>comparingInt(Comment::getIsTop).reversed()
                .thenComparing(comparator)
                .thenComparingLong(Comment::getCreateTime)
                .thenComparingLong(Comment::getCommentId));
        int from = (int) Math.min(param[0], candidates.size());
        int to = (int) Math.min(from + param[1], candidates.size());
        return candidates.subList(from, to);
    }

    @Override
    public PaginationDto<CommentDto> getTwoLevelCommentByParent(String parentId, String page, String size) {
        return getTwoLevelCommentByParent(parentId, page, size, null);
    }

    @Override
    public PaginationDto<CommentDto> getTwoLevelCommentByParent(String parentId, String page, String size,
                                                                Long viewerId) {
        long id;
        try {
            id = Long.valueOf(parentId);
        } catch (Exception e) {
            throw new CustomizeException(CustomizeErrorCode.COMMENT_NOT_FOUND);
        }
        Set<Long> hidden = userBlockService.hiddenUserIds(viewerId);
        QueryWrapper query = QueryWrapper.create()
                .where(COMMENT.PARENT_COMMENT_ID.eq(id))
                .and(COMMENT.TYPE.eq(CommentTypeEnum.COMMENT.getType()))
                .and(COMMENT.STATUS.eq(1))
                .and(COMMENT.REVIEW_STATUS.eq(ReviewStatusEnum.APPROVED.getStatus()));
        excludeHidden(query, hidden);
        long allCount = commentMapper.selectCountByQuery(query);
        long[] param = NumberUtils.getPageAndSize(page, size, allCount);
        List<Comment> comments = commentMapper.selectListByQuery(query
                .orderBy(COMMENT.CREATE_TIME.asc(), COMMENT.COMMENT_ID.asc())
                .limit(param[0], param[1]));

        PaginationDto<CommentDto> paginationDto = new PaginationDto<>();
        paginationDto.setData(toCommentDtos(comments));
        paginationDto.setAllCount(allCount);
        paginationDto.setPagination(param[2], param[3], param[1]);
        return paginationDto;
    }

    /**
     * 批量装配评论展示数据：作者信息与「回复 @xxx」的目标用户，避免逐条查询。
     */
    private List<CommentDto> toCommentDtos(List<Comment> comments) {
        if (comments == null || comments.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = comments.stream().map(Comment::getCommentator).collect(Collectors.toSet());

        // 只有回复了二级评论才需要展示 @ 对象：reply 的 parentId 与 parentCommentId 不相等
        Set<Long> targetCommentIds = comments.stream()
                .filter(c -> c.getType() == CommentTypeEnum.COMMENT.getType())
                .filter(c -> c.getParentId() != c.getParentCommentId())
                .map(Comment::getParentId)
                .collect(Collectors.toSet());
        Map<Long, Comment> targetCommentMap = targetCommentIds.isEmpty() ? Map.of()
                : commentMapper.selectListByIds(targetCommentIds).stream()
                        .collect(Collectors.toMap(Comment::getCommentId, Function.identity()));
        targetCommentMap.values().forEach(c -> userIds.add(c.getCommentator()));

        Map<Long, User> userMap = userBatchLoader.loadUsers(userIds, true);
        return comments.stream().map(comment -> {
            CommentDto commentDto = new CommentDto();
            BeanUtils.copyProperties(comment, commentDto);
            commentDto.setUser(userMap.get(comment.getCommentator()));

            if (comment.getType() == CommentTypeEnum.COMMENT.getType()
                    && comment.getParentId() != comment.getParentCommentId()) {
                Comment targetComment = targetCommentMap.get(comment.getParentId());
                User targetUser = targetComment == null ? null : userMap.get(targetComment.getCommentator());
                if (targetUser != null) {
                    commentDto.setTargetName(targetUser.getUserName());
                    commentDto.setTargetUrl("/user/" + targetUser.getId());
                }
            }
            return commentDto;
        }).collect(Collectors.toList());
    }

    /**
     * 创建通知
     */
    private void createNotification(Comment comment, Long receiver, String notifierName,
                                    String commentContent, NotificationTypeEnum notificationType,
                                    Long outerId, Long commentId) {
        if (receiver == comment.getCommentator()) {
            return;
        }
        Notification notification = new Notification();

        // 消息创建时间
        notification.setCreateTime(System.currentTimeMillis());
        // 消息类型
        notification.setType(notificationType.getType());
        // 通知产生点
        notification.setOuterId(outerId);
        // 通知发起人
        notification.setNotifier(comment.getCommentator());
        // 通知状态
        notification.setStatus(NotificationStatusEnum.UNREAD.getStatus());
        // 通知接收人
        notification.setReceiver(receiver);

        // 缓存评论内容
        notification.setCommentContent(commentContent);

        notification.setCommentId(commentId);

        notificationMapper.insertSelective(notification);
    }
}
