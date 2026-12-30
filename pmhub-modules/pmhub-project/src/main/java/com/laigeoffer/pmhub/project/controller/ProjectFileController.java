package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.file.DownloadWriter;
import com.laigeoffer.pmhub.project.domain.ProjectFile;
import com.laigeoffer.pmhub.project.domain.vo.project.file.ProjectFileBatchReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.file.ProjectFileIdsVO;
import com.laigeoffer.pmhub.project.domain.vo.project.file.ProjectFileReqVO;
import com.laigeoffer.pmhub.project.service.ProjectFileService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 项目文件接口。
 *
 * @author pmhub
 */
@Slf4j
@RestController
@RequestMapping("/project/file")
public class ProjectFileController {

    private final ProjectFileService projectFileService;

    public ProjectFileController(ProjectFileService projectFileService) {
        this.projectFileService = projectFileService;
    }

    /**
     * 文件列表。文件按项目成员鉴权，不再叠加无法匹配的菜单权限串。
     */
    @RequiresPermissions("project:file:queryFileList")
    @PostMapping("/list")
    public AjaxResult list(@RequestBody ProjectFileReqVO request) {
        return AjaxResult.success(projectFileService.queryFileList(request));
    }

    /**
     * 项目材料上传（新版本通过 groupId 传入，统一走 FileStorage 文件中心链路）。
     */
    @RequiresPermissions("project:file:upload")
    @PostMapping("/upload")
    public AjaxResult upload(@RequestParam("file") MultipartFile file,
                             @RequestParam("id") String id,
                             @RequestParam(value = "type", required = false, defaultValue = "project") String type,
                             @RequestParam(value = "bizType", required = false) String bizType,
                             @RequestParam(value = "category", required = false) String category,
                             @RequestParam(value = "groupId", required = false) String groupId) throws Exception {
        if (file.isEmpty()) {
            throw new ServiceException("上传文件不能为空");
        }
        if (!"project".equals(type)) {
            throw new ServiceException("仅支持项目材料上传");
        }
        String materialCategory = category != null ? category : bizType;
        return AjaxResult.success(projectFileService.uploadProjectFile(file, id, materialCategory, groupId));
    }

    /**
     * 某一文件族的历史版本；未传 groupId 时兼容按项目和分类查询。
     */
    @RequiresPermissions("project:file:queryFileList")
    @GetMapping("/versions")
    public AjaxResult versions(@RequestParam(required = false) String projectId,
                               @RequestParam(required = false) String bizType,
                               @RequestParam(required = false) String groupId) {
        if (groupId != null && !groupId.trim().isEmpty()) {
            return AjaxResult.success(projectFileService.queryVersionsByGroup(groupId));
        }
        return AjaxResult.success(projectFileService.queryVersions(projectId, bizType));
    }

    /**
     * 将指定历史版本设为最新。
     */
    @RequiresPermissions("project:file:rename")
    @PostMapping("/switch-latest")
    public AjaxResult switchLatest(@RequestParam String fileId) {
        projectFileService.switchLatest(fileId);
        return AjaxResult.success();
    }

    /**
     * 修改展示文件名，不重命名物理存储文件。
     */
    @RequiresPermissions("project:file:rename")
    @PostMapping("/rename")
    public AjaxResult rename(@RequestBody ProjectFileReqVO request) {
        projectFileService.rename(request);
        return AjaxResult.success();
    }

    /**
     * 批量逻辑删除。
     */
    @RequiresPermissions("project:file:delete")
    @PostMapping("/delete")
    public AjaxResult delete(@RequestBody ProjectFileIdsVO request) {
        projectFileService.deleteFileList(request);
        return AjaxResult.success();
    }

    /**
     * 手动重试将文件登记到系统文件中心。
     */
    @RequiresPermissions("project:file:upload")
    @PostMapping("/{fileId}/retry-register")
    public AjaxResult retryRegister(@PathVariable String fileId) {
        Integer status = projectFileService.retryRegister(fileId);
        return AjaxResult.success("已重新同步到文件中心", status);
    }

    /**
     * 按文件ID下载，按 storageKey 读取物理内容，响应头使用原始文件名。
     */
    @RequiresPermissions("project:file:queryFileList")
    @GetMapping("/download/{fileId}")
    public void download(@PathVariable String fileId, HttpServletResponse response) throws IOException {
        ProjectFile file = projectFileService.assertDownloadable(Collections.singletonList(fileId)).get(0);
        writeAttachment(response, file);
    }

    /**
     * 筛选条件下的全部最新文件 ID，供前端“下载全部”使用，避免只打包当前分页。
     */
    @RequiresPermissions("project:file:queryFileList")
    @PostMapping("/query-ids")
    public AjaxResult queryIds(@RequestBody ProjectFileReqVO request) {
        return AjaxResult.success(projectFileService.queryLatestFileIds(request));
    }

    /**
     * 批量下载，请求体为 JSON：{"ids":["..."]}。
     */
    @RequiresPermissions("project:file:queryFileList")
    @PostMapping("/batch-download")
    public void batchDownload(@RequestBody ProjectFileBatchReqVO request, HttpServletResponse response) {
        List<String> ids = request == null ? Collections.emptyList() : request.getIds();
        writeZip(response, ids);
    }

    private void writeAttachment(HttpServletResponse response, ProjectFile file) throws IOException {
        // 输入流由 DownloadWriter 读取，响应头与流式写出统一走公共实现
        try (InputStream input = projectFileService.openContent(file)) {
            DownloadWriter.writeAttachment(response, input, file.getFileName(), file.getSizeBytes());
        }
    }

    private void writeZip(HttpServletResponse response, List<String> ids) {
        List<ProjectFile> files = projectFileService.assertDownloadable(ids);
        List<ProjectFile> existing = files.stream()
                .filter(f -> {
                    boolean present = projectFileService.existsContent(f);
                    if (!present) {
                        log.warn("[批量下载] 物理文件缺失，已跳过: fileId={}, fileName={}",
                                f.getId(), f.getFileName());
                    }
                    return present;
                })
                .collect(Collectors.toList());
        if (existing.isEmpty()) {
            throw new ServiceException("所选文件在服务器上都不存在，请联系管理员");
        }
        try {
            DownloadWriter.writeHeaders(response, "项目文件批量下载.zip", "application/zip", null);
            projectFileService.writeZip(response.getOutputStream(), existing);
        } catch (IOException e) {
            log.error("批量下载失败, 文件数={}", existing.size(), e);
            throw new ServiceException("批量下载失败，请稍后重试");
        }
    }
}
