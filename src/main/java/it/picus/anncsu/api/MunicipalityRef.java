package it.picus.anncsu.api;

/** @param istatCode six-digit ISTAT code of the Comune, e.g. {@code 063049} */
public record MunicipalityRef(String istatCode, String name, String provinceCode, String provinceName) {}
