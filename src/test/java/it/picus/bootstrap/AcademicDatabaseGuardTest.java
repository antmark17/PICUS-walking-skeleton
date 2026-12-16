package it.picus.bootstrap;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

class AcademicDatabaseGuardTest {
    private final AcademicDatabaseGuard guard = new AcademicDatabaseGuard();

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:h2:file:./.local-data/academic/picus-academic;DB_CLOSE_ON_EXIT=FALSE",
            "jdbc:h2:file:C:/tmp/junit-1/picus-academic",
            "jdbc:h2:mem:academic-test;DB_CLOSE_DELAY=-1"})
    void dedicatedDatabasesAreAccepted(String url) {
        assertDoesNotThrow(() -> run(url, "academic"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:h2:file:./.local-data/v36/picus-demo;DB_CLOSE_ON_EXIT=FALSE",
            "jdbc:h2:file:./picus-showcase-v32",
            "jdbc:h2:file:./picus-dev",
            "jdbc:h2:file:./.local-data/academic/picus-academic/../../v36/picus-demo",
            "jdbc:h2:tcp://localhost/picus-academic",
            ""})
    void anyOtherDatabaseStopsTheAcademicProfileBeforeItIsOpened(String url) {
        assertThrows(IllegalStateException.class, () -> run(url, "academic"));
    }

    @Test
    void otherProfilesAreNotAffected() {
        assertDoesNotThrow(() -> run("jdbc:h2:file:./.local-data/v36/picus-demo", "integrated-demo"));
    }

    private void run(String url, String profile) {
        var environment = new MockEnvironment().withProperty("spring.datasource.url", url);
        environment.setActiveProfiles(profile);
        guard.postProcessEnvironment(environment, new SpringApplication());
    }
}
