package com.cecsmsserve.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cecsmsserve.entity.AgentAction;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface AgentActionMapper extends BaseMapper<AgentAction> {
    @Select("SELECT id FROM `user` WHERE id = #{userId} FOR UPDATE")
    Integer lockAccount(@Param("userId") Integer userId);
}
