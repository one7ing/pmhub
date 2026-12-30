package com.laigeoffer.pmhub.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laigeoffer.pmhub.system.async.SysAsyncTask;
import org.apache.ibatis.annotations.Mapper;

/**
 * system 异步任务 Mapper（置于 mapper 包下以被 @MapperScan 扫描）。
 *
 * @author pmhub
 */
@Mapper
public interface SysAsyncTaskMapper extends BaseMapper<SysAsyncTask> {
}