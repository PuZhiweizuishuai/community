-- ===========================================================================
-- V24: @提及 的昵称前缀索引
--
-- 输入框里打 @ 后按昵称前缀联想（userName LIKE 'kw%'），每天会触发大量查询；
-- 之前 users 只有 userId / email 的唯一索引，userName 没有任何索引，
-- 前缀匹配只能全表扫描。这里补一个普通索引（昵称不唯一，不能建唯一键）。
--
-- 用 information_schema 判断后动态执行，兼容 DDL 已执行但 Flyway 未记录的中断场景。
-- ===========================================================================

SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'users'
                 AND index_name = 'idx_users_user_name'),
        'SELECT 1',
        'CREATE INDEX `idx_users_user_name` ON `users` (`userName`)'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
