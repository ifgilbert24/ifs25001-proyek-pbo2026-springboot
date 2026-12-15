package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Lecturer;

import java.util.List;
import java.util.Optional;

public interface LecturerRepository {
    Lecturer save(Lecturer lecturer);

    Lecturer update(Lecturer lecturer);

    Optional<Lecturer> findByUserId(Long userId);

    Optional<Lecturer> findByNidn(String nidn);

    List<Lecturer> findAllOrderByNidn();

    boolean existsByNidn(String nidn);
}
