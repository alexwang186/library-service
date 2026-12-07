package com.library;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 电子图书馆服务启动类
 * <p>{@code scanBasePackages = "com.library"} 同时扫描 application 业务包与
 * infrastructure 公共包，使全局异常处理、Swagger、公共配置自动生效。
 * @author AlexWang
 */
@SpringBootApplication(scanBasePackages = {"com.library"})
public class LibraryServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(LibraryServiceApplication.class, args);
    }
}
