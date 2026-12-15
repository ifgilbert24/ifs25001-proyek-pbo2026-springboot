package org.delcom.ifs25001proyekpbo2026springboot.domain.port;

import org.delcom.ifs25001proyekpbo2026springboot.domain.model.StoredFile;

import java.io.InputStream;
import java.nio.file.Path;

public interface FileStorage {
    StoredFile saveAttachment(String category, String originalName, InputStream in, long size);

    StoredFile saveSubmission(Long assignmentId, Long studentUserId, String originalName, InputStream in, long size);

    String savePhoto(Long userId, InputStream image);

    Path resolve(String storageKey);

    void delete(String storageKey);
}
