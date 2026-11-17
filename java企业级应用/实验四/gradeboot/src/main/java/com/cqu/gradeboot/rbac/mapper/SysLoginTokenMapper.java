package com.cqu.gradeboot.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradeboot.rbac.entity.SysLoginToken;
import org.apache.ibatis.annotations.Mapper;

/**
 * 登录令牌 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * <p>refresh token 的签发/轮换/吊销查询按 token_hash 唯一键与 user_id 索引进行。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysLoginTokenMapper extends BaseMapper<SysLoginToken> {
}
