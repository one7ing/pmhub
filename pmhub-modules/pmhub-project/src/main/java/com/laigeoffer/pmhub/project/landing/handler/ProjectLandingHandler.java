package com.laigeoffer.pmhub.project.landing.handler;

import com.laigeoffer.pmhub.project.landing.domain.ProjectLandingTask;

/**
 * 项目服务落地任务执行处理器。
 *
 * @author pmhub
 */
public interface ProjectLandingHandler {

    /**
     * 该处理器负责的终审动作编码。
     *
     * @return CREATE_PROJECT / UPDATE_PROJECT_BUDGET
     */
    String postAction();

    /**
     * 执行落地动作。
     *
     * @param task 落地任务
     * @return 关联或生成的项目 id
     */
    String execute(ProjectLandingTask task);
}