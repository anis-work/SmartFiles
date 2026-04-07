package com.anis.fileupload.repository;

import com.anis.fileupload.entity.ImageData;
import org.springframework.data.jpa.repository.JpaRepository;


public interface ImageDataRepository extends JpaRepository<ImageData, Long> {
}