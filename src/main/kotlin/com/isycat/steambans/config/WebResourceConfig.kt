package com.isycat.steambans.config

import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
@Profile("prod")
class ProductionWebConfig : WebMvcConfigurer {
    override fun addResourceHandlers(registry: ResourceHandlerRegistry) {
        // Serve built frontend assets from dist directory
        registry
            .addResourceHandler("/**")
            .addResourceLocations("classpath:/static/dist/")
            .addResourceLocations("classpath:/static/")
            .setCachePeriod(3600)
    }
}

@Configuration
@Profile("!prod")
class DevelopmentWebConfig : WebMvcConfigurer {
    override fun addResourceHandlers(registry: ResourceHandlerRegistry) {
        // In dev mode, Vite dev server handles the frontend
        // Spring Boot only serves API endpoints
        registry
            .addResourceHandler("/favicon.*", "/favicon-*")
            .addResourceLocations("classpath:/static/")
            .setCachePeriod(0)
    }
}
