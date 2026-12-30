package com.laigeoffer.pmhub.project.async;

import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressStage;
import com.laigeoffer.pmhub.project.service.ITestReportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 测试报告 Word 文档异步导出执行器：按模板组件顺序输出标题、统计段落与表格。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportExportAsyncExecutor implements AsyncTaskHandler {

    private final ITestReportService reportService;
    private final AsyncTaskResultFileStore resultFileStore;

    @Override
    public String bizType() {
        return AsyncTaskService.BIZ_TEST_REPORT_EXPORT;
    }

    @Override
    @SuppressWarnings("unchecked")
    public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
        Map<String, Object> params = context.getParams();
        Object rawId = params.get("reportId");
        String reportId = rawId == null ? null : String.valueOf(rawId).trim();
        if (reportId == null || reportId.isEmpty()) {
            throw new ServiceException("报告 ID 不能为空");
        }
        context.getProgressReporter().init(context.getTaskId(), 1);
        Map<String, Object> detail = reportService.reportDetail(reportId);
        Map<String, Object> report = (Map<String, Object>) detail.get("report");
        String reportName = report.get("name") == null ? context.getTaskName() : String.valueOf(report.get("name"));
        String fileName = reportName + ".docx";
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("pmhub-report-export-", ".docx");
            try (XWPFDocument document = new XWPFDocument();
                 OutputStream out = Files.newOutputStream(tempFile)) {
                writeDocument(document, detail);
                document.write(out);
            }
            context.getProgressReporter().mark(context.getTaskId(), 0);
            context.getProgressReporter().setStage(context.getTaskId(), ProgressStage.MERGING);
            String fileId;
            try (InputStream in = Files.newInputStream(tempFile)) {
                fileId = resultFileStore.save(context.getTaskId(), context.getBizType(), context.getProjectId(),
                        context.getUserId(), context.getUsername(), fileName, "async/report-export", in);
            }
            return AsyncTaskExecutionResult.exportSuccess(fileId, 1);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("生成报告导出文档失败, taskId={}", context.getTaskId(), e);
            throw new ServiceException("生成报告文档失败，请稍后重试");
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (Exception ignored) {
                    // 临时文件清理失败不影响主流程
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void writeDocument(XWPFDocument document, Map<String, Object> detail) {
        Map<String, Object> report = (Map<String, Object>) detail.get("report");
        Map<String, Object> overview = (Map<String, Object>) detail.get("overview");
        Map<String, Object> template = (Map<String, Object>) detail.get("template");
        List<Map<String, Object>> plans = (List<Map<String, Object>>) detail.get("plans");
        List<Map<String, Object>> defects = (List<Map<String, Object>>) detail.get("defects");
        List<Map<String, Object>> components = (List<Map<String, Object>>) template.get("components");

        XWPFParagraph title = document.createParagraph();
        title.setAlignment(org.apache.poi.xwpf.usermodel.ParagraphAlignment.CENTER);
        title.createRun().setText(report.get("name") == null ? "测试报告" : String.valueOf(report.get("name")));
        title.getRuns().get(0).setBold(true);
        title.getRuns().get(0).setFontSize(18);

        List<Map<String, Object>> safeComponents = new ArrayList<>();
        if (components != null) {
            for (Map<String, Object> component : components) {
                if (component != null && component.get("type") != null) {
                    safeComponents.add(component);
                }
            }
        }
        for (Map<String, Object> component : safeComponents) {
            String type = String.valueOf(component.get("type"));
            String componentTitle = component.get("title") == null ? "" : String.valueOf(component.get("title"));
            addHeading(document, componentTitle);
            switch (type) {
                case "OVERVIEW":
                    writeOverview(document, report, overview, plans);
                    break;
                case "CASE_RESULT_DIST":
                    writeNamedValues(document, (List<Map<String, Object>>) detail.get("distribution"));
                    break;
                case "CASE_MODULE_DIST":
                    writeNamedValues(document, (List<Map<String, Object>>) detail.get("moduleDistribution"));
                    break;
                case "DEFECT_PRIORITY_DIST":
                    writeNamedValues(document, (List<Map<String, Object>>) detail.get("defectPriorityDistribution"));
                    break;
                case "DEFECT_LIST":
                    writeDefects(document, defects);
                    break;
                case "RICH_TEXT":
                    String content = component.get("content") == null ? "" : String.valueOf(component.get("content"));
                    document.createParagraph().createRun().setText(stripHtml(content));
                    break;
                default:
                    break;
            }
        }
    }

    private void addHeading(XWPFDocument document, String text) {
        XWPFParagraph paragraph = document.createParagraph();
        paragraph.setSpacingBefore(200);
        paragraph.createRun().setText(text);
        paragraph.getRuns().get(0).setBold(true);
        paragraph.getRuns().get(0).setFontSize(14);
    }

    @SuppressWarnings("unchecked")
    private void writeOverview(XWPFDocument document, Map<String, Object> report, Map<String, Object> overview,
                               List<Map<String, Object>> plans) {
        document.createParagraph().createRun().setText(
                "测试人员：" + text(report.get("testerName"))
                        + "    关联项目：" + text(report.get("projectName"))
                        + "    合计用例：" + text(overview.get("total"))
                        + "    已测：" + text(overview.get("executed"))
                        + "    通过率：" + text(overview.get("passRate")) + "%"
                        + "    缺陷数：" + text(overview.get("defectCount")));
        if (plans != null && !plans.isEmpty()) {
            XWPFTable table = document.createTable(plans.size() + 1, 6);
            String[] headers = {"关联测试计划", "通过率", "已测用例", "结果分布", "缺陷数", "缺陷优先级分布"};
            setRow(table.getRow(0), headers);
            for (int i = 0; i < plans.size(); i++) {
                Map<String, Object> plan = plans.get(i);
                setRow(table.getRow(i + 1), new String[]{
                        text(plan.get("planName")),
                        text(plan.get("passRate")) + "%",
                        text(plan.get("caseExecuted")) + "/" + text(plan.get("caseTotal")),
                        joinNamedValues((List<Map<String, Object>>) plan.get("distribution")),
                        text(plan.get("defectCount")),
                        joinNamedValues((List<Map<String, Object>>) plan.get("defectPriorityDistribution"))
                });
            }
        }
        Object summary = report.get("summary");
        if (summary != null && !String.valueOf(summary).isBlank()) {
            document.createParagraph().createRun().setText("总结：" + stripHtml(String.valueOf(summary)));
        }
    }

    private void writeNamedValues(XWPFDocument document, List<Map<String, Object>> values) {
        if (values == null || values.isEmpty()) {
            document.createParagraph().createRun().setText("暂无数据");
            return;
        }
        String joined = joinNamedValues(values);
        if (joined.isEmpty()) {
            joined = "暂无数据";
        }
        document.createParagraph().createRun().setText(joined);
    }

    private String joinNamedValues(List<Map<String, Object>> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map<String, Object> item : values) {
            if (item == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("  ");
            }
            sb.append(text(item.get("name"))).append(" ").append(text(item.get("value")));
        }
        return sb.toString();
    }

    private void writeDefects(XWPFDocument document, List<Map<String, Object>> defects) {
        if (defects == null || defects.isEmpty()) {
            document.createParagraph().createRun().setText("暂无缺陷列表");
            return;
        }
        XWPFTable table = document.createTable(defects.size() + 1, 5);
        setRow(table.getRow(0), new String[]{"编号", "缺陷名称", "优先级", "状态", "所属计划"});
        for (int i = 0; i < defects.size(); i++) {
            Map<String, Object> defect = defects.get(i);
            setRow(table.getRow(i + 1), new String[]{
                    text(defect.get("identifier")),
                    text(defect.get("taskName")),
                    text(defect.get("priorityName")),
                    text(defect.get("statusName")),
                    text(defect.get("planName"))
            });
        }
    }

    private void setRow(XWPFTableRow row, String[] values) {
        for (int i = 0; i < values.length; i++) {
            if (i < row.getTableCells().size()) {
                row.getCell(i).setText(values[i] == null ? "" : values[i]);
            }
        }
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String stripHtml(String html) {
        return html == null ? "" : html.replaceAll("<[^>]+>", "").replace("&nbsp;", " ").trim();
    }
}