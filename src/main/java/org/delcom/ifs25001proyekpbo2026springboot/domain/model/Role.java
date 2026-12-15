package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

public enum Role {
    ADMIN("Administrator", "Kelola data master, pengguna, audit, dan pengaturan AI"),
    DOSEN("Dosen", "Kelola materi, tugas, penilaian, dan nilai mata kuliah yang diampu"),
    MAHASISWA("Mahasiswa", "Ambil KRS, lihat nilai, kerjakan tugas, dan minta saran belajar");

    private final String label;
    private final String summary;

    Role(String label, String summary) {
        this.label = label;
        this.summary = summary;
    }

    public String label() {
        return label;
    }

    public String summary() {
        return summary;
    }
}
