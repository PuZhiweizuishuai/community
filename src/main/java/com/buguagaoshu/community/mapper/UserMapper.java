package com.buguagaoshu.community.mapper;

import com.buguagaoshu.community.dto.MentionUserDto;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.model.UserBanStatus;
import com.mybatisflex.core.BaseMapper;
import com.mybatisflex.core.util.UpdateEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-08-13 13:16
 */
@Mapper
@Component(value = "UserMapper")
public interface UserMapper extends BaseMapper<User> {

    /**
     * 添加新用户。id 为原始类型默认 -1，不能进入 INSERT 列（否则写入负主键），保留显式列 SQL。
     */
    @Insert("insert into users(userId ,userName, password, email, sex, age, birthday, school, major, creationTime, lastTime, headUrl, userTopPhotoUrl) " +
            "values(#{userId}, #{userName}, #{password}, #{email}, #{sex}, #{age}, #{birthday}, #{school}, #{major}, #{creationTime}, #{lastTime}, #{headUrl}, #{userTopPhotoUrl})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertUser(User user);

    default int updateUserNameById(long id, String newUserName) {
        User update = UpdateEntity.of(User.class, id);
        update.setUserName(newUserName);
        return update(update);
    }

    default int updateUserEmailById(long id, String newEmail) {
        User update = UpdateEntity.of(User.class, id);
        update.setEmail(newEmail);
        return update(update);
    }

    default int updateUserPasswordById(long id, String newPassword) {
        User update = UpdateEntity.of(User.class, id);
        update.setPassword(newPassword);
        return update(update);
    }

    default int updateUserLastTimeById(long id, long lastTime) {
        User update = UpdateEntity.of(User.class, id);
        update.setLastTime(lastTime);
        return update(update);
    }

    default int updatePrivacySettings(long id, int showFollowQuestions, int showFollowTopics,
                                      int showFans, int showFollowingUsers) {
        User update = UpdateEntity.of(User.class, id);
        update.setShowFollowQuestions(showFollowQuestions);
        update.setShowFollowTopics(showFollowTopics);
        update.setShowFans(showFans);
        update.setShowFollowingUsers(showFollowingUsers);
        return update(update);
    }

    default int updateUserHeadUrlById(long id, String headUrl) {
        User update = UpdateEntity.of(User.class, id);
        update.setHeadUrl(headUrl);
        return update(update);
    }

    default int updateUserSexById(long id, String sex) {
        User update = UpdateEntity.of(User.class, id);
        update.setSex(sex);
        return update(update);
    }

    default int updateUserSchoolById(long id, String school) {
        User update = UpdateEntity.of(User.class, id);
        update.setSchool(school);
        return update(update);
    }

    default int updateUserMajorById(long id, String major) {
        User update = UpdateEntity.of(User.class, id);
        update.setMajor(major);
        return update(update);
    }

    default int updateUserSelfIntroductionById(long id, String selfIntroduction) {
        User update = UpdateEntity.of(User.class, id);
        update.setSelfIntroduction(selfIntroduction);
        return update(update);
    }

    default int updateUserTopPhotoUrl(long id, String userTopPhotoUrl) {
        User update = UpdateEntity.of(User.class, id);
        update.setUserTopPhotoUrl(userTopPhotoUrl);
        return update(update);
    }

    default int updateUserData(User user) {
        User update = UpdateEntity.of(User.class, user.getId());
        update.setUserName(user.getUserName());
        update.setSex(user.getSex());
        update.setSchool(user.getSchool());
        update.setMajor(user.getMajor());
        update.setSimpleSelfIntroduction(user.getSimpleSelfIntroduction());
        update.setSelfIntroduction(user.getSelfIntroduction());
        update.setLikes(user.getLikes());
        return update(update);
    }

    /**
     * 更新获赞数（原子增量）
     */
    @Update("update users set likeCount=likeCount+#{likeCount} where id=#{id}")
    int updateUserLikeCount(@Param("likeCount") long likeCount, @Param("id") long id);

    /**
     * 更新关注数（原子增量）
     */
    @Update("update users set followCount=followCount+#{followCount} where id=#{id}")
    int updateUserFollowCount(User user);

    /**
     * 更新粉丝数（原子增量）
     */
    @Update("update users set fansCount=fansCount+#{fansCount} where id=#{id}")
    int updateUserFansCount(User user);

    // ------------------------------------------------------------------
    // 列表页作者信息：展示投影，排除 password / email 等敏感列
    // ------------------------------------------------------------------

    /** 展示列：列表 / 详情页装配作者信息所需字段，不含密码与邮箱 */
    String DISPLAY_COLUMNS = "id, userId, userName, age, birthday, sex, school, major, creationTime, lastTime, " +
            "headUrl, userTopPhotoUrl, simpleSelfIntroduction, selfIntroduction, likes, " +
            "followCount, fansCount, likeCount, showFollowQuestions, showFollowTopics, showFans, showFollowingUsers";

    /**
     * 列表页作者信息批量装配
     */
    @Select("<script>select " + DISPLAY_COLUMNS + " from users where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    List<User> selectDisplayByIds(@Param("ids") Collection<Long> ids);

    /**
     * 按昵称批量查询用户：用于 @提及 通知解析
     */
    @Select("<script>select " + DISPLAY_COLUMNS + " from users where userName in " +
            "<foreach collection='names' item='name' open='(' separator=',' close=')'>#{name}</foreach></script>")
    List<User> selectByUserNames(@Param("names") Collection<String> names);

    /**
     * @提及 候选（输入框里打 @ 后的联想列表）。
     *
     * <p>只做昵称前缀匹配：客户端选中候选人时只在光标处补写「昵称去掉已输入前缀」的剩余部分，
     * 所以候选必须真是前缀，否则拼出来的 @文本会变成一个不存在的昵称。
     * keyword 已由调用方按 LIKE 规则转义。
     *
     * <p>被封禁用户不出现在候选里（banType=0 才是正常状态）；按粉丝数排序，
     * 让同名/同前缀时常用账号排在前面。
     */
    @Select("""
            SELECT id, userId, userName, headUrl, simpleSelfIntroduction
            FROM users
            WHERE id <> #{selfId}
              AND userName LIKE CONCAT(#{keyword}, '%') ESCAPE '\\\\'
              AND banType = 0
            ORDER BY fansCount DESC, id DESC
            LIMIT #{limit}
            """)
    List<MentionUserDto> selectMentionCandidates(@Param("keyword") String keyword,
                                                 @Param("selfId") long selfId,
                                                 @Param("limit") int limit);

    // ------------------------------------------------------------------
    // 用户搜索：FULLTEXT(ngram) 布尔模式，保留 SQL
    // ------------------------------------------------------------------

    /** 搜索列表列：排除 password 与自我介绍大字段 */
    String SEARCH_COLUMNS = "id, userId, userName, email, age, sex, school, major, creationTime, lastTime, " +
            "headUrl, userTopPhotoUrl, simpleSelfIntroduction, followCount, fansCount, likeCount";

    @Select("select " + SEARCH_COLUMNS + " from users where MATCH(userName, userId, simpleSelfIntroduction, selfIntroduction) AGAINST(#{search} IN BOOLEAN MODE) order by id desc limit #{page}, #{size}")
    List<User> searchUser(@Param("search") String search, @Param("page") long page, @Param("size") long size);

    @Select("select COUNT(*) from users where MATCH(userName, userId, simpleSelfIntroduction, selfIntroduction) AGAINST(#{search} IN BOOLEAN MODE)")
    Long searchUserCount(@Param("search") String search);

    // ------------------------------------------------------------------
    // 用户封禁
    // ------------------------------------------------------------------

    @Select("SELECT id AS userId, banType, banEndTime, banTime, banReason FROM users WHERE id = #{userId}")
    UserBanStatus selectBanStatus(@Param("userId") long userId);

    @Select("""
            <script>
            SELECT id AS userId, banType, banEndTime, banTime, banReason
            FROM users
            WHERE id IN
            <foreach collection="userIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<UserBanStatus> selectBanStatusByUserIds(@Param("userIds") Collection<Long> userIds);

    /**
     * 注册时间：反滥用守卫判断「新用户」只需要这一列，避免整行加载
     */
    @Select("select creationTime from users where id = #{id}")
    Long selectCreationTime(@Param("id") long id);

    /** 当前生效的封禁用户数：永久封禁 + 临时封禁未到期 */
    @Select("SELECT COUNT(*) FROM users WHERE banType = 2 OR (banType = 1 AND banEndTime > #{now})")
    long countActiveBanned(@Param("now") long now);

    @Update("UPDATE users SET banType = #{banType}, banEndTime = #{banEndTime}, banReason = #{banReason}, "
            + "banTime = #{banTime}, banOperator = #{banOperator} WHERE id = #{userId}")
    int updateBanStatus(@Param("userId") long userId,
                        @Param("banType") int banType,
                        @Param("banEndTime") long banEndTime,
                        @Param("banReason") String banReason,
                        @Param("banTime") long banTime,
                        @Param("banOperator") long banOperator);
}