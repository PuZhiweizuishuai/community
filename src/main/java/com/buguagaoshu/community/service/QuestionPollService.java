package com.buguagaoshu.community.service;

import com.buguagaoshu.community.dto.QuestionPollCreateDto;
import com.buguagaoshu.community.dto.QuestionPollDto;

import java.util.List;

/**
 * 帖子投票：创建 / 读取 / 投票。
 *
 * <p>规则（与主流社区一致）：
 * <ul>
 *     <li>一人一票，多选也只算一票；投出后**不可修改**，避免刷票与结果反复；</li>
 *     <li>所有投票都必须登录后参与；未登录可以看「直接可见」的结果；</li>
 *     <li>截止后只读，结果对所有人可见；</li>
 *     <li>设置为「投票后可见」且尚未投票、尚未截止时，接口不返回票数（服务端清零，而不是前端隐藏）。</li>
 * </ul>
 */
public interface QuestionPollService {

    /** 单次最多可选数量上限 / 选项数量上限 / 标题长度上限 */
    int MAX_CHOICES = 20;
    int MAX_OPTIONS = 20;
    int MAX_TITLE_LENGTH = 100;

    /**
     * 随问题一起保存投票设置：新建问题或编辑时调用。
     *
     * @return 生效的 pollId；返回 null 表示本次没有投票设置，或已有投票记录不允许修改
     */
    Long saveForQuestion(long questionId, QuestionPollCreateDto dto);

    /**
     * 读取投票展示数据。
     *
     * @param viewerId 当前访问者；未登录传 null
     * @return 该问题没有投票时返回 null
     */
    QuestionPollDto getForQuestion(long questionId, Long viewerId);

    /**
     * 投票。
     *
     * @param optionIds 选择的选项 id（单选一个、多选 1~maxChoices 个）
     * @return 投票后的展示数据
     */
    QuestionPollDto vote(long questionId, List<Long> optionIds, long userId);

    /** 是否有投票（列表 / 详情用来决定是否查询） */
    boolean hasPoll(long questionId);
}
