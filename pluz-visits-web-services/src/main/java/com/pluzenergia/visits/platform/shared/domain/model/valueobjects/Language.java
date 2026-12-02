package com.pluzenergia.visits.platform.shared.domain.model.valueobjects;

/** Languages in which a customer can be attended. */
public enum Language {
    ESPANOL("Español"),
    QUECHUA("Quechua"),
    INGLES("Inglés");

    private final String label;

    Language(String label) { this.label = label; }

    public String label() { return label; }
}
