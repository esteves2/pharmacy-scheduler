package com.farmacia.scheduler;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.concurrent.TimeUnit;

/**
 * Static-resource caching for the bundled SPA.
 *
 * <p>Vite gives the JS/CSS content-hashed names (e.g. {@code index-B58etiGZ.js}), so those are
 * safe to cache forever — a rebuild changes the name, not the contents at a name. But
 * {@code index.html} keeps the same URL and just points at the new hashes, so it must never be
 * cached hard, or the browser keeps loading the previous build after an update. This serves the
 * hashed assets as immutable and {@code index.html} as always-revalidate. (decisions/030)
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Content-hashed bundles: cache aggressively.
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).immutable());

        // Entry point and other root files: revalidate every time so a new build shows at once.
        registry.addResourceHandler("/index.html", "/*.html", "/logo.png", "/favicon.ico")
                .addResourceLocations("classpath:/static/")
                .setCacheControl(CacheControl.noCache());
    }
}
