package com.laigeoffer.pmhub.project.domain.vo.project.file;

import lombok.Data;

import java.util.List;

/**
 * 批量文件操作请求。
 *
 * @author pmhub
 */
@Data
public class ProjectFileBatchReqVO {

    /** 文件ID集合 */
    private List<String> ids;
}
