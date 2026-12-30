package com.laigeoffer.pmhub.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laigeoffer.pmhub.project.async.AsyncTask;
import org.apache.ibatis.annotations.Mapper;

/**
 * 异步任务 Mapper。
 *
 * @author pmhub
 */
@Mapper
public interface AsyncTaskMapper extends BaseMapper<AsyncTask> {
}
