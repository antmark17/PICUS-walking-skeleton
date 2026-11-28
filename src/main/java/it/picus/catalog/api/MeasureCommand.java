package it.picus.catalog.api;

/** Lo stato e la versione sono gestiti separatamente dal server. */
public record MeasureCommand(String name, String description, boolean remoteAllowed) {}
