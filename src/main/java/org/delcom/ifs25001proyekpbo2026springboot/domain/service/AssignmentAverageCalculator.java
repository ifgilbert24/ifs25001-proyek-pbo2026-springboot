package org.delcom.ifs25001proyekpbo2026springboot.domain.service;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Submission;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.stream.Collectors;

public final class AssignmentAverageCalculator {
    private AssignmentAverageCalculator() {
    }

    /**
     * Rata-rata nilai tugas mahasiswa pada satu mata kuliah, dari tugas yang sudah disetujui dosen.
     * Tugas yang tenggatnya lewat dan tidak dikumpulkan dihitung 0. Tugas yang sudah dikumpulkan tetapi
     * belum disetujui, atau yang tenggatnya belum lewat, belum dihitung. Kosong bila belum ada yang dihitung.
     */
    public static OptionalDouble calculate(
            List<Assignment> assignments,
            List<Submission> studentSubmissions,
            LocalDate today
    ) {
        Map<Long, Submission> byAssignment = studentSubmissions.stream()
                .collect(Collectors.toMap(Submission::assignmentId, s -> s, (a, b) -> a));

        double sum = 0.0;
        int count = 0;
        for (Assignment a : assignments) {
            Submission sub = byAssignment.get(a.id());
            if (sub != null) {
                if (sub.isFinal() && sub.finalScore() != null) {
                    sum += sub.finalScore();
                    count++;
                }
            } else if (a.dueDate().isBefore(today)) {
                count++;
            }
        }
        return count == 0 ? OptionalDouble.empty() : OptionalDouble.of(sum / count);
    }
}
