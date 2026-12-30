package com.laigeoffer.pmhub.system.async;

import com.laigeoffer.pmhub.base.core.core.domain.entity.SysDictData;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysDictType;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysLogininfor;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysOperLog;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysRole;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.system.domain.SysConfig;
import com.laigeoffer.pmhub.system.domain.SysPost;

/**
 * system 服务 8 类异步导出业务类型。
 *
 * @author pmhub
 */
public enum SysExportBizTypeEnum {

    SYS_USER_EXPORT("用户导出", "用户数据", SysUser.class),
    SYS_ROLE_EXPORT("角色导出", "角色数据", SysRole.class),
    SYS_CONFIG_EXPORT("参数导出", "参数数据", SysConfig.class),
    SYS_DICT_TYPE_EXPORT("字典类型导出", "字典类型", SysDictType.class),
    SYS_DICT_DATA_EXPORT("字典数据导出", "字典数据", SysDictData.class),
    SYS_POST_EXPORT("岗位导出", "岗位数据", SysPost.class),
    SYS_OPERLOG_EXPORT("操作日志导出", "操作日志", SysOperLog.class),
    SYS_LOGININFOR_EXPORT("登录日志导出", "登录日志", SysLogininfor.class);

    /** 任务中心展示的任务名称 */
    private final String taskName;
    /** Excel 工作表名称 */
    private final String sheetName;
    /** 查询参数反序列化类型 */
    private final Class<?> queryType;

    SysExportBizTypeEnum(String taskName, String sheetName, Class<?> queryType) {
        this.taskName = taskName;
        this.sheetName = sheetName;
        this.queryType = queryType;
    }

    public String getTaskName() {
        return taskName;
    }

    public String getSheetName() {
        return sheetName;
    }

    public Class<?> getQueryType() {
        return queryType;
    }

    /**
     * 按名称解析业务类型，非法值返回 null。
     */
    public static SysExportBizTypeEnum fromName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        for (SysExportBizTypeEnum value : values()) {
            if (value.name().equals(name.trim())) {
                return value;
            }
        }
        return null;
    }
}