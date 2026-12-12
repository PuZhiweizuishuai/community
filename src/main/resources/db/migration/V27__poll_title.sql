-- ===========================================================================
-- V27: 投票标题
--
-- 之前投票只有一个固定的「投票」标题，选项本身承载全部信息，题目一多就分不清
-- 一张帖子里聊的是什么。这里给 question_polls 加一个可选标题：
-- 空串表示未设置，展示侧回退为「投票」。
--
-- 列变更用 information_schema 判断，可安全重跑。
-- ===========================================================================

SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.columns
               WHERE table_schema = DATABASE()
                 AND table_name = 'question_polls'
                 AND column_name = 'title'),
        'SELECT 1',
        'ALTER TABLE `question_polls` ADD COLUMN `title` varchar(100) NOT NULL DEFAULT '''' COMMENT ''投票标题，空串表示未设置'' AFTER `questionId`'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
