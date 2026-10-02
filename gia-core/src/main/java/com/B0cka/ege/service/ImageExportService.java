package com.B0cka.ege.service;

import com.B0cka.common.dto.FipiImageKind;
import com.B0cka.common.dto.ImageTransferDto;

import java.util.List;

public interface ImageExportService {

    List<ImageTransferDto> exportImages(int batchSize, FipiImageKind kind);

}
