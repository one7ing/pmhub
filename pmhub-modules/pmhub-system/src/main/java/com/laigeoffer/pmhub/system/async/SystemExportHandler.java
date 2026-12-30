package com.laigeoffer.pmhub.system.async;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysDictData;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysDictType;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysLogininfor;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysOperLog;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysRole;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.base.core.utils.poi.ExcelUtil;
import com.laigeoffer.pmhub.system.domain.SysConfig;
import com.laigeoffer.pmhub.system.domain.SysPost;
import com.laigeoffer.pmhub.system.service.ISysConfigService;
import com.laigeoffer.pmhub.system.service.ISysDictDataService;
import com.laigeoffer.pmhub.system.service.ISysDictTypeService;
import com.laigeoffer.pmhub.system.service.ISysLogininforService;
import com.laigeoffer.pmhub.system.service.ISysOperLogService;
import com.laigeoffer.pmhub.system.service.ISysPostService;
import com.laigeoffer.pmhub.system.service.ISysRoleService;
import com.laigeoffer.pmhub.system.service.ISysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * system 8 类导出统一 Handler：按页查询并分批追加写入 Excel，避免大数据量一次性加载。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SystemExportHandler implements AsyncTaskHandler {

    /** 每页查询行数：日志类大表按 2000 行分批写入 */
    private static final int EXPORT_PAGE_SIZE = 2000;

    private final ISysUserService userService;
    private final ISysRoleService roleService;
    private final ISysConfigService configService;
    private final ISysDictTypeService dictTypeService;
    private final ISysDictDataService dictDataService;
    private final ISysPostService postService;
    private final ISysOperLogService operLogService;
    private final ISysLogininforService logininforService;
    private final ObjectMapper objectMapper;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return SysExportBizTypeEnum.SYS_USER_EXPORT.name();
    }

    @Override
    public List<String> supportedBizTypes() {
        List<String> types = new ArrayList<>();
        for (SysExportBizTypeEnum value : SysExportBizTypeEnum.values()) {
            types.add(value.name());
        }
        return types;
    }

    @Override
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        SysExportBizTypeEnum meta = SysExportBizTypeEnum.fromName(context.getBizType());
        if (meta == null) {
            throw new ServiceException("不支持的导出类型：" + context.getBizType());
        }
        // 按业务类型分发到强类型查询方法，保留原有 Service 层数据权限拦截
        switch (meta) {
            case SYS_USER_EXPORT:
                return exportTyped(meta, context, SysUser.class, userService::selectUserList);
            case SYS_ROLE_EXPORT:
                return exportTyped(meta, context, SysRole.class, roleService::selectRoleList);
            case SYS_CONFIG_EXPORT:
                return exportTyped(meta, context, SysConfig.class, configService::selectConfigList);
            case SYS_DICT_TYPE_EXPORT:
                return exportTyped(meta, context, SysDictType.class, dictTypeService::selectDictTypeList);
            case SYS_DICT_DATA_EXPORT:
                return exportTyped(meta, context, SysDictData.class, dictDataService::selectDictDataList);
            case SYS_POST_EXPORT:
                return exportTyped(meta, context, SysPost.class, postService::selectPostList);
            case SYS_OPERLOG_EXPORT:
                return exportTyped(meta, context, SysOperLog.class, operLogService::selectOperLogList);
            case SYS_LOGININFOR_EXPORT:
                return exportTyped(meta, context, SysLogininfor.class, logininforService::selectLogininforList);
            default:
                throw new ServiceException("不支持的导出类型：" + context.getBizType());
        }
    }

    /**
     * 解析查询参数后进入通用分页导出。
     */
    private <E> AsyncTaskExecutionResult exportTyped(SysExportBizTypeEnum meta, AsyncTaskContext context,
                                                     Class<E> queryType, Function<E, List<E>> loader) {
        E query = convertQuery(context, queryType);
        return exportPaged(meta, context, query, loader, queryType);
    }

    /**
     * 把任务参数转换为查询实体。
     */
    private <E> E convertQuery(AsyncTaskContext context, Class<E> queryType) {
        Map<String, Object> params = context.getParams();
        try {
            if (params == null || params.isEmpty()) {
                return queryType.getDeclaredConstructor().newInstance();
            }
            return objectMapper.convertValue(params, queryType);
        } catch (Exception e) {
            log.error("system 导出参数解析失败, taskId={}, queryType={}", context.getTaskId(), queryType.getName(), e);
            throw new ServiceException("导出条件解析失败，请重新发起导出");
        }
    }

    /**
     * 通用分页导出：首屏取总数，后续页按 2000 行追加写入，结束时生成结果文件。
     *
     * @param loader 原始列表查询方法（分页由 PageHelper 线程上下文控制）
     */
    private <E> AsyncTaskExecutionResult exportPaged(SysExportBizTypeEnum meta,
                                                     AsyncTaskContext context,
                                                     E query,
                                                     Function<E, List<E>> loader,
                                                     Class<E> entityClass) {
        Path tempFile = null;
        ProgressReporter reporter = context.getProgressReporter();
        try {
            tempFile = Files.createTempFile("pmhub-system-export-", ".xlsx");
            ExcelUtil<E> excel = new ExcelUtil<>(entityClass);
            long processed = 0L;
            long total = 0L;
            int pageNum = 1;
            try (OutputStream out = Files.newOutputStream(tempFile)) {
                excel.beginPageExport(meta.getSheetName());
                // 首屏开启 count 查询拿到总数，用于进度条总量
                PageHelper.startPage(pageNum, EXPORT_PAGE_SIZE, true);
                List<E> page = loader.apply(query);
                if (page == null) {
                    page = new ArrayList<>();
                }
                total = new PageInfo<>(page).getTotal();
                long progressTotal = total > 0 ? total : 1L;
                // 只更新总数，保持引擎已设置的 PROCESSING 阶段不被重置
                reporter.setTotal(context.getTaskId(), progressTotal);
                reporter.setStage(context.getTaskId(), ProgressStage.PROCESSING);
                while (!page.isEmpty()) {
                    // 当前页写完后立即释放引用，历史页不会驻留内存
                    excel.appendPageRows(page);
                    int count = page.size();
                    reporter.markRange(context.getTaskId(), processed, count);
                    processed += count;
                    if (processed >= total || count < EXPORT_PAGE_SIZE) {
                        break;
                    }
                    pageNum++;
                    PageHelper.startPage(pageNum, EXPORT_PAGE_SIZE, false);
                    page = loader.apply(query);
                    if (page == null) {
                        page = new ArrayList<>();
                    }
                }
                if (processed == 0L) {
                    // 空结果也推进到 100%，由终态阶段展示完成
                    reporter.mark(context.getTaskId(), 0);
                }
                excel.finishPageExport(out);
            }
            reporter.setStage(context.getTaskId(), ProgressStage.MERGING);
            String fileName = context.getTaskName() + "_"
                    + context.getTaskId().substring(0, Math.min(8, context.getTaskId().length())) + ".xlsx";
            String fileId;
            try (InputStream input = Files.newInputStream(tempFile)) {
                fileId = resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "system/async-result", input);
            }
            int totalCount = (int) Math.min(processed, Integer.MAX_VALUE);
            return AsyncTaskExecutionResult.exportSuccess(fileId, totalCount);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("system 导出执行失败, taskId={}, bizType={}", context.getTaskId(), meta.name(), e);
            throw new ServiceException("导出 " + meta.getTaskName() + " 失败，请稍后重试");
        } finally {
            // 防止分页线程变量残留到线程池下一次任务
            PageHelper.clearPage();
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (Exception e) {
                    log.warn("删除 system 导出临时文件失败, path={}", tempFile, e);
                }
            }
        }
    }
}