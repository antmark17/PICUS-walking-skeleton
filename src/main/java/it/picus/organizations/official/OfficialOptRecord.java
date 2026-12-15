package it.picus.organizations.official;

/** One row of the official partner list, exactly as published (only whitespace and the backtick-for-accent are normalised). */
public record OfficialOptRecord(String name, String city, String province, String address, int sourcePage) {}
