package com.buguagaoshu.community.mapper;

import com.buguagaoshu.community.enums.NotificationTypeEnum;
import com.buguagaoshu.community.model.Notification;
import com.mybatisflex.core.BaseMapper;
import com.mybatisflex.core.query.QueryWrapper;
import com.mybatisflex.core.util.UpdateEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

import static com.buguagaoshu.community.model.table.NotificationTableDef.NOTIFICATION;

/**
 * 通知读写。
 *
 * <p>各分类的类型范围一律从 {@link NotificationTypeEnum} 取，不再在 SQL 里写死 2 / 3,4 / 5，
 * 新增通知类型时只需改枚举。
 *
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-09-02 23:25
 */
@Mapper
public interface NotificationMapper extends BaseMapper<Notification> {

    /**
     * 各分栏的类型码集合。按语义分组取（回复栏含 @提及，尽管它的类型码 28 大于系统消息的起点），
     * 新增类型时只改 {@link NotificationTypeEnum#group()}。
     */
    static java.util.List<Integer> replyCodes() {
        return NotificationTypeEnum.codesOf(NotificationTypeEnum.Group.REPLY);
    }

    static java.util.List<Integer> likeCodes() {
        return NotificationTypeEnum.codesOf(NotificationTypeEnum.Group.LIKE);
    }

    static java.util.List<Integer> systemCodes() {
        return NotificationTypeEnum.codesOf(NotificationTypeEnum.Group.SYSTEM);
    }

    /** 未读总数 */
    default long getAllNotificationNoReadNumber(long receiver) {
        return selectCountByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.STATUS.eq(0)));
    }

    /** 通知总数 */
    default long getAllNotificationNumber(long receiver) {
        return selectCountByQuery(QueryWrapper.create().where(NOTIFICATION.RECEIVER.eq(receiver)));
    }

    /** 未读回复数 */
    default long getNoReadCommentCount(long receiver) {
        return selectCountByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.TYPE.in(replyCodes()))
                .and(NOTIFICATION.STATUS.eq(0)));
    }

    /** 未读点赞数 */
    default long getNoReadLikeCount(long receiver) {
        return selectCountByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.TYPE.in(likeCodes()))
                .and(NOTIFICATION.STATUS.eq(0)));
    }

    /** 未读系统通知数 */
    default long getNoReadSystemCount(long receiver) {
        return selectCountByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.TYPE.in(systemCodes()))
                .and(NOTIFICATION.STATUS.eq(0)));
    }

    /** 回复总数 */
    default long getAllCommentCount(long receiver) {
        return selectCountByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.TYPE.in(replyCodes())));
    }

    /** 点赞总数 */
    default long getAllLikeCount(long receiver) {
        return selectCountByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.TYPE.in(likeCodes())));
    }

    /** 系统通知总数 */
    default long getAllSystemCount(long receiver) {
        return selectCountByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.TYPE.in(systemCodes())));
    }

    /** 某类型未读数 */
    default long getNotificationAndTypeNumber(long receiver, int type) {
        return selectCountByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.STATUS.eq(0)).and(NOTIFICATION.TYPE.eq(type)));
    }

    /**
     * 同一份内容里是否已经提醒过该用户：评论限时编辑后重新保存会再次解析 @，
     * 不判重会让被提及人重复收到一模一样的消息。
     */
    default boolean existsMention(long receiver, long outerId, long commentId) {
        return selectCountByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver))
                .and(NOTIFICATION.TYPE.eq(NotificationTypeEnum.MENTION.getType()))
                .and(NOTIFICATION.OUTER_ID.eq(outerId))
                .and(NOTIFICATION.COMMENT_ID.eq(commentId))) > 0;
    }

    /** 未读数按类型聚合：一次查询替代回复/点赞/系统三次 COUNT */
    @Select("SELECT type, COUNT(*) AS total FROM notifications WHERE receiver=#{receiver} AND status=0 GROUP BY type")
    List<Map<String, Object>> countUnreadGroupByType(@Param("receiver") long receiver);

    /** 回复通知列表 */
    default List<Notification> getAllCommentNotification(long page, long size, long receiver) {
        return selectListByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.TYPE.in(replyCodes()))
                .orderBy(NOTIFICATION.ID.desc()).limit(page, size));
    }

    /** 点赞通知列表 */
    default List<Notification> getAllLikeNotification(long page, long size, long receiver) {
        return selectListByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.TYPE.in(likeCodes()))
                .orderBy(NOTIFICATION.ID.desc()).limit(page, size));
    }

    /** 系统通知列表 */
    default List<Notification> getAllSystemNotification(long page, long size, long receiver) {
        return selectListByQuery(QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver)).and(NOTIFICATION.TYPE.in(systemCodes()))
                .orderBy(NOTIFICATION.ID.desc()).limit(page, size));
    }

    /** 设置消息已读：只更新属于当前接收人的未读行 */
    default int readNotification(long id, long receiver) {
        Notification update = UpdateEntity.of(Notification.class);
        update.setStatus(1);
        return updateByQuery(update, QueryWrapper.create()
                .where(NOTIFICATION.ID.eq(id))
                .and(NOTIFICATION.RECEIVER.eq(receiver))
                .and(NOTIFICATION.STATUS.eq(0)));
    }

    /** 一键已读：只扫描未读行 */
    default int readAll(long receiver) {
        Notification update = UpdateEntity.of(Notification.class);
        update.setStatus(1);
        return updateByQuery(update, QueryWrapper.create()
                .where(NOTIFICATION.RECEIVER.eq(receiver))
                .and(NOTIFICATION.STATUS.eq(0)));
    }
}