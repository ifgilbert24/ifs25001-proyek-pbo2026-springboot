package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Student;

import java.util.List;
import java.util.Optional;

public interface StudentRepository {
    Student save(Student student);

    Student update(Student student);

    Optional<Student> findByUserId(Long userId);

    Optional<Student> findByNim(String nim);

    boolean existsByNim(String nim);

    List<Student> findAllOrderByNim();

    void setAdvisor(Long studentUserId, Long advisorUserId);
}
