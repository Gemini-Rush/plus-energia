package com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects;

public enum PhotoType {
    FACHADA("Fachada"),
    MEDIDOR("Lugar del medidor");

    private final String label;
    PhotoType(String label) { this.label = label; }
    public String label() { return label; }
}
