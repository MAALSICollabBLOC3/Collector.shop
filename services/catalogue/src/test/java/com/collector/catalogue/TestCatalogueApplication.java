package com.collector.catalogue;

import org.springframework.boot.SpringApplication;

public class TestCatalogueApplication {

	public static void main(String[] args) {
		SpringApplication.from(CatalogueApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
