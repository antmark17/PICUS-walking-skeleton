package it.picus.reporting.api;

public class ReportNotFoundException
        extends RuntimeException {

    public ReportNotFoundException() {
        super("Scheda trimestrale non disponibile");
    }
}