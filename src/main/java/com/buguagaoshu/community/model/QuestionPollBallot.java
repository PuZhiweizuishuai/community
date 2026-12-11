package com.buguagaoshu.community.model;

import lombok.Data;

/**
 * 投票选票：一条记录代表「某个用户在某个投票里投过一次」。
 *
 * <p>单独建表（而不是直接在选项票上做 (pollId,userId) 唯一）是为了让多选也能**原子地**
 * 保证一人一票：先插入选票，唯一键冲突即说明已经投过，多选的多个选项再挂到这张选票下。
 */
@Data
public class QuestionPollBallot {

    private long ballotId;

    private long pollId;

    private long userId;

    private long createTime;
}
