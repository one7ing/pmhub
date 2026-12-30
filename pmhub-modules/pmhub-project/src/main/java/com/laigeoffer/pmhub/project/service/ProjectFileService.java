package com.laigeoffer.pmhub.project.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.project.domain.ProjectFile;
import com.laigeoffer.pmhub.project.domain.vo.project.file.FileVO;
import com.laigeoffer.pmhub.project.domain.vo.project.file.ProjectFileIdsVO;
import com.laigeoffer.pmhub.project.domain.vo.project.file.ProjectFileReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.file.ProjectFileResVO;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/**
 * @author canghe
 * @date 2022-12-16 09:24
 */
public interface ProjectFileService extends IService<ProjectFile> {

    /**
     * 上传项目材料。groupId 为空时表示一份新材料，非空时表示在指定文件族下传新版本。
     */
    FileVO uploadProjectFile(MultipartFile file, String projectId, String category, String groupId);

    PageInfo<ProjectFileResVO> queryFileList(ProjectFileReqVO projectFileReqVO);

    void deleteFileList(ProjectFileIdsVO projectFileIdsVO);

    void rename(ProjectFileReqVO projectFileReqVO);

    /**
     * 把多个文件打成 zip 直接写到输出流。
     * <p>
     * 不再写临时文件：临时文件曾经是「全进程共用一个 tmp.zip」，
     * 两个人同时下载就互相截断，测出来 9 次并发的 zip 有 6 次打不开。
     * 边压边传既没有并发问题，也不占磁盘。
     *
     * @param out   响应输出流（方法内部不关闭，由容器管理）
     * @param files 待打包文件，磁盘上缺失的跳过而不是整包失败
     */
    void writeZip(OutputStream out, List<ProjectFile> files) throws IOException;

    /**
     * 校验当前用户能否下载这批文件，并返回有效记录。
     * <p>
     * 下载接口原来标着 @Anonymous，只要服务端口可达就能不带凭证拿走任意文件。
     * 现在把范围判定放回业务层，网关挡不住的那层由这里兜住。
     *
     * @return 去重后的文件记录（已过滤逻辑删除的）
     * @throws com.laigeoffer.pmhub.base.core.exception.ServiceException 有文件不存在或无权访问
     */
    List<ProjectFile> assertDownloadable(List<String> fileIds);

    /**
     * 打开文件内容流。物理文件缺失时记录日志并抛出业务异常。
     *
     * @param file 文件记录
     * @return 文件输入流，由调用方关闭
     */
    java.io.InputStream openContent(ProjectFile file);

    /**
     * 物理文件是否存在。
     */
    boolean existsContent(ProjectFile file);

    /**
     * 返回满足筛选条件的全部最新文件 ID，用于“下载全部”避免只下载当前分页。
     *
     * @param query 项目、分类、文件名筛选条件
     * @return 文件 ID 列表
     */
    List<String> queryLatestFileIds(ProjectFileReqVO query);

    /**
     * 某个项目某类材料的全部版本（倒序）。bizType 为空返回该项目所有类型。
     */
    List<ProjectFileResVO> queryVersions(String projectId, String bizType);

    /**
     * 查询某个文件族的版本列表。
     */
    List<ProjectFileResVO> queryVersionsByGroup(String groupId);

    /**
     * 把指定版本重新置为最新。
     * <p>
     * 学生传错了、想退回上一版时用。不做物理删除：
     * 已经流转到审批人手里的材料，删掉会让"当时审的是哪一版"说不清。
     */
    void switchLatest(String fileId);

    /**
     * 手动重试将文件登记到系统文件中心，返回尝试后的登记状态码。
     *
     * @param fileId 项目文件 ID
     * @return 登记状态码：0 待登记 1 成功 2 失败
     */
    Integer retryRegister(String fileId);
}
