package com.laigeoffer.pmhub.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laigeoffer.pmhub.project.domain.TcPlanCase;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 计划内用例与执行结果。
 * <p>
 * 两个聚合查询放在 XML 里：列表页每行要显示「通过/失败/阻塞/跳过/未执行」的分布，
 * 按 plan_id 一次 group by 拿回来，比在 Java 里对每个计划循环 selectList 稳得多
 * （一个计划几百条用例、一页 20 个计划就是几千行）。
 *
 * @author pmhub
 */
public interface TcPlanCaseMapper extends BaseMapper<TcPlanCase> {

    /**
     * 按计划统计五种结果的数量，返回 planId + result + cnt 的明细行。
     */
    List<Map<String, Object>> countByPlanIds(@Param("planIds") List<String> planIds);

    /**
     * 按模块统计用例数量，用于报告里的模块分布。
     */
    List<Map<String, Object>> countByModule(@Param("planIds") List<String> planIds);
}
