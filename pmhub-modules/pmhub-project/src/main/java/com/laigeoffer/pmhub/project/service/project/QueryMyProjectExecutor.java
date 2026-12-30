package com.laigeoffer.pmhub.project.service.project;

import com.alibaba.fastjson2.JSON;
import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectResVO;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;


/**
 * @author canghe
 * @date 2023-01-09 11:47
 */
@Slf4j
@Service("queryMyProjectExecutor")
public class QueryMyProjectExecutor extends QueryAbstractExecutor {

    @Autowired
    private ProjectMapper projectMapper;

    @Override
    public List<ProjectResVO> query(ProjectReqVO projectReqVO) {
        log.info("查询我的项目入参:{}", JSON.toJSONString(projectReqVO));
        // "我的项目"就是"我的"，固定按 SELF 取，不跟着角色的数据范围放大。
        // 数据范围是"能看多少"的口径，只该作用在台账这类范围视图上；
        // 一个学院领导在这个页面看到全院两百个项目，反而找不到自己那一个。
        return projectMapper.selectMyProjectList(projectReqVO, SecurityUtils.getUserId(), DataScopes.SELF);
    }
}
