package com.B0cka.ege.service;

import com.B0cka.common.dto.ImageTransferDto;

import java.util.List;

public interface ImageImportService {

    int importImagesFromJson(List<ImageTransferDto> images);

    String getPublicUrl(String fileName);

}
