package com.anis.fileupload.service.impl;

import com.anis.fileupload.entity.ImageData;
import com.anis.fileupload.repository.ImageDataRepository;
import com.anis.fileupload.service.ImageDataService;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class ImageDataServiceImpl implements ImageDataService {

    private final ImageDataRepository repository;

    public ImageDataServiceImpl(ImageDataRepository repository) {
        this.repository = repository;
    }

    @Override
    public ImageData saveFile(MultipartFile file) throws IOException {
        ImageData imageData = new ImageData();
        imageData.setName(file.getOriginalFilename());
        imageData.setType(file.getContentType());
        imageData.setImageData(file.getBytes());

        imageData.setSize(file.getSize());
        imageData.setUploadedAt(LocalDateTime.now());

        return repository.save(imageData);
    }

    @Override
    public List<ImageData> getAllFiles() {
        return repository.findAll();
    }

    @Override
    public Optional<ImageData> getFileById(Long id) {
        return repository.findById(id);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }

    @Override
    public void deleteAllByIds(List<Long> ids) {
        repository.deleteAllByIdInBatch(ids);
    }
}