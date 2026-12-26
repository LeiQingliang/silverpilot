package com.cecsmsserve.service.impl;

import com.cecsmsserve.util.BusinessTime;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cecsmsserve.entity.User;
import com.cecsmsserve.mapper.UserMapper;
import com.cecsmsserve.service.IUserService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cecsmsserve.util.JWTUtil;
import com.cecsmsserve.util.result.CommonResult;
import com.cecsmsserve.util.result.ResultCode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author GoatCode
 * @since 2024-07-15
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    private static final String PHONE_LOGIN = "1[2-9]\\d{9}";
    private static final String USERNAME = "[A-Za-z0-9_]{5,32}";
    private static final String NAME_ERROR = "用户名需5-32位字母、数字或下划线，不能与手机号格式相同";
    private static final String PASSWORD_ERROR = "密码至少8个字符，不能全为空格，最多72个UTF-8字节";

    private final UserMapper userMapper;
    private final JWTUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final String maskedPasswordHash;

    public UserServiceImpl(UserMapper userMapper, JWTUtil jwtUtil, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
        this.maskedPasswordHash = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Override
    public CommonResult<User> register(User user) {
        String validationError = validateRegistration(user);
        if (validationError != null) {
            return CommonResult.validateFailed(validationError);
        }
        user.setUsername(user.getUsername().trim());
        user.setName(user.getName().trim());
        user.setTelephone(user.getTelephone().trim());
        user.setIdNum(user.getIdNum().trim());
        CommonResult<User> result = new CommonResult<>();
        LambdaQueryWrapper<User> wrapper1 = new LambdaQueryWrapper<>();
        wrapper1.eq(User::getUsername, user.getUsername());
        User exist1 = userMapper.selectOne(wrapper1);

        LambdaQueryWrapper<User> wrapper2 = new LambdaQueryWrapper<>();
        wrapper2.eq(User::getTelephone, user.getTelephone());
        User exist2 = userMapper.selectOne(wrapper2);

        if (exist1 != null) {
            result.usernameExist(); //104
        } else if (exist2 != null) {
            result.phoneExist(); //105
        } else {
            // Public registration cannot choose database identity or staff/reward fields.
            user.setId(null);
            user.setRoleId(4);
            user.setDepartment(null);
            user.setPoint(0);
            user.setToken(null);
            user.setPassword(encodePassword(user.getPassword()));
            String birthdayString = user.getIdNum().substring(6, 14);
            LocalDate birthday = LocalDate.parse(birthdayString, DateTimeFormatter.BASIC_ISO_DATE);
            user.setBirthday(birthday);
            user.setAge(Period.between(birthday, BusinessTime.today()).getYears());
            int i = userMapper.insert(user);
            if (i <= 0) {
                result.setNotInserted(); //101
            } else {
                result.setOK(user);
            }
        }
        return result;
    }

    @Override
    public User findActiveSession(int id) {
        return userMapper.findActiveSession(id);
    }

    @Override
    public CommonResult<User> login(String loginName, String password) {
        try {
            return authenticate(new SignInInput(loginName, password));
        } catch (InvalidSignInInput ex) {
            return CommonResult.validateFailed(ex.getMessage());
        }
    }

    /** Only well-formed credentials can cross the authentication boundary. */
    private static final class SignInInput {
        private final String identifier;
        private final String password;

        SignInInput(String loginName, String password) {
            if (loginName == null || loginName.isBlank() || password == null || password.isBlank()) {
                throw new InvalidSignInInput("用户名和密码不能为空");
            }
            this.identifier = loginName.trim();
            if (!identifier.matches(USERNAME) || !validPassword(password, 6)) {
                throw new InvalidSignInInput("账号或密码格式不正确");
            }
            this.password = password;
        }
    }

    private static final class InvalidSignInInput extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        InvalidSignInInput(String message) {
            super(message);
        }
    }

    private CommonResult<User> authenticate(SignInInput input) {
        User user = userMapper.selectActiveByIdentifier(input.identifier, input.identifier.matches(PHONE_LOGIN));
        // Always run the same encoder check for well-formed attempts, including absent or locked users.
        boolean matches = passwordMatches(input.password, user == null ? null : user.getPassword());
        CommonResult<User> result = new CommonResult<>();
        if (!matches || user == null || !user.hasActiveRole()) {
            result.setNotFound();
            return result;
        }

        user.setToken(jwtUtil.buildToken(user));
        user.setPassword(null);
        result.setOK(user);
        return result;
    }

    @Override
    public CommonResult<User> insert(User user) {
        String validationError = validateManagedUser(user);
        if (validationError != null) {
            return CommonResult.validateFailed(validationError);
        }
        user.setUsername(user.getUsername().trim());
        user.setName(user.getName().trim());
        user.setTelephone(user.getTelephone().trim());
        CommonResult<User> result = new CommonResult<>();
        LambdaQueryWrapper<User> wrapper1 = new LambdaQueryWrapper<>();
        wrapper1.eq(User::getUsername, user.getUsername());
        User exist1 = userMapper.selectOne(wrapper1);

        LambdaQueryWrapper<User> wrapper2 = new LambdaQueryWrapper<>();
        wrapper2.eq(User::getTelephone, user.getTelephone());
        User exist2 = userMapper.selectOne(wrapper2);

        if (exist1 != null) {
            result.usernameExist(); //104
        } else if (exist2 != null) {
            result.phoneExist(); //105
        } else {
            user.setId(null);
            user.setToken(null);
            user.setPassword(encodePassword(user.getPassword()));
            if (user.getIdNum() != null && !user.getIdNum().isBlank()) {
                user.setIdNum(user.getIdNum().trim());
                LocalDate birthday = birthdayFromIdNumber(user.getIdNum());
                user.setBirthday(birthday);
                user.setAge(Period.between(birthday, BusinessTime.today()).getYears());
            } else {
                user.setIdNum(null);
                if (user.getBirthday() != null) {
                    user.setAge(Period.between(user.getBirthday(), BusinessTime.today()).getYears());
                }
            }
            if (user.getPoint() == null) {
                user.setPoint(0);
            }
            int i = userMapper.insert(user);
            if (i <= 0) {
                result.setNotInserted(); //101
            } else {
                result.setOK(user);
            }
        }
        return result;
    }

    @Override
    @Transactional
    public CommonResult<LocalDate> update(User user) {
        if (user == null || user.getId() == null) {
            return CommonResult.validateFailed("用户编号不能为空");
        }
        User existing = userMapper.selectById(user.getId());
        if (existing == null) return CommonResult.notFound("用户不存在");
        if (Integer.valueOf(0).equals(user.getRoleId())) {
            if (Integer.valueOf(1).equals(existing.getRoleId())) {
                return CommonResult.forbidden("不能注销管理员账号");
            }
            // Do not assign a nonexistent role or overwrite the profile on deactivation.
            userMapper.revokeSessions(existing.getId(), true);
            return new CommonResult<>();
        }
        boolean roleChanged = user.getRoleId() != null && !user.getRoleId().equals(existing.getRoleId());
        if (roleChanged && (Integer.valueOf(1).equals(existing.getRoleId()) || user.getRoleId() == 1)) {
            return CommonResult.forbidden("不能通过资料编辑变更管理员权限");
        }
        String validationError = validateUpdate(user);
        if (validationError != null) {
            return CommonResult.validateFailed(validationError);
        }
        if (user.getUsername() != null) {
            user.setUsername(user.getUsername().trim());
            LambdaQueryWrapper<User> usernameQuery = new LambdaQueryWrapper<>();
            usernameQuery.eq(User::getUsername, user.getUsername()).ne(User::getId, user.getId());
            if (userMapper.selectCount(usernameQuery) > 0) {
                return CommonResult.failed(ResultCode.usernameExist);
            }
        }
        if (user.getTelephone() != null) {
            user.setTelephone(user.getTelephone().trim());
            LambdaQueryWrapper<User> phoneQuery = new LambdaQueryWrapper<>();
            phoneQuery.eq(User::getTelephone, user.getTelephone()).ne(User::getId, user.getId());
            if (userMapper.selectCount(phoneQuery) > 0) {
                return CommonResult.failed(ResultCode.telephoneExist);
            }
        }
        if (user.getName() != null) {
            user.setName(user.getName().trim());
        }
        if (user.getIdNum() != null && !user.getIdNum().isBlank()) {
            user.setIdNum(user.getIdNum().trim());
            LambdaQueryWrapper<User> idNumberQuery = new LambdaQueryWrapper<>();
            idNumberQuery.eq(User::getIdNum, user.getIdNum()).ne(User::getId, user.getId());
            if (userMapper.selectCount(idNumberQuery) > 0) {
                return CommonResult.validateFailed("身份证号已被使用");
            }
            user.setBirthday(birthdayFromIdNumber(user.getIdNum()));
        } else {
            user.setIdNum(null);
        }
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            user.setPassword(null);
        } else {
            user.setPassword(encodePassword(user.getPassword()));
        }
        if (user.getBirthday() != null && !user.getBirthday().isAfter(BusinessTime.today())) {
            user.setAge(Period.between(user.getBirthday(), BusinessTime.today()).getYears());
        }
        int i = userMapper.updateById(user);
        CommonResult<LocalDate> result = new CommonResult<>(user.getBirthday());
        if (i <= 0) {
            result.setNotUpdate();
        } else if (roleChanged || user.getPassword() != null) {
            userMapper.revokeSessions(user.getId(), false);
        }
        return result;
    }

    @Override
    public CommonResult<List<User>> selectByUsername(String username) {
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(User::getUsername, username);
        List<User> list=baseMapper.selectList(queryWrapper);
        CommonResult<List<User>> result=new CommonResult<>(list);
        return result;
    }

    @Override
    public CommonResult<List<User>> selectByRid(int rid) {
        List<User> list=userMapper.selectByRid(rid);
        CommonResult<List<User>> result=new CommonResult<>(list);
        return result;
    }

    @Override
    public CommonResult<List<User>> selectByRidByPage(int rid, int current, int size) {
        current = Math.max(current, 1);
        size = Math.max(1, Math.min(size, 100));
        long offset = (long) (current - 1) * size;
        if (offset > Integer.MAX_VALUE) return CommonResult.validateFailed("页码超出范围");
        List<User> list = userMapper.selectByRidByPage(rid, (int) offset, size);
        int total = userMapper.countByRid(rid);
        CommonResult<List<User>> result = new CommonResult<>(String.valueOf(total), list);
        return result;
    }

    @Override
    public CommonResult<User> selectById(int id) {
        User user=userMapper.selectById(id);
        CommonResult<User> result=new CommonResult<>(user);
        return result;
    }

    @Override
    public CommonResult<List<User>> selectByNameOrIdNum(String searchName) {
        boolean identity = searchName.matches("[0-9]{17}[0-9Xx]");
        return new CommonResult<>(userMapper.selectByNameOrIdNum(
                identity ? null : searchName, identity ? searchName : null));
    }

    @Override
    public CommonResult<Integer> getSum(int rId) {
        return new CommonResult<>(userMapper.countByRid(rId));
    }

    @Override
    public CommonResult<Integer> getUsersSum() {
        return getSum(4);
    }

    @Override
    public CommonResult<Integer> getDoctorSum() {
        return getSum(3);
    }

    @Override
    public CommonResult<Integer> getWorkerSum() {
        return getSum(2);
    }

    private String encodePassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("密码不能为空");
        }
        return passwordEncoder.encode(rawPassword);
    }

    private boolean passwordMatches(String rawPassword, String storedPassword) {
        // Unencoded rows are never valid. The substitute hash can only pad the failed lookup.
        boolean encoded = storedPassword != null
                && storedPassword.matches("^\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}$");
        boolean verified = passwordEncoder.matches(rawPassword, encoded ? storedPassword : maskedPasswordHash);
        return encoded && verified;
    }

    private boolean validUsername(String name) {
        return name != null && name.trim().matches(USERNAME) && !name.trim().matches(PHONE_LOGIN);
    }

    private static boolean validPassword(String password, int minimum) {
        return password != null && password.length() <= 72 && !password.isBlank()
                && password.codePointCount(0, password.length()) >= minimum
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private String validateRegistration(User user) {
        if (user == null) {
            return "注册信息不能为空";
        }
        if (!validUsername(user.getUsername())) return NAME_ERROR;
        if (!validPassword(user.getPassword(), 8)) return PASSWORD_ERROR;
        if (user.getTelephone() == null || !user.getTelephone().matches("1[3-9]\\d{9}")) {
            return "手机号格式不正确";
        }
        if (user.getName() == null || user.getName().isBlank() || user.getName().trim().length() > 50) {
            return "姓名不能为空且不能超过50字";
        }
        try {
            birthdayFromIdNumber(user.getIdNum() == null ? "" : user.getIdNum().trim());
        } catch (IllegalArgumentException ex) {
            return ex.getMessage();
        }
        return validateOptionalProfileFields(user);
    }

    private String validateManagedUser(User user) {
        if (user == null) {
            return "用户信息不能为空";
        }
        if (user.getRoleId() == null || user.getRoleId() < 2 || user.getRoleId() > 4) {
            return "只能创建工作人员、医护人员或普通用户";
        }
        if (!validUsername(user.getUsername())) return NAME_ERROR;
        if (!validPassword(user.getPassword(), 8)) return PASSWORD_ERROR;
        if (user.getName() == null || user.getName().isBlank() || user.getName().trim().length() > 50) {
            return "姓名不能为空且不能超过50字";
        }
        if (user.getTelephone() == null || !user.getTelephone().trim().matches("1[3-9]\\d{9}")) {
            return "手机号格式不正确";
        }
        if (user.getIdNum() != null && !user.getIdNum().isBlank()) {
            try {
                birthdayFromIdNumber(user.getIdNum().trim());
            } catch (IllegalArgumentException ex) {
                return ex.getMessage();
            }
        }
        return validateOptionalProfileFields(user);
    }

    private String validateUpdate(User user) {
        if (user.getRoleId() != null && (user.getRoleId() < 0 || user.getRoleId() > 4)) {
            return "用户角色无效";
        }
        if (user.getUsername() != null && !validUsername(user.getUsername())) return NAME_ERROR;
        if (user.getPassword() != null && !user.getPassword().isEmpty()
                && !validPassword(user.getPassword(), 8)) return PASSWORD_ERROR;
        if (user.getName() != null && (user.getName().isBlank() || user.getName().trim().length() > 50)) {
            return "姓名不能为空且不能超过50字";
        }
        if (user.getTelephone() != null && !user.getTelephone().trim().matches("1[3-9]\\d{9}")) {
            return "手机号格式不正确";
        }
        if (user.getIdNum() != null && !user.getIdNum().isBlank()) {
            try {
                birthdayFromIdNumber(user.getIdNum().trim());
            } catch (IllegalArgumentException ex) {
                return ex.getMessage();
            }
        }
        return validateOptionalProfileFields(user);
    }

    private String validateOptionalProfileFields(User user) {
        if (user.getSex() != null && !user.getSex().isBlank()
                && !user.getSex().matches("男|女|0|1|2")) {
            return "性别信息无效";
        }
        if (user.getBirthday() != null && user.getBirthday().isAfter(BusinessTime.today())) {
            return "出生日期不能晚于今天";
        }
        if (user.getAddress() != null && user.getAddress().length() > 255) {
            return "地址不能超过255字";
        }
        if (user.getDepartment() != null && user.getDepartment().length() > 255) {
            return "部门不能超过255字";
        }
        return null;
    }

    private LocalDate birthdayFromIdNumber(String idNumber) {
        if (!idNumber.matches("^[1-9]\\d{5}(18|19|20)\\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\\d|3[01])\\d{3}[0-9Xx]$")) {
            throw new IllegalArgumentException("身份证号格式不正确");
        }
        try {
            LocalDate birthday = LocalDate.parse(idNumber.substring(6, 14), DateTimeFormatter.BASIC_ISO_DATE);
            if (birthday.isAfter(BusinessTime.today())) {
                throw new IllegalArgumentException("出生日期不能晚于今天");
            }
            return birthday;
        } catch (java.time.DateTimeException ex) {
            throw new IllegalArgumentException("身份证号中的出生日期无效");
        }
    }
}
