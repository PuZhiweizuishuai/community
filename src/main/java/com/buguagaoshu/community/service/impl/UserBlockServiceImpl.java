package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.exception.CustomizeErrorCode;
import com.buguagaoshu.community.exception.CustomizeException;
import com.buguagaoshu.community.mapper.UserBlockMapper;
import com.buguagaoshu.community.model.UserBlock;
import com.buguagaoshu.community.service.UserBlockService;
import com.mybatisflex.core.query.QueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.buguagaoshu.community.model.table.UserBlockTableDef.USER_BLOCK;

/**
 * 用户拉黑实现：屏蔽集合按访问者缓存 60 秒，评论/详情等高频读路径不必每次都查两张表。
 */
@Service
@Slf4j
public class UserBlockServiceImpl implements UserBlockService {

    /** 屏蔽集合缓存时长：拉黑是低频操作，60 秒的生效延迟可以接受 */
    private static final long CACHE_MILLIS = 60_000L;

    private record CachedIds(Set<Long> ids, long loadedAt) {
    }

    private final UserBlockMapper userBlockMapper;

    /** 按「查看者」缓存的屏蔽集合，写入操作时精确失效 */
    private final Map<Long, CachedIds> cache = new ConcurrentHashMap<>();

    public UserBlockServiceImpl(UserBlockMapper userBlockMapper) {
        this.userBlockMapper = userBlockMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void block(long userId, long targetUserId) {
        if (userId <= 0 || targetUserId <= 0) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR);
        }
        if (userId == targetUserId) {
            throw new CustomizeException(CustomizeErrorCode.BLOCK_SELF);
        }
        if (userBlockMapper.countBlock(userId, targetUserId) > 0) {
            return;
        }
        UserBlock block = new UserBlock();
        block.setUserId(userId);
        block.setBlockUserId(targetUserId);
        block.setCreateTime(System.currentTimeMillis());
        userBlockMapper.insertSelective(block);
        evict(userId, targetUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unblock(long userId, long targetUserId) {
        if (userId <= 0 || targetUserId <= 0) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR);
        }
        userBlockMapper.deleteByQuery(QueryWrapper.create()
                .where(USER_BLOCK.USER_ID.eq(userId))
                .and(USER_BLOCK.BLOCK_USER_ID.eq(targetUserId)));
        evict(userId, targetUserId);
    }

    @Override
    public boolean isBlocked(long userId, long targetUserId) {
        if (userId <= 0 || targetUserId <= 0) {
            return false;
        }
        return userBlockMapper.countBlock(userId, targetUserId) > 0;
    }

    @Override
    public boolean isBlockedEitherWay(long a, long b) {
        if (a <= 0 || b <= 0 || a == b) {
            return false;
        }
        return userBlockMapper.countEitherWay(a, b) > 0;
    }

    @Override
    public Set<Long> hiddenUserIds(Long viewerId) {
        if (viewerId == null || viewerId <= 0) {
            return Set.of();
        }
        CachedIds cached = cache.get(viewerId);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.loadedAt() < CACHE_MILLIS) {
            return cached.ids();
        }
        Set<Long> ids = new HashSet<>(userBlockMapper.selectBlockedIds(viewerId));
        ids.addAll(userBlockMapper.selectBlockerIds(viewerId));
        // 双方都拉黑时会出现重复 ID，Set 已天然去重
        Set<Long> result = ids.isEmpty() ? Set.of() : Set.copyOf(ids);
        cache.put(viewerId, new CachedIds(result, now));
        return result;
    }

    /** 拉黑关系变化会同时影响双方视角，两个人的缓存都要清掉 */
    private void evict(long userId, long targetUserId) {
        cache.remove(userId);
        cache.remove(targetUserId);
    }
}
