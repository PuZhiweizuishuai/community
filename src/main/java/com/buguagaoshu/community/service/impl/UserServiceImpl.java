package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.mapper.UserMapper;
import com.buguagaoshu.community.mapper.UserPermissionMapper;
import com.buguagaoshu.community.model.UserPermission;
import com.buguagaoshu.community.service.OnlineUserService;
import com.buguagaoshu.community.service.RbacService;
import com.buguagaoshu.community.service.UserBanService;
import com.buguagaoshu.community.service.UserService;
import com.buguagaoshu.community.util.NumberUtils;
import com.buguagaoshu.community.util.StringUtil;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static com.buguagaoshu.community.model.table.UserTableDef.USER;
import java.util.stream.Collectors;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-08-13 13:38
 */
@Service
public class UserServiceImpl implements UserService {
    /**
     * 注入 MyBatis 映射对象
     */
    private final UserMapper userMapper;


    private final UserPermissionMapper userPermissionMapper;

    private final RbacService rbacService;

    private final UserBanService userBanService;

    private final OnlineUserService onlineUserService;

    @Autowired
    public UserServiceImpl(UserMapper userMapper, UserPermissionMapper userPermissionMapper,
                           RbacService rbacService, UserBanService userBanService,
                           OnlineUserService onlineUserService) {
        this.userMapper = userMapper;
        this.userPermissionMapper = userPermissionMapper;
        this.rbacService = rbacService;
        this.userBanService = userBanService;
        this.onlineUserService = onlineUserService;
    }

    @Override
    public User selectUserById(long id) {
        return userMapper.selectOneById(id);
    }

    @Override
    public User selectUserByEmail(String email) {
        return userMapper.selectOneByQuery(QueryWrapper.create().where(USER.EMAIL.eq(email)));
    }

    @Override
    public User selectUserByUserId(String userId) {
        User user = userMapper.selectOneByQuery(QueryWrapper.create().where(USER.USER_ID.eq(userId)));
        if (user == null) {
            return null;
        }
        user.clean();
        return user;
    }

    @Override
    public int deleteUserById(long id) {
        return userMapper.deleteById(id);
    }

