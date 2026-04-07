package com.anis.fileupload.service;

import com.anis.fileupload.entity.ImageData;
import com.anis.fileupload.repository.ImageDataRepository;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ImageDataService {

    ImageData saveFile(MultipartFile file) throws IOException;

    List<ImageData> getAllFiles();

    Optional<ImageData> getFileById(Long id);

    void deleteById(Long id);

    void deleteAllByIds(List<Long> ids);

}
