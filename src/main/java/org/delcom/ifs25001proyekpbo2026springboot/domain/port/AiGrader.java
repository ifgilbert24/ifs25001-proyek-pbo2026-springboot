package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.AiGradeResult;
import org.delcom.ifs25001proyekpbo2026springboot.domain.model.Assignment;

import java.nio.file.Path;

public interface AiGrader {
    boolean tersedia();

    String pesanKonfigurasi();

    AiGradeResult nilai(Assignment assignment, Path filePath);
}
