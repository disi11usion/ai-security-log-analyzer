package com.aisecurityloganalyzer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SecurityLogAnalyzerApplication {

    public static void main(String[] args) {
        var application = new SpringApplication(SecurityLogAnalyzerApplication.class);
        application.addInitializers(context -> {
            // Boot has bound the environment by now. One-shot CLI runners must exit on return.
            if (application.getWebApplicationType() == WebApplicationType.NONE) {
                application.setKeepAlive(false);
            }
        });
        application.run(args);
    }
}
