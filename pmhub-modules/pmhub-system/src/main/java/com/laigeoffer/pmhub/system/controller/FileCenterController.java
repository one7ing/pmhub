package com.laigeoffer.pmhub.system.controller;

import com.laigeoffer.pmhub.api.system.domain.dto.FileCenterRecordDTO;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.file.DownloadWriter;
import com.laigeoffer.pmhub.base.security.annotation.InnerAuth;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.system.domain.SysFileRecord;
import com.laigeoffer.pmhub.system.domain.dto.SysFileQuery;
import com.laigeoffer.pmhub.system.domain.vo.FileCenterPageVO;
import com.laigeoffer.pmhub.system.service.SysFileRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

/**
 * 文件管理中心查询、下载与内部台账登记接口。
 */
@RestController
@RequestMapping("/system/file-center")
@RequiredArgsConstructor
public class FileCenterController {

    private final SysFileRecordService fileRecordService;
    private final FileStorage fileStorage;

    @PostMapping("/page")
    public R<FileCenterPageVO> page(@RequestBody(required = false) SysFileQuery query) {
        return R.ok(fileRecordService.page(query, currentUser()));
    }

    @GetMapping("/uploaders")
    public R<List<Map<String, Object>>> uploaders() {
        return R.ok(fileRecordService.listUploaders(currentUser()));
    }

    @GetMapping("/download/{id}")
    public void download(@PathVariable("id") String id, HttpServletResponse response) throws IOException {
        SysFileRecord record = fileRecordService.requireDownloadable(id, currentUser());
        // 统一附件下载响应头与流式输出
        try (InputStream input = fileStorage.open(record.getStorageKey())) {
            DownloadWriter.writeAttachment(response, input, record.getFileName(), record.getSizeBytes());
        }
    }

    @InnerAuth
    @PostMapping("/inner/register")
    public R<Void> innerRegister(@RequestBody FileCenterRecordDTO dto) {
        fileRecordService.register(dto);
        return R.ok();
    }

    @InnerAuth
    @PostMapping("/inner/remove")
    public R<Void> innerRemove(@RequestBody FileCenterRecordDTO dto) {
        if (dto == null) {
            throw new ServiceException("文件台账来源不能为空");
        }
        fileRecordService.remove(dto.getFileType(), dto.getSourceId());
        return R.ok();
    }

    private LoginUser currentUser() {
        return SecurityUtils.getLoginUser();
    }
}