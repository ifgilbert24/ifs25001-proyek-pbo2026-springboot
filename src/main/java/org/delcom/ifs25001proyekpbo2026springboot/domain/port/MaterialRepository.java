package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Material;

import java.util.List;
import java.util.Optional;

public interface MaterialRepository {
    Material save(Material material);

    Optional<Material> findById(Long id);

    List<Material> findByCourseNewestFirst(Long courseId);

    List<Material> findByCourseIdsNewestFirst(List<Long> courseIds);
}
