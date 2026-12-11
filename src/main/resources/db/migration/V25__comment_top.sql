-- ===========================================================================
-- V25: 评论置顶
--
-- 帖子作者与管理员可以把指定的一级评论置顶，置顶评论排在评论列表最前面。
-- 只加一列：置顶状态是评论自身属性，不需要额外的关联表；
-- 上限（每条内容最多 3 条）在服务层控制，属于业务规则而不是数据结构。
--
-- 用 information_schema 判断后动态执行，兼容 DDL 已执行但 Flyway 未记录的中断场景。
-- ===========================================================================

SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.columns
               WHERE table_schema = DATABASE()
                 AND table_name = 'comments'
                 AND column_name = 'isTop'),
        'SELECT 1',
        'ALTER TABLE `comments` ADD COLUMN `isTop` tinyint NOT NULL DEFAULT 0 COMMENT ''是否置顶：1 置顶，0 普通，仅一级评论有效'''
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
