package com.buguagaoshu.community.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 前后端分离后的跨域配置。
 *
 * <p>开发环境由 Vite 的 /api 代理转发（同源，不需要 CORS），
 * 生产环境前端独立部署时只要把前端地址配置到 app.cors.allowed-origins 即可。
 * 因为继续使用 Spring Session（SESSION cookie）承载登录态，必须允许携带凭据。
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Value("${app.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
    private String[] allowedOrigins;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD")
                // 只放行前端实际发送的请求头：统一封装只带 Accept，写接口额外带 Content-Type。
                // 不使用通配符，避免跨域预检把任意自定义头都放进来。
                .allowedHeaders("Accept", "Content-Type")
                .exposedHeaders("Content-Disposition")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
