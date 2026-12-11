package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.component.UserBatchLoader;
import com.buguagaoshu.community.dto.QuestionContentDto;
import com.buguagaoshu.community.dto.ReviewDetailDto;
import com.buguagaoshu.community.enums.NotificationTypeEnum;
import com.buguagaoshu.community.exception.CustomizeErrorCode;
import com.buguagaoshu.community.exception.CustomizeException;
import com.buguagaoshu.community.mapper.CommentMapper;
import com.buguagaoshu.community.mapper.ContentReviewLogMapper;
import com.buguagaoshu.community.mapper.QuestionMapper;
import com.buguagaoshu.community.mapper.TagClassMapper;
import com.buguagaoshu.community.model.Comment;
import com.buguagaoshu.community.model.ContentReviewLog;
import com.buguagaoshu.community.model.Question;
import com.buguagaoshu.community.model.TagClass;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.service.CommentService;
import com.buguagaoshu.community.service.NotificationService;
import com.buguagaoshu.community.service.QuestionContentService;
import com.buguagaoshu.community.service.SensitiveWordService;
import com.buguagaoshu.community.service.SiteCacheService;
import com.buguagaoshu.community.service.TagClassService;
import com.buguagaoshu.community.service.TopicService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReviewServiceImplTest {

    private QuestionMapper questionMapper;
    private CommentMapper commentMapper;
    private TagClassMapper tagClassMapper;
    private ContentReviewLogMapper reviewLogMapper;
    private CommentService commentService;
    private TagClassService tagClassService;
    private NotificationService notificationService;
    private SiteCacheService siteCache;
    private TopicService topicService;
    private QuestionContentService questionContentService;
    private UserBatchLoader userBatchLoader;
    private SensitiveWordService sensitiveWordService;
    private ReviewServiceImpl service;

    private final User admin = user(99);
    private final User author = user(7);

    @BeforeEach
    void setUp() {
        questionMapper = mock(QuestionMapper.class);
        commentMapper = mock(CommentMapper.class);
        tagClassMapper = mock(TagClassMapper.class);
        reviewLogMapper = mock(ContentReviewLogMapper.class);
        commentService = mock(CommentService.class);
        tagClassService = mock(TagClassService.class);
        notificationService = mock(NotificationService.class);
        siteCache = mock(SiteCacheService.class);
        topicService = mock(TopicService.class);
        questionContentService = mock(QuestionContentService.class);
        userBatchLoader = mock(UserBatchLoader.class);
        sensitiveWordService = mock(SensitiveWordService.class);
        // 列表与详情要装配作者信息，默认返回空映射避免 NPE
        when(userBatchLoader.loadUsers(any())).thenReturn(Map.of());
        service = new ReviewServiceImpl(questionMapper, commentMapper, tagClassMapper,
                reviewLogMapper, commentService, tagClassService, notificationService,
                questionContentService, userBatchLoader, siteCache, topicService, sensitiveWordService,
                new com.buguagaoshu.community.component.SensitiveScanCache(
                        30_000L, 8_000, 64, System::currentTimeMillis));
    }

    @Test
    void approvingQuestionPublishesContentAndNotifiesAuthor() {
        Question question = question(10, 7, "Java");
        when(questionMapper.selectOneById(10L)).thenReturn(question);
        when(questionMapper.approveReview(eq(10L), eq(99L), anyLong())).thenReturn(1);

        service.approve("question", 10, admin);

        // 审核通过后才计入话题讨论数，并通知作者
        verify(tagClassService).updateTalkCount(5L, 1);
        verify(notificationService).createSystemNotification(eq(7L), eq(99L), eq(10L), eq(-1L),
                eq(NotificationTypeEnum.REVIEW_QUESTION_PASS.getType()), anyString());
        verify(reviewLogMapper).insertSelective(any(ContentReviewLog.class));
        verify(siteCache).invalidate(SiteCacheService.HOME);
    }

    @Test
    void approvingHandledQuestionIsRejectedWithoutSideEffects() {
        when(questionMapper.selectOneById(10L)).thenReturn(question(10, 7, "Java"));
        // 并发审核时只有第一个请求能更新成功
        when(questionMapper.approveReview(eq(10L), eq(99L), anyLong())).thenReturn(0);

        CustomizeException e = assertThrows(CustomizeException.class,
                () -> service.approve("question", 10, admin));

        assertEquals(CustomizeErrorCode.REVIEW_ALREADY_HANDLED.getCode(), e.getCode());
        verify(tagClassService, never()).updateTalkCount(anyLong(), anyInt());
        verify(notificationService, never()).createSystemNotification(anyLong(), anyLong(), anyLong(), anyLong(),
                anyInt(), anyString());
    }

    @Test
    void rejectingWithoutReasonIsRejected() {
        CustomizeException e = assertThrows(CustomizeException.class,
                () -> service.reject("question", 10, "   ", "请补充说明", admin));

        assertEquals(CustomizeErrorCode.REVIEW_REASON_REQUIRED.getCode(), e.getCode());
        verify(questionMapper, never()).rejectReview(anyLong(), anyString(), anyString(), anyLong(), anyLong());
    }

    @Test
    void rejectingQuestionStoresReasonAndNotifiesAuthor() {
        Question question = question(10, 7, "Java");
        when(questionMapper.selectOneById(10L)).thenReturn(question);
        when(questionMapper.rejectReview(eq(10L), eq("内容不符合规范"), eq("请补充来源"),
                eq(99L), anyLong())).thenReturn(1);

        service.reject("question", 10, "内容不符合规范", "请补充来源", admin);

        verify(notificationService).createSystemNotification(eq(7L), eq(99L), eq(10L), eq(-1L),
                eq(NotificationTypeEnum.REVIEW_QUESTION_REJECT.getType()),
                org.mockito.ArgumentMatchers.contains("内容不符合规范"));
        ArgumentCaptor<ContentReviewLog> log = ArgumentCaptor.forClass(ContentReviewLog.class);
        verify(reviewLogMapper).insertSelective(log.capture());
        assertEquals("question", log.getValue().getTargetType());
        assertEquals("内容不符合规范", log.getValue().getReason());
    }

    @Test
    void approvingCommentRunsPublishSideEffects() {
        Comment comment = comment(20, 7, 0);
        when(commentMapper.selectOneById(20L)).thenReturn(comment);
        when(commentMapper.approveReview(eq(20L), eq(99L), anyLong())).thenReturn(1);

        service.approve("comment", 20, admin);

        // 评论计数与回复通知统一由 publishApprovedComment 执行
        verify(commentService).publishApprovedComment(comment);
        verify(notificationService).createSystemNotification(eq(7L), eq(99L), eq(10L), eq(20L),
                eq(NotificationTypeEnum.REVIEW_COMMENT_PASS.getType()), anyString());
        verify(siteCache).invalidate(SiteCacheService.HOME);
    }

    @Test
    void resubmittingCommentRequiresOwner() {
        Comment comment = comment(20, 7, 2);
        when(commentMapper.selectOneById(20L)).thenReturn(comment);

        CustomizeException e = assertThrows(CustomizeException.class,
                () -> service.resubmitComment(20, "修改后的内容", user(8)));

        assertEquals(CustomizeErrorCode.FORBIDDEN.getCode(), e.getCode());
        verify(commentMapper, never()).resubmitReview(anyLong(), anyLong(), anyString(), anyLong());
    }

    @Test
    void resubmittingRejectedCommentReentersReview() {
        Comment comment = comment(20, 7, 2);
        when(commentMapper.selectOneById(20L)).thenReturn(comment);
        when(commentMapper.resubmitReview(eq(20L), eq(7L), eq("修改后的内容"), anyLong())).thenReturn(1);

        service.resubmitComment(20, " 修改后的内容 ", author);

        verify(notificationService).createSystemNotification(eq(7L), eq(7L), eq(10L), eq(20L),
                eq(NotificationTypeEnum.REVIEW_COMMENT_PENDING.getType()), anyString());
        verify(reviewLogMapper).insertSelective(any(ContentReviewLog.class));
    }

    @Test
    void approvingUnpublishedCommentIsBlockedWhenAlreadyHandled() {
        when(commentMapper.selectOneById(20L)).thenReturn(comment(20, 7, 0));
        when(commentMapper.approveReview(eq(20L), eq(99L), anyLong())).thenReturn(0);

        assertThrows(CustomizeException.class, () -> service.approve("comment", 20, admin));
        verify(commentService, never()).publishApprovedComment(any(Comment.class));
    }

    @Test
    void approvingTopicDelegatesToTopicServiceAndWritesLog() {
        when(tagClassMapper.selectOneById(30L)).thenReturn(topic(30));

        service.approve("topic", 30, admin);

        verify(topicService).reviewTopic(30, true, null, admin);
        ArgumentCaptor<ContentReviewLog> log = ArgumentCaptor.forClass(ContentReviewLog.class);
        verify(reviewLogMapper).insertSelective(log.capture());
        assertEquals("topic", log.getValue().getTargetType());
    }

    @Test
    void rejectingTopicUsesReasonAndWritesLog() {
        when(tagClassMapper.selectOneById(30L)).thenReturn(topic(30));

        service.reject("topic", 30, "话题简介不符合规范", null, admin);

        verify(topicService).reviewTopic(30, false, "话题简介不符合规范", admin);
        ArgumentCaptor<ContentReviewLog> log = ArgumentCaptor.forClass(ContentReviewLog.class);
        verify(reviewLogMapper).insertSelective(log.capture());
        assertEquals("topic", log.getValue().getTargetType());
        assertEquals("话题简介不符合规范", log.getValue().getReason());
    }

    @Test
    void questionDetailMarksSensitiveWordsPerSegment() {
        when(questionMapper.selectOneById(10L)).thenReturn(question(10, 7, "Java"));
        QuestionContentDto segment = new QuestionContentDto();
        segment.setContent("这里有测试词");
        when(questionContentService.visibleContents(eq(10L), eq(7L), isNull(), eq(true)))
                .thenReturn(List.of(segment));
        when(sensitiveWordService.findAll(anyString()))
                .thenAnswer(inv -> {
                    String text = inv.getArgument(0, String.class);
                    return text != null && text.contains("测试") ? List.of("测试") : List.of();
                });

        ReviewDetailDto dto = service.detail("question", 10);

        // 标题与正文都参与检测：标题不含命中词，段落 1 命中并单独标注
        assertEquals(List.of("测试"), dto.getItem().getSensitiveWords());
        assertEquals(List.of("测试"), dto.getContents().get(0).getSensitiveWords());
    }

    @Test
    void questionDetailWithoutHitsReturnsEmptyList() {
        when(questionMapper.selectOneById(10L)).thenReturn(question(10, 7, "Java"));
        when(questionContentService.visibleContents(eq(10L), eq(7L), isNull(), eq(true)))
                .thenReturn(List.of());

        ReviewDetailDto dto = service.detail("question", 10);

        assertEquals(0, dto.getItem().getSensitiveWords().size());
    }

    private static TagClass topic(long id) {
        TagClass topic = new TagClass();
        topic.setId(id);
        topic.setTitle("待审核话题");
        topic.setSimpleDesc("话题简介");
        topic.setType(1);
        topic.setStatus(0);
        topic.setReviewStatus(0);
        topic.setCreateTime(1L);
        return topic;
    }

    private static Question question(long id, long userId, String tag) {
        Question question = new Question();
        question.setQuestionId(id);
        question.setUserId(userId);
        question.setTopicId(5L);
        question.setTag(tag);
        question.setTitle("待审核问题");
        question.setStatus(1);
        question.setReviewStatus(0);
        question.setCreateTime(1L);
        return question;
    }

    private static Comment comment(long id, long commentator, int reviewStatus) {
        Comment comment = new Comment();
        comment.setCommentId(id);
        comment.setQuestionId(10L);
        comment.setCommentator(commentator);
        comment.setContent("待审核评论");
        comment.setStatus(1);
        comment.setReviewStatus(reviewStatus);
        comment.setCreateTime(1L);
        comment.setModifiedTime(1L);
        return comment;
    }

    private static User user(long id) {
        User user = new User();
        user.setId(id);
        user.setUserName("用户" + id);
        return user;
    }
}
