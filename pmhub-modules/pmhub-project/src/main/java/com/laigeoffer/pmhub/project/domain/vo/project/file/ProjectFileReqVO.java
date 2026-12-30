package com.laigeoffer.pmhub.project.domain.vo.project.file;

/**
 * @author canghe
 * @date 2022-12-16 09:27
 */
public class ProjectFileReqVO {
    /**
     * 页码
     */
    private Integer pageNum = 1;
    /**
     * 页数
     */
    private Integer pageSize = 20;

    private String id;
    /**
     * 文件id
     */
    private String projectFileId;
    /**
     * 类型
     */
    private String type;
    /**
     * 传文件名+后缀
     */
    private String fileName;
    /**
     * 传整个路径
     */
    private String fileUrl;

    /**
     * 是否包含历史版本。默认只返回每个材料类型的最新一版
     */
    private Boolean includeHistory;

    /** 材料分类 */
    private String category;

    /** 文件族ID */
    private String groupId;

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getGroupId() {
        return groupId;
    }

    public void setGroupId(String groupId) {
        this.groupId = groupId;
    }

    public Boolean getIncludeHistory() {
        return includeHistory;
    }

    public void setIncludeHistory(Boolean includeHistory) {
        this.includeHistory = includeHistory;
    }

    public Integer getPageNum() {
        return pageNum;
    }

    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getProjectFileId() {
        return projectFileId;
    }

    public void setProjectFileId(String projectFileId) {
        this.projectFileId = projectFileId;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getFileUrl() {
        return fileUrl;
    }

    public void setFileUrl(String fileUrl) {
        this.fileUrl = fileUrl;
    }
}
