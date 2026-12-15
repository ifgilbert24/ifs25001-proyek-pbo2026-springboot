package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

public enum SubmissionStatus {
    BELUM("Belum dinilai"),
    SEDANG("AI sedang menilai"),
    DRAFT_AI("Draf AI"),
    FINAL("Disetujui"),
    GAGAL("AI gagal");

    private final String label;

    SubmissionStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
