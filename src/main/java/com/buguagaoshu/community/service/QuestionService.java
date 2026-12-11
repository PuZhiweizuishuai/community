package com.buguagaoshu.community.service;

import com.buguagaoshu.community.dto.AdminQuestionDetailDto;
import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.dto.QuestionDto;
import com.buguagaoshu.community.dto.QuestionPollCreateDto;
import com.buguagaoshu.community.model.Question;
import com.buguagaoshu.community.model.QuestionContent;
import com.buguagaoshu.community.model.User;

import java.util.List;


/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-08-15 15:51
 */
public interface QuestionService {
    /**
     * 插入或编辑问题，并全量替换内容段落与标签（同一事务）。
     * @param question 问题
     * @param contents 内容段落（1 ~ 3 个，按顺序）
     * @param tagNames 标签名称（≤5，新标签为待审核）
     * @return 结果
     * */
    int createQuestion(Question question, List<QuestionContent> contents, List<String> tagNames,
                       QuestionPollCreateDto poll);

    /** 不带投票的保存（旧调用方式保留） */
    default int createQuestion(Question question, List<QuestionContent> contents, List<String> tagNames) {
        return createQuestion(question, contents, tagNames, null);
    }

    /**
     * @param page 页码
     * @param size 每页显示数量
     * @param tag 标签名称（精确匹配，仅审核通过的标签可命中）
     * @param classification 问题类型 code，0 表示全部
     * @param topicId 话题 ID，null 表示不限
     * @param cursor 游标（非空时走游标分页，忽略 page）
     * 获取问题列表,并添加相应用户信息
     * @return 问题列表
     * */
    PaginationDto<QuestionDto> getSomeQuestionDto(String page, String size, String tag, Integer sort,
                                                  Integer classification, Long topicId, String cursor);


    /**
     * 获取当前用户发布的问题列表
     * @param page 页码
     * @param size 每页显示数量
     * @param id 用户id
     * @return 问题列表
     * */
    PaginationDto<QuestionDto> getQuestionByUserId(String page, String size, long id);

    /**
     * 话题帖子流：置顶优先，其余按最后活跃时间倒序。
     */
    PaginationDto<QuestionDto> getTopicQuestions(long topicId, String page, String size, String tag,
                                                 Integer classification);

    /**
     * 查找问题
     * @param questionId 问题id
     * @return 问题 DTO
     * */
    QuestionDto selectQuestionById(String questionId);

    /**
     * 批量查询问题 DTO（列表列，不含正文），供首页置顶等榜单装配。
     */
    List<QuestionDto> selectQuestionDtosByIds(List<Long> questionIds);

    /**
     * 查找问题
     * @param questionId 问题id
     * @return 问题
     * */
    Question selectQuestionNotDtoById(String questionId);

    /**
     * 阅读数加 1
     * @param questionId 问题 id
     * @return 阅读数加 1
     * */
    int updateQuestionViewCount(long questionId);

    /**
     * 评论数加 1
     * @param question 问题
     * @return 评论数加 1
     * */
    int updateQuestionCommentCount(Question question);


    /**
     * 根据问题标签匹配相关问题
     * @param questionId 问题 id
     * @return 相关问题，问题不存在或已删除时返回空列表
     * */
    List<Question> getRelevantQuestion(String questionId);


    /**
     * 搜索问题。
     *
     * <p>未登录只搜公开话题；登录用户额外包含自己创建、担任吧务或已加入的私有话题内容，
     * 管理员可搜到全部已通过审核话题下的内容。
     *
     * @param search 搜索关键字
     * @param page   页码
     * @param size   大小
     * @param viewer 当前访问者，未登录传 null
     * @return 结果
     * */
    PaginationDto<QuestionDto> searchQuestion(String search, String page, String size, User viewer);


    /**
     * 获取问题列表
     * */
    List<Question> getQuestionListForTag(long page, long size);


    long getAllQuestionCount();

    /**
     * 后台问题管理列表：含已删除问题，支持按删除状态与标题/标签关键字筛选。
     *
     * @param status  -1 全部；1 正常；0 已删除
     * @param keyword 标题或标签关键字，可为空
     */
    PaginationDto<QuestionDto> getAdminQuestionList(String status, String keyword, String page, String size);

    /**
     * 后台问题详情：问题信息 + 全部正文段落（管理员可见密码/回复可见内容）。
     */
    AdminQuestionDetailDto getAdminQuestionDetail(long questionId);


    /**
     * 带状态的计算该用户发布的问题数量
     * @param id 用户 id
     * @param status 状态
     * @return 返回问题总数
     */
    long getUserQuestionCount(long id, int status);


    /**
     * 更新问题关注数
     * @param question 问题
     * @return 结果
     * */
    int updateFollowCount(Question question);

    /**
     * 删除问题（作者自删或管理员删除）：通知作者与评论者、话题计数 -1、置为删除态，整体事务。
     * @param questionId 问题 id
     * @param operator 操作者（会话用户或管理员）
     * @param isAdmin 是否管理员操作
     */
    void deleteQuestion(long questionId, User operator, boolean isAdmin);

    /**
     * 恢复被删除的问题（仅管理员）：通知作者与评论者、话题计数 +1、恢复正常态，整体事务。
     */
    void recoveryQuestion(long questionId, User admin);
}
