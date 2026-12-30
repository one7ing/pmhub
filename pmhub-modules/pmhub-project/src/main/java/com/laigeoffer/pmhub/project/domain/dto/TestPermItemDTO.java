package com.laigeoffer.pmhub.project.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 用例库权限项：权限编码 + 授权对象。
 *
 * @author pmhub
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TestPermItemDTO extends TestSubjectDTO {

    private static final long serialVersionUID = 1L;

    private String permCode;

    public String getPermCode() {
        return permCode;
    }

    public void setPermCode(String permCode) {
        this.permCode = permCode;
    }
}
