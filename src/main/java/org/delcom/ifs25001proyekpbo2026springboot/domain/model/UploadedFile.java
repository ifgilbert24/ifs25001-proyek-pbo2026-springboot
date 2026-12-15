package org.delcom.ifs25001proyekpbo2026springboot.domain.model;

import java.io.InputStream;
import java.util.function.Supplier;

public record UploadedFile(String originalName, long size, Supplier<InputStream> content) {
}
