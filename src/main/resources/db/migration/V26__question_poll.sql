-- ===========================================================================
-- V26: 投票类型帖子
--
-- 一次投票 = 一个 poll（挂在问题上，一对一）+ 若干选项 + 选票（ballot）。
-- 选票单独成表的原因：多选也要保证「一人一票」，只有 (pollId, userId) 唯一键
-- 才能在并发下原子地挡住重复投票；多选的多个选项再落到 question_poll_votes。
--
-- 计数策略：选项的 voteCount 记「被选次数」，poll 的 voterCount 记「参与人数」。
-- 百分比以参与人数为分母（单选时正好合计 100%，多选时可以超过 100%，这是业内通行口径）。
-- 全部建表用 IF NOT EXISTS，列变更用 information_schema 判断，可安全重跑。
-- ===========================================================================

CREATE TABLE IF NOT EXISTS `question_polls`
(
    `pollId`           bigint  NOT NULL AUTO_INCREMENT,
    `questionId`       bigint  NOT NULL COMMENT '所属问题',
    `selectionMode`    tinyint NOT NULL DEFAULT 0 COMMENT '0 单选，1 多选',
    `maxChoices`       int     NOT NULL DEFAULT 1 COMMENT '多选时最多可选数量；单选固定 1',
    `endTime`          bigint  NOT NULL DEFAULT 0 COMMENT '截止时间（毫秒），0 表示不限',
    `resultVisibility` tinyint NOT NULL DEFAULT 0 COMMENT '0 直接可见，1 投票后可见',
    `optionCount`      int     NOT NULL DEFAULT 0 COMMENT '选项数量',
    `voterCount`       bigint  NOT NULL DEFAULT 0 COMMENT '参与人数（一人一票，多选也只算一票）',
    `createTime`       bigint  NOT NULL DEFAULT 0,
    PRIMARY KEY (`pollId`),
    UNIQUE KEY `uk_poll_question` (`questionId`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `question_poll_options`
(
    `optionId`  bigint       NOT NULL AUTO_INCREMENT,
    `pollId`    bigint       NOT NULL,
    `content`   varchar(100) NOT NULL,
    `sort`      int          NOT NULL DEFAULT 0,
    `voteCount` bigint       NOT NULL DEFAULT 0 COMMENT '被选次数（多选时可大于参与人数）',
    PRIMARY KEY (`optionId`),
    KEY `idx_poll_option_poll` (`pollId`, `sort`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `question_poll_ballots`
(
    `ballotId`   bigint NOT NULL AUTO_INCREMENT,
    `pollId`     bigint NOT NULL,
    `userId`     bigint NOT NULL,
    `createTime` bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (`ballotId`),
    UNIQUE KEY `uk_ballot_poll_user` (`pollId`, `userId`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `question_poll_votes`
(
    `voteId`   bigint NOT NULL AUTO_INCREMENT,
    `ballotId` bigint NOT NULL,
    `pollId`   bigint NOT NULL,
    `optionId` bigint NOT NULL,
    PRIMARY KEY (`voteId`),
    UNIQUE KEY `uk_vote_ballot_option` (`ballotId`, `optionId`),
    KEY `idx_vote_poll_option` (`pollId`, `optionId`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------------
-- questions.pollId：列表里用 1 个字段就能标出「投票帖」，避免每条帖子都去查投票表。
-- 0 表示普通帖子。
-- ---------------------------------------------------------------------------
SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.columns
               WHERE table_schema = DATABASE()
                 AND table_name = 'questions'
                 AND column_name = 'pollId'),
        'SELECT 1',
        'ALTER TABLE `questions` ADD COLUMN `pollId` bigint NOT NULL DEFAULT 0 COMMENT ''关联的投票 id，0 表示无投票'''
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
