package it.picus.bootstrap;

import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * The academic profile writes simulated data, so it may only open its own database. An inherited
 * SPRING_DATASOURCE_URL overrides the profile file: the check runs on the resolved value, before any
 * connection or schema update.
 */
public class AcademicDatabaseGuard implements EnvironmentPostProcessor, Ordered {
    private static final String REQUIRED_NAME = "picus-academic";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!Arrays.asList(environment.getActiveProfiles()).contains("academic")) return;
        String url = environment.getProperty("spring.datasource.url", "");
        if (!allowed(url)) throw new IllegalStateException("""
                Profilo academic bloccato: il database richiesto non e quello dedicato (picus-academic).
                Rimuovere SPRING_DATASOURCE_URL dall'ambiente o usare tools/start-picus.ps1.
                URL rifiutato: """ + " " + url);
    }

    static boolean allowed(String url) {
        if (url.startsWith("jdbc:h2:mem:")) return true;
        if (!url.startsWith("jdbc:h2:file:")) return false;
        String path = url.substring("jdbc:h2:file:".length()).split(";", 2)[0].replace('\\', '/');
        if (Arrays.asList(path.split("/")).contains("..")) return false;
        return path.substring(path.lastIndexOf('/') + 1).equals(REQUIRED_NAME);
    }

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 10;
    }
}
