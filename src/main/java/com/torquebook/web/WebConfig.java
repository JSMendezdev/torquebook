package com.torquebook.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registers AccountStateInterceptor for every page except the public ones. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AccountStateInterceptor accountState;

    public WebConfig(AccountStateInterceptor accountState) {
        this.accountState = accountState;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(accountState).excludePathPatterns("/login", "/error", "/css/**");
    }
}
