package com.cecsmsserve.mapper;

import com.cecsmsserve.entity.User;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cecsmsserve.entity.vo.SignedUserList;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.HashMap;
import java.util.List;

/**
 * <p>
 *  Mapper 接口
 * </p>
 *
 * @author GoatCode
 * @since 2024-07-15
 */
public interface UserMapper extends BaseMapper<User> {

    @Select("SELECT name,sex,age,telephone FROM user WHERE id=#{id}")
    SignedUserList selectUserList(int id);

    String ACTIVE_USERS = " FROM `user` u LEFT JOIN account_state s ON u.id=s.user_id "
            + "WHERE COALESCE(s.disabled, FALSE)=FALSE AND ";
    String LOGIN_FIELDS = "SELECT u.id, u.username, u.name, u.roleId, u.password, "
            + "COALESCE(s.session_version,0) AS sessionVersion";

    // Both identifiers must apply the same account state and session version predicates.
    @Select(LOGIN_FIELDS + ACTIVE_USERS
            + "((#{byPhone}=TRUE AND u.telephone=#{login}) OR (#{byPhone}=FALSE AND u.username=#{login}))")
    User selectActiveByIdentifier(@Param("login") String login, @Param("byPhone") boolean byPhone);

    @Select("SELECT u.id, u.roleId, COALESCE(s.session_version,0) AS sessionVersion"
            + ACTIVE_USERS + "u.id=#{id}")
    User findActiveSession(@Param("id") int id);

    @Insert("INSERT INTO account_state (user_id, session_version, disabled) VALUES (#{id}, 1, #{disable}) "
            + "ON DUPLICATE KEY UPDATE session_version=session_version+1, disabled=(disabled OR #{disable})")
    int revokeSessions(@Param("id") int id, @Param("disable") boolean disable);

    @Select("SELECT COUNT(*)" + ACTIVE_USERS + "u.roleId=#{rid}")
    int countByRid(@Param("rid") int rid);

    @Select("SELECT u.*" + ACTIVE_USERS + "u.roleId=#{rid} ORDER BY u.id")
    List<User> selectByRid(@Param("rid") int rid);

    @Select("SELECT u.*" + ACTIVE_USERS + "u.roleId=#{rid} ORDER BY u.id LIMIT #{start},#{size}")
    List<User> selectByRidByPage(
            @Param("rid") int rid,
            @Param("start") int start,
            @Param("size") int size);

    @Select("SELECT u.*" + ACTIVE_USERS + "(u.name = #{name} OR u.idNum = #{idNum})")
    List<User> selectByNameOrIdNum(@Param("name") String name, @Param("idNum") String idNum);

    List<HashMap<String, Object>> getUsersSum();

    @Update("UPDATE user SET point = COALESCE(point, 0) + #{points} WHERE id = #{id}")
    int addPoints(@Param("id") Integer id, @Param("points") int points);
}
