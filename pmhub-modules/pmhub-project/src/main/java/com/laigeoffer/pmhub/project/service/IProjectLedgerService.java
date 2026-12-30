package com.laigeoffer.pmhub.project.service;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerDetailVO;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerExportVO;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerItemVO;
import com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerStatsVO;

import java.util.List;

/**
 * 项目台账：跨项目汇总与项目内只读台账摘要。
 *
 * @author pmhub
 */
public interface IProjectLedgerService {

    /**
     * 台账汇总分页（按数据范围）。
     */
    PageInfo<LedgerItemVO> pageLedger(int pageNum, int pageSize, String keyword, Integer runStage,
                                     String leaderName, Long collegeId);

    /**
     * 单项目台账只读摘要（进度、工作项完成、周期、预算执行）。
     */
    LedgerDetailVO detail(String projectId);

    /**
     * 台账导出，数据范围与列表一致：能看多少导多少。
     */
    List<LedgerExportVO> exportLedger(String keyword, Integer runStage, String leaderName, Long collegeId);

    /**
     * 台账汇总 KPI（项目数、整体完成率、预算执行）。
     */
    LedgerStatsVO stats();
}