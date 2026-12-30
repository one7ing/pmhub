package com.laigeoffer.pmhub.workflow.apply.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.utils.file.DownloadWriter;
import com.laigeoffer.pmhub.workflow.apply.domain.ApplyFile;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyFileBindDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyFileDeleteDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyFileVO;
import com.laigeoffer.pmhub.workflow.apply.service.ApplyFileService;
import lombok.RequiredArgsConstructor;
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
import javax.validation.Valid;
import java.io.InputStream;
import java.util.List;

/**
 * 申报附件接口。
 * <p>
 * 附件先传后绑：上传时 applyId 为空，保存申报单时绑定；下载、列表和删除均在 Service 内鉴权。
 *
 * @author pmhub
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/workflow/apply/file")
public class ApplyFileController {

    private final ApplyFileService applyFileService;

    /**
     * 上传未绑定附件。
     */
    @RequiresPermissions("workflow:apply:submit")
    @PostMapping("/upload")
    public AjaxResult upload(@RequestParam("file") MultipartFile file) throws Exception {
        ApplyFileVO vo = applyFileService.upload(file);
        return AjaxResult.success(vo);
    }

    /**
     * 将上传后的附件绑定到申报单。申报保存接口也会自动绑定，该接口用于附件管理的独立重试场景。
     */
    @RequiresPermissions("workflow:apply:submit")
    @PostMapping("/bind")
    public AjaxResult bind(@Valid @RequestBody ApplyFileBindDTO dto) {
        applyFileService.bindFiles(dto.getApplyId(), dto.getAttachmentIds());
        return AjaxResult.success();
    }

    /**
     * 申报单附件列表。
     */
    @GetMapping("/list/{applyId}")
    public AjaxResult list(@PathVariable String applyId) {
        List<ApplyFileVO> files = applyFileService.listByApplyId(applyId);
        return AjaxResult.success(files);
    }

    /**
     * 手动重试将附件登记到系统文件中心。
     */
    @RequiresPermissions("workflow:apply:submit")
    @PostMapping("/{fileId}/retry-register")
    public AjaxResult retryRegister(@PathVariable String fileId) {
        Integer status = applyFileService.retryRegister(fileId);
        return AjaxResult.success("已重新同步到文件中心", status);
    }

    /**
     * 删除附件。
     */
    @RequiresPermissions("workflow:apply:submit")
    @PostMapping("/delete")
    public AjaxResult delete(@Valid @RequestBody ApplyFileDeleteDTO dto) {
        applyFileService.deleteFile(dto.getFileId());
        return AjaxResult.success();
    }

    /**
     * 下载附件。鉴权和物理文件检查均在写入响应前完成，异常交给全局异常处理返回 JSON。
     */
    @GetMapping("/download/{fileId}")
    public void download(@PathVariable String fileId, HttpServletResponse response) throws Exception {
        ApplyFile file = applyFileService.getForDownload(fileId);
        // 统一走公共下载写出：附件响应头 + Content-Length + 流式拷贝
        try (InputStream input = applyFileService.openContent(file)) {
            DownloadWriter.writeAttachment(response, input, file.getFileName(), file.getSizeBytes());
        }
    }

    /**
     * 保留旧版下载路径，避免已有页面书签或历史 fileUrl 立即失效。
     */
    @GetMapping("/download")
    public void downloadByParam(@RequestParam("fileId") String fileId, HttpServletResponse response) throws Exception {
        download(fileId, response);
    }
}
