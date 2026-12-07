package com.library.infrastructure.web.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import springfox.documentation.builders.ApiInfoBuilder;
import springfox.documentation.builders.PathSelectors;
import springfox.documentation.builders.RequestHandlerSelectors;
import springfox.documentation.service.ApiInfo;
import springfox.documentation.spi.DocumentationType;
import springfox.documentation.spring.web.plugins.Docket;
import springfox.documentation.swagger2.annotations.EnableSwagger2;

/**
 * Swagger 接口文档配置（单体化后全局唯一，位于 common 模块供各服务继承）。
 *
 * <p>通过配置项 {@code swagger.is.enable} 控制开关（参考工程同名配置项），
 * 生产环境可关闭文档暴露。
 *
 * <p>注意：Spring Boot 2.6+ 默认路径匹配策略为 PathPatternParser，与 springfox 不兼容，
 * 需在 application.properties 中显式声明：
 * {@code spring.mvc.pathmatch.matching-strategy=ant_path_matcher}
 *
 * @author AlexWang
 */
@Configuration
@EnableSwagger2
@ConditionalOnProperty(name = "swagger.is.enable", havingValue = "true", matchIfMissing = true)
public class SwaggerConfig {

    @Bean
    public Docket docket() {
        return new Docket(DocumentationType.SWAGGER_2)
                .apiInfo(apiInfo())
                .select()
                // 仅扫描应用层包，屏蔽基础设施类（如 BaseEntity、CommonResponse 细节）
                .apis(RequestHandlerSelectors.basePackage("com.library.application"))
                .paths(PathSelectors.any())
                .build();
    }

    private ApiInfo apiInfo() {
        return new ApiInfoBuilder()
                .title("电子图书馆服务 API")
                .description("E-Library Service（单体）：图书浏览、详情、借阅、归还、在线阅读、"
                        + "钱包充值、办借书卡、退卡退款、支付流水、逾期违约金")
                .version("2.0.0")
                .build();
    }
}
