package com.buguagaoshu.community.service;

import com.buguagaoshu.community.dto.AdminCommentDetailDto;
import com.buguagaoshu.community.dto.AdminCommentDto;
import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.model.Comment;
import com.buguagaoshu.community.model.Question;
import com.buguagaoshu.community.model.User;

/**
 * 后台评论管理：查看全部评论（含已删除）、评论上下文、删除与恢复。
 */
public interface AdminCommentService {

    /**
     * @param status  -1 全部；1 正常；0 已删除
     * @param keyword 评论内容关键字，可为空
     */
    PaginationDto<AdminCommentDto> listForAdmin(String status, String keyword, String page, String size);

    AdminCommentDetailDto detail(long commentId);

    /**
     * 用调用方已经查到的评论与问题装配详情，避免重复查询；
     * 举报详情等已经批量加载过目标内容的场景使用该重载。
     */
    AdminCommentDetailDto detail(Comment comment, Question question);

    void delete(long commentId, User admin);

    void recover(long commentId, User admin);
}
