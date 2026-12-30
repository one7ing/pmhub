package com.laigeoffer.pmhub.project.async;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.metadata.WriteSheet;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.base.core.utils.DateUtils;
import com.laigeoffer.pmhub.base.core.utils.PageLimits;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectExportVO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectResVO;
import com.laigeoffer.pmhub.project.service.ProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 项目列表异步导出执行器。
 * <p>
 * 复用项目列表 Service 的分页查询与数据范围，异步线程由任务框架恢复登录上下文，
 * 导出结果与页面“我的项目”当前筛选条件一致。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectExportAsyncExecutor implements AsyncTaskHandler {

    private static final int EXPORT_PAGE_SIZE = PageLimits.MAX_PAGE_SIZE;

    private final ProjectService projectService;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return AsyncTaskService.BIZ_PROJECT_EXPORT;
    }

    @Override
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        ProjectReqVO query = buildQuery(context.getParams());
        String fileName = context.getTaskName() + ".xlsx";
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("pmhub-project-export-", ".xlsx");
            int total = writeExcel(context, tempFile, query);
            if (total == 0) {
                throw new ServiceException("当前筛选条件下没有可导出的项目");
            }
            context.getProgressReporter().setStage(context.getTaskId(), ProgressStage.MERGING);
            String fileId;
            try (InputStream in = Files.newInputStream(tempFile)) {
                fileId = resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "async/project-export", in);
            }
            return AsyncTaskExecutionResult.exportSuccess(fileId, total);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("生成项目列表异步导出文件失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("生成项目导出 Excel 文件失败，请稍后重试");
        } finally {
            deleteTempFile(tempFile);
        }
    }

    /**
     * 按列表页同一分页查询逐页写入 Excel，并同步上报位图进度。
     */
    private int writeExcel(AsyncTaskContext context, Path tempFile, ProjectReqVO query) throws Exception {
        String taskId = context.getTaskId();
        int pageNum = 1;
        int total = 0;
        boolean progressInitialized = false;
        try (OutputStream out = Files.newOutputStream(tempFile);
             ExcelWriter writer = EasyExcel.write(out, ProjectExportVO.class).build()) {
            WriteSheet sheet = EasyExcel.writerSheet("项目列表").build();
            while (true) {
                query.setPageNum(pageNum);
                query.setPageSize(EXPORT_PAGE_SIZE);
                PageInfo<ProjectResVO> page = projectService.list(query);
                List<ProjectResVO> rows = page == null ? null : page.getList();
                if (rows == null || rows.isEmpty()) {
                    break;
                }
                if (!progressInitialized) {
                    long pageTotal = page.getTotal() > 0 ? page.getTotal() : rows.size();
                    context.getProgressReporter().init(taskId, pageTotal);
                    progressInitialized = true;
                }
                List<ProjectExportVO> exportRows = new ArrayList<>(rows.size());
                for (ProjectResVO row : rows) {
                    exportRows.add(toExportVO(row));
                }
                writer.write(exportRows, sheet);
                context.getProgressReporter().markRange(taskId, total, exportRows.size());
                total += exportRows.size();
                if (rows.size() < EXPORT_PAGE_SIZE) {
                    break;
                }
                pageNum++;
            }
        }
        if (!progressInitialized) {
            context.getProgressReporter().init(taskId, 0);
        }
        return total;
    }

    private ProjectReqVO buildQuery(Map<String, Object> params) {
        Map<String, Object> source = params == null ? Collections.emptyMap() : params;
        ProjectReqVO query = new ProjectReqVO();
        // 固定走“我的项目”查询器，与项目列表页使用同一数据范围和筛选 SQL
        query.setType("my");
        query.setKeyword(asString(source.get("keyword")));
        query.setLeaderName(asString(source.get("leaderName")));
        query.setDeadlineStatus(asString(source.get("deadlineStatus")));
        query.setSortField(asString(source.get("sortField")));
        query.setSortOrder(asString(source.get("sortOrder")));
        query.setCollegeId(asLong(source.get("collegeId")));
        query.setRunStage(asInteger(source.get("runStage")));
        return query;
    }

    private ProjectExportVO toExportVO(ProjectResVO row) {
        ProjectExportVO vo = new ProjectExportVO();
        vo.setProjectCode(nullToEmpty(row.getProjectCode()));
        vo.setProjectName(nullToEmpty(row.getProjectName()));
        vo.setRunStageName(nullToEmpty(row.getRunStageName()));
        String leader = StringUtils.isNotBlank(row.getLeaderName()) ? row.getLeaderName() : row.getNickName();
        vo.setLeaderName(nullToEmpty(leader));
        vo.setCollegeName(nullToEmpty(row.getCollegeName()));
        vo.setCloseBeginTime(row.getCloseBeginTime() == null ? "" : DateUtils.dateTime(row.getCloseBeginTime()));
        vo.setCloseEndTime(row.getCloseEndTime() == null ? "" : DateUtils.dateTime(row.getCloseEndTime()));
        BigDecimal process = row.getProjectProcess();
        vo.setProgress(process == null ? "0%" : process.setScale(0, RoundingMode.HALF_UP) + "%");
        vo.setTaskCount(row.getTaskCount() == null ? 0 : row.getTaskCount());
        return vo;
    }

    
    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String asString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private Integer asInteger(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.valueOf(String.valueOf(value).trim());
    }

    private Long asLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    private void deleteTempFile(Path tempFile) {
        if (tempFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(tempFile);
        } catch (Exception e) {
            log.warn("删除项目导出临时文件失败, path={}", tempFile, e);
        }
    }
}