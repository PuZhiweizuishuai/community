package com.buguagaoshu.community.dto;

import lombok.Data;

/**
 * 投票选项（下发给前端）。
 */
@Data
public class QuestionPollOptionDto {

    private long optionId;

    private String content;

    private int sort;

    /** 被选次数；结果不可见时服务端会把它清零后再下发 */
    private long voteCount;
}
