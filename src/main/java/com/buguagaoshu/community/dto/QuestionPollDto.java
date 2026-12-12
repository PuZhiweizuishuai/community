package com.buguagaoshu.community.dto;

import lombok.Data;

import java.util.List;

/**
 * 投票展示数据：详情页与投票接口共用。
 *
 * <p>「结果不可见」的判定放在服务端完成：当投票设置为「投票后可见」且当前用户还没投票、
 * 投票也没截止时，这里返回的 {@code options[].voteCount} 与 {@code voterCount} 已被清零，
 * 避免直接从接口里读走结果。
 */
@Data
public class QuestionPollDto {

    private long pollId;

    private long questionId;

    /** 投票标题，空串表示未设置，展示侧回退为「投票」 */
    private String title;

    /** 0 单选，1 多选 */
    private int selectionMode;

    /** 多选时最多可选数量 */
    private int maxChoices;

    /** 截止时间（毫秒），0 表示不限 */
    private long endTime;

    /** 0 直接可见结果，1 投票后可见 */
    private int resultVisibility;

    /** 参与人数（多选也只算一票） */
    private long voterCount;

    private int optionCount;

    private long createTime;

    private List<QuestionPollOptionDto> options;

    /** 当前用户选中的选项（未登录或未投票时为空） */
    private List<Long> myOptionIds;

    /** 当前用户是否已投票 */
    private boolean voted;

    /** 是否已截止 */
    private boolean closed;

    /** 是否可以查看结果（直接可见 / 已投票 / 已截止） */
    private boolean showResults;

    /** 当前用户是否可以投票（登录 + 未截止 + 未投过） */
    private boolean canVote;

    /**
     * 是否已经有人投过票。结果不可见时也会返回——作者编辑投票需要知道
     * 「已经开投，设置不能再改」，但它不代表票数（票数仍按可见性清零）。
     */
    private boolean hasVotes;
}
