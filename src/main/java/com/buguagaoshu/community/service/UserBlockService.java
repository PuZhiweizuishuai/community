package com.buguagaoshu.community.service;

import java.util.Set;

/**
 * 用户拉黑（对应改进建议 10.5）。
 *
 * <p>拉黑是双向屏蔽：发起人看不到对方的内容与评论，对方也看不到发起人的，
 * 属于轻治理手段，能显著降低举报压力。
 */
public interface UserBlockService {

    /**
     * 拉黑；重复拉黑视为成功（幂等）
     */
    void block(long userId, long targetUserId);

    /**
     * 取消拉黑；未拉黑时视为成功
     */
    void unblock(long userId, long targetUserId);

    /**
     * 是否拉黑过（单向）
     */
    boolean isBlocked(long userId, long targetUserId);

    /**
     * 双向任一方拉黑对方
     */
    boolean isBlockedEitherWay(long a, long b);

    /**
     * 当前用户需要屏蔽的用户 ID 集合：我拉黑的人 ∪ 拉黑我的人。
     * 结果按用户维度短时缓存，写入时立即失效。
     */
    Set<Long> hiddenUserIds(Long viewerId);
}
