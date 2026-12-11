package com.buguagaoshu.community.service;

import com.buguagaoshu.community.dto.CommentDto;
import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.enums.CommentSortTypeEnum;
import com.buguagaoshu.community.model.Comment;
import com.buguagaoshu.community.model.User;

import java.util.List;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-08-25 19:19
 */
public interface CommentService {
    /**
     * 新增评论，返回可直接渲染的评论数据。
     * 开启内容审核时评论先进入待审核状态，不计数、不发回复通知。
     * @param comment 待插入评论
     * @return 带作者信息的评论
     */
    CommentDto insertComment(Comment comment);

    Comment selectCommentByCommentId(long commentId);


    /**
     * 获取该问题下的所有一级评论
     * @param questionId 问题 id
     * @param page 页码
     * @param size 每页显示评论数
     * @param sort 排序方式
     * @return 问题评论列表
     * */
    default PaginationDto<CommentDto> getCommentDtoByQuestionIdForQuestion(
            String questionId, String page, String size, CommentSortTypeEnum commentSortTypeEnum) {
        return getCommentDtoByQuestionIdForQuestion(questionId, page, size, commentSortTypeEnum, null);
    }

    /**
     * 一级评论列表（带访问者）：登录用户看不到被拉黑双方的评论
     *
     * @param viewerId 当前访问者 ID，匿名传 null
     */
    PaginationDto<CommentDto> getCommentDtoByQuestionIdForQuestion(
            String questionId, String page, String size, CommentSortTypeEnum commentSortTypeEnum, Long viewerId);


    /**
     * 分页返回某条一级评论下的回复（二级回复统一归属根评论）
     * @param parentId 根评论 ID
     * @param page 页码
     * @param size 每页显示数量
     * @return 回复分页，没有回复时返回空分页
     * */
    default PaginationDto<CommentDto> getTwoLevelCommentByParent(String parentId, String page, String size) {
        return getTwoLevelCommentByParent(parentId, page, size, null);
    }

    /**
     * 二级回复列表（带访问者）：同样过滤被拉黑双方的内容
     */
    PaginationDto<CommentDto> getTwoLevelCommentByParent(String parentId, String page, String size, Long viewerId);

    /**
     * 审核通过后执行发布副作用：问题/根评论计数 +1，并向被回复人发送回复通知。
     * 由审核服务在通过审核时调用；审核关闭时由 insertComment 直接调用。
     * @param comment 已通过审核的评论
     */
    void publishApprovedComment(Comment comment);

    /**
     * 作者删除自己的评论（软删除）。
     *
     * <p>删除后：已通过审核的评论回退问题/根评论的回复数；待审核或被驳回的评论
     * 本来就没有计数，直接置为删除状态即可。所有权校验在服务层完成。
     *
     * @param commentId 评论 ID
     * @param user      当前登录用户
     */
    void deleteOwnComment(long commentId, User user);

    /**
     * 作者限时编辑自己的评论。
     *
     * <p>只允许创建后 5 分钟内修改；站点开启审核时，编辑后重新进入待审核队列，
     * 防止「先发合规内容，通过后再改成违规内容」。
     *
     * @param commentId 评论 ID
     * @param content   新内容
     * @param user      当前登录用户
     * @return 编辑后的评论（含最新审核状态）
     */
    CommentDto editOwnComment(long commentId, String content, User user);

    /**
     * 置顶 / 取消置顶一条一级评论。
     *
     * <p>权限：帖子作者本人，或拥有 {@code admin:comment} 权限的管理员（{@code moderator=true}）。
     * 每条内容最多置顶 {@link #MAX_TOP_COMMENTS} 条，防止整页都是置顶。
     *
     * @param commentId 评论 ID
     * @param top       true 置顶，false 取消
     * @param operator  当前登录用户
     * @param moderator 调用方是否已确认具备管理员权限
     * @return 更新后的评论
     */
    CommentDto setTop(long commentId, boolean top, User operator, boolean moderator);

    /** 每条内容最多置顶的评论数 */
    int MAX_TOP_COMMENTS = 3;
}
