package com.laigeoffer.pmhub.system.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.Collections;
import java.util.Set;

/**
 * 用户生效的数据范围。
 * <p>
 * 由系统管理服务根据用户已启用的角色统一计算：多角色取最大范围，
 * 业务模块只读这一份结果，不再按具体 role_key 分支判断。
 *
 * @author pmhub
 */
@Data
public class UserDataScope implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 生效范围：1全部 2自定义 3本部门 4本部门及以下 5仅本人 */
    private String dataScope;

    /** 生效范围对应的部门集合，仅 2/3/4 生效 */
    private Set<Long> deptIds = Collections.emptySet();

    public static UserDataScope of(String dataScope, Set<Long> deptIds) {
        UserDataScope scope = new UserDataScope();
        scope.setDataScope(dataScope);
        scope.setDeptIds(deptIds == null ? Collections.emptySet() : deptIds);
        return scope;
    }
}