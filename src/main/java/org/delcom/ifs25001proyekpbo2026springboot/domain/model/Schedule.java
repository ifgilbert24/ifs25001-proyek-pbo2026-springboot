package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import org.delcom.ifs25001proyekpbo2026springboot.domain.exception.DomainValidationException;

import java.time.LocalTime;
import java.util.Objects;

public record Schedule(
        Long id,
        Long courseId,
        int dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        String room
) {
    public Schedule {
        Objects.requireNonNull(courseId, "Mata kuliah wajib dipilih.");
        if (dayOfWeek < 1 || dayOfWeek > 6) {
            throw new DomainValidationException("Hari kuliah harus Senin (1) sampai Sabtu (6).");
        }
        Objects.requireNonNull(startTime, "Jam mulai wajib diisi.");
        Objects.requireNonNull(endTime, "Jam selesai wajib diisi.");
        if (!endTime.isAfter(startTime)) {
            throw new DomainValidationException("Jam selesai harus setelah jam mulai.");
        }
        if (room == null || room.trim().isEmpty()) {
            throw new DomainValidationException("Ruang kuliah wajib diisi.");
        }
        room = room.trim();
        if (room.length() > 40) {
            throw new DomainValidationException("Nama ruang maksimal 40 karakter.");
        }
    }

    public boolean overlapsTime(Schedule other) {
        return dayOfWeek == other.dayOfWeek
                && startTime.isBefore(other.endTime)
                && other.startTime.isBefore(endTime);
    }
}
