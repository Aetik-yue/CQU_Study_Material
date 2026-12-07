package com.cqu.gradecloud.outbox;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 本地事务消息表 Mapper。
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface BizOutboxEventMapper extends BaseMapper<BizOutboxEvent> {
}
