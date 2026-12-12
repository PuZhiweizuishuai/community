package com.buguagaoshu.community.model;

import com.buguagaoshu.community.dto.QuestionPollOptionDto;
import lombok.Data;

import java.util.List;

/**
 * 投票主体：一个问题最多一个投票（`question_polls.questionId` 唯一）。
 *
 * <p>计数口径：{@code voterCount} 是**参与人数**（一人一票，多选也只算一票），
 * 选项上的 `voteCount` 是**被选次数**，所以多选时各选项百分比之和会超过 100%，
 * 与主流社区的展示口径一致。
 */
@Data
public class QuestionPoll {

    /** 0 单选，1 多选 */
    public static final int MODE_SINGLE = 0;
    public static final int MODE_MULTIPLE = 1;

    /** 0 直接可见结果，1 投票后才可见结果 */
    public static final int RESULT_ALWAYS = 0;
    public static final int RESULT_AFTER_VOTE = 1;

    private long pollId;

    private long questionId;

    /** 投票标题，空串表示未设置，展示侧回退为「投票」 */
    private String title;

    private int selectionMode;

    /** 多选时最多可选数量；单选固定为 1 */
    private int maxChoices;

    /** 截止时间（毫秒），0 表示不限 */
    private long endTime;

    private int resultVisibility;

    private int optionCount;

    private long voterCount;

    private long createTime;

    /** 仅写入时使用：待插入的选项（不落库，随 insertOptions 一起写） */
    private List<QuestionPollOptionDto> optionsForInsert;

    /** 是否多选 */
    public boolean isMultiple() {
        return selectionMode == MODE_MULTIPLE;
    }

    /** 是否已截止 */
    public boolean isClosed(long now) {
        return endTime > 0 && now >= endTime;
    }
}