    /**
     * @return -2 账号重复
     * 0 错误
     * 1 成功
     */
    @Override
    public int insertUser(User user) {
        if (selectUserByEmail(user.getEmail()) != null) {
            return -1;
        }
        if (selectUserByUserId(user.getUserId()) != null) {
            return -2;
        }
        // 加密密码
        user.setPassword(StringUtil.BCryptPassword(user.getPassword()));
        try {
            return userMapper.insertUser(user);
        } catch (DuplicateKeyException e) {
            // 并发注册撞唯一索引（userId/email），按重复处理
            return selectUserByEmail(user.getEmail()) != null ? -1 : -2;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int register(User user) {
        int result = insertUser(user);
        if (result != 1) {
            return result;
        }
        // 用户、权限、默认角色必须同时成功，否则会出现无法登录的账号
        UserPermission userPermission = new UserPermission(user.getId(), 1, "0",
                user.getCreationTime(), user.getCreationTime());
        userPermissionMapper.insertSelectiveWithPk(userPermission);
        rbacService.assignRoleByCode(user.getId(), RbacService.DEFAULT_ROLE_CODE);
        return 1;
    }

    @Override
    public int updateUserNameById(long id, String newUserName) {
        return userMapper.updateUserNameById(id, newUserName);
    }

    /**
     * @return -1 邮箱重复
     */
    @Override
    public int updateUserEmailById(long id, String newEmail) {
        try {
            return userMapper.updateUserEmailById(id, newEmail);
        } catch (DuplicateKeyException e) {
            return -1;
        }
    }

    @Override
    public int updateUserPasswordById(long id, String newPassword) {
        return userMapper.updateUserPasswordById(id, StringUtil.BCryptPassword(newPassword));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updatePasswordAndRevokeTokens(long id, String newPassword) {
        int rows = userMapper.updateUserPasswordById(id, StringUtil.BCryptPassword(newPassword));
        if (rows == 1) {
            // 与密码更新同事务：吊销失败则整体回滚，不会留下「密码已改、旧 token 仍有效」的窗口
            onlineUserService.deleteOnlineUserById(id);
        }
        return rows;
    }

    @Override
    public int updateUserLastTimeById(long id, long lastTime) {
        return userMapper.updateUserLastTimeById(id, lastTime);
    }

    @Override
    public int updateUserHeadUrlById(long id, String headUrl) {
        return userMapper.updateUserHeadUrlById(id, headUrl);
    }

    @Override
    public PaginationDto<User> searchUser(String search, String page, String size) {
        String keyword = StringUtil.sanitizeFulltextKeyword(search);
        if (keyword == null) {
            return emptyPage(page, size);
        }
        long allUserCount = userMapper.searchUserCount(keyword);
        long[] param = NumberUtils.getPageAndSize(page, size, allUserCount);
        List<User> userList = userMapper.searchUser(keyword, param[0], param[1]);
        fillPower(userList);
        PaginationDto<User> paginationDto = new PaginationDto<>();
        paginationDto.setData(userList);
        paginationDto.setPagination(param[2], param[3], param[1]);

        paginationDto.setAllCount(allUserCount);
        return paginationDto;
    }

    @Override
    public PaginationDto<User> getUserList(String page, String size) {
        long allUserCount = userMapper.selectCountByQuery(QueryWrapper.create());
        long[] param = NumberUtils.getPageAndSize(page, size, allUserCount);
        List<User> userList = userMapper.selectListByQuery(QueryWrapper.create()
                .orderBy(USER.ID.desc()).limit(param[0], param[1]));
        fillPower(userList);
        PaginationDto<User> paginationDto = new PaginationDto<>();
        paginationDto.setData(userList);
        paginationDto.setPagination(param[2], param[3], param[1]);

        paginationDto.setAllCount(allUserCount);
        return paginationDto;
    }

    @Override
    public PaginationDto<User> getAdminUserList(String keyword, String status, String power,
                                                String roleCode, String sort, String page, String size) {
        // 关键字复用统一清洗（转义 % _ \），避免 LIKE 通配符被注入
        String search = StringUtil.sanitizeSearchKeyword(keyword);
        String banStatus = normalizeStatus(status);
        String powerFilter = normalizePower(power);
        String role = roleCode == null ? null : roleCode.trim();
        if (role != null && role.isEmpty()) {
            role = null;
        }
        String order = sort == null ? "new" : sort.trim();

        long now = System.currentTimeMillis();
        long total = userMapper.selectCountByQuery(adminUserCondition(search, banStatus, powerFilter, role, now));
        long[] param = NumberUtils.getPageAndSize(page, size, total);

        QueryWrapper query = adminUserCondition(search, banStatus, powerFilter, role, now);
        switch (order) {
            case "old" -> query.orderBy(USER.CREATION_TIME.asc(), USER.ID.asc());
            case "active" -> query.orderBy(USER.LAST_TIME.desc(), USER.ID.desc());
            default -> query.orderBy(USER.ID.desc());
        }
        List<User> userList = userMapper.selectListByQuery(query.limit(param[0], param[1]));
        fillPower(userList);

        PaginationDto<User> paginationDto = new PaginationDto<>();
        paginationDto.setData(userList);
        paginationDto.setPagination(param[2], param[3], param[1]);
        paginationDto.setAllCount(total);
        return paginationDto;
    }

    /**
     * 后台用户列表查询条件。
     *
     * <p>封禁状态、等级、角色都存放在旁表（users 只有封禁冗余列），
     * 统一用 EXISTS 子查询过滤：避免 JOIN 产生重复行，也省掉 DISTINCT 去重。
     */
    private QueryWrapper adminUserCondition(String keyword, String status, String power,
                                            String roleCode, long now) {
        QueryWrapper query = QueryWrapper.create();
        if (keyword != null) {
            // 三个字段的 OR 必须包在括号里，否则会被外层 AND 条件绕过
            String like = "%" + keyword + "%";
            query.and("(userName LIKE ? OR userId LIKE ? OR email LIKE ?)", like, like, like);
        }
        switch (status) {
            // 临时封禁到期后不再算封禁，与 UserBanService.isBanned 的判定保持一致
            case "normal" -> query.and("(banType = 0 OR (banType = 1 AND banEndTime <= ?))", now);
            case "banned" -> query.and("(banType = 2 OR (banType = 1 AND banEndTime > ?))", now);
            case "temporary" -> query.and("banType = 1 AND banEndTime > ?", now);
            case "permanent" -> query.and("banType = 2");
            default -> {
            }
        }
        if ("2".equals(power)) {
            query.and("exists (select 1 from user_permissions p where p.id = users.id and p.power = 2)");
        } else if ("1".equals(power)) {
            // 没有 user_permissions 记录的用户按普通用户处理
            query.and("not exists (select 1 from user_permissions p where p.id = users.id and p.power = 2)");
        }
        if (roleCode != null) {
            query.and("exists (select 1 from sys_user_roles sur join sys_roles sr on sr.id = sur.roleId "
                    + "where sur.userId = users.id and sr.code = ?)", roleCode);
        }
        return query;
    }

    private String normalizeStatus(String status) {
        String value = status == null ? "" : status.trim();
        return switch (value) {
            case "normal", "temporary", "permanent", "banned" -> value;
            default -> "all";
        };
    }

    private String normalizePower(String power) {
        String value = power == null ? "" : power.trim();
        return "1".equals(value) || "2".equals(value) ? value : "all";
    }

    /** 批量装配权限、角色并剥离密码，替代逐用户查询 */
    private void fillPower(List<User> userList) {        if (userList.isEmpty()) {
            return;
        }
        Map<Long, UserPermission> permissionMap = userPermissionMapper
                .selectListByIds(userList.stream().map(User::getId).toList())
                .stream().collect(Collectors.toMap(UserPermission::getId, Function.identity()));
        for (User user : userList) {
            UserPermission permission = permissionMap.get(user.getId());
            if (permission != null) {
                user.setPower(permission.getPower());
            }
            user.clean();
        }
        rbacService.fillUserRoles(userList);
        userBanService.fillBanStatus(userList);
    }

    private PaginationDto<User> emptyPage(String page, String size) {
        long[] param = NumberUtils.getPageAndSize(page, size, 0);
        PaginationDto<User> paginationDto = new PaginationDto<>();
        paginationDto.setData(List.of());
        paginationDto.setPagination(param[2], param[3], param[1]);
        paginationDto.setAllCount(0);
        return paginationDto;
    }

    @Override
    public long getAlluserCount() {
        return userMapper.selectCountByQuery(QueryWrapper.create());
    }
}
