package com.anis.fileupload;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ImportResource;

@SpringBootApplication
@ImportResource("classpath:config.xml")
public class FileuploadApplication {

	public static void main(String[] args) {

		SpringApplication.run(FileuploadApplication.class, args);
	}

}
