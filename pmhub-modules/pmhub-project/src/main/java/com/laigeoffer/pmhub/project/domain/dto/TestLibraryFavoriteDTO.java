package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 用例库收藏入参。
 *
 * @author pmhub
 */
@Data
public class TestLibraryFavoriteDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String libraryId;

    private Boolean favorite;
}
