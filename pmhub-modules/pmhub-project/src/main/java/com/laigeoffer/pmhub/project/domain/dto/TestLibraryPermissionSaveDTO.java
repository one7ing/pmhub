package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 用例库权限保存入参（整组重写）。
 *
 * @author pmhub
 */
@Data
public class TestLibraryPermissionSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String libraryId;

    private List<TestPermItemDTO> items;
}
