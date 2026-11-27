package it.picus.reporting.application;

import java.util.Optional;

public interface MunicipalityLookup {

    Optional<String> findCanonicalName(
            String municipality
    );
}