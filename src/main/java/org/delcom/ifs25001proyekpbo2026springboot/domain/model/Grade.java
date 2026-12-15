package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

public enum Grade {
    A("A", 4.0, 85),
    A_MIN("A-", 3.7, 80),
    B_PLUS("B+", 3.3, 75),
    B("B", 3.0, 70),
    B_MIN("B-", 2.7, 65),
    C_PLUS("C+", 2.3, 60),
    C("C", 2.0, 55),
    D("D", 1.0, 40),
    E("E", 0.0, 0);

    private final String letter;
    private final double weight;
    private final double minScore;

    Grade(String letter, double weight, double minScore) {
        this.letter = letter;
        this.weight = weight;
        this.minScore = minScore;
    }

    public String letter() {
        return letter;
    }

    public double weight() {
        return weight;
    }

    public static Grade fromScore(double score) {
        for (Grade g : values()) {
            if (score >= g.minScore) {
                return g;
            }
        }
        return E;
    }
}
