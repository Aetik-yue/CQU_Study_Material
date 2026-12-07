package com.cqu.gradecloud.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.biz.entity.BizWarning;
import org.apache.ibatis.annotations.Mapper;

/**
 * 学业预警 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * <p>分包口径：biz_* 业务域 Mapper 归 biz/mapper（本接口），sys_* 平台域
 * Mapper 归 rbac/mapper；@MapperScan("com.cqu.gradecloud.**.mapper") 两者均覆盖。
 * 预警快照 upsert（同人同类型未解决则更新）在 M7 的 WarningEvaluator 中实现。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface BizWarningMapper extends BaseMapper<BizWarning> {
}
