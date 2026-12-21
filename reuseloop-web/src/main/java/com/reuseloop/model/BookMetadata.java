package com.reuseloop.model;

import java.util.List;

/**
 * Book details returned by an external metadata provider.
 *
 * This is a lookup result only; publishing the resource remains an explicit
 * user action and the metadata is not persisted automatically.
 */
public record BookMetadata(
        String title,
        List<String> authors,
        Integer firstPublishedYear,
        String coverUrl,
        String openLibraryUrl) {

    public BookMetadata {
        title = title == null ? "" : title.trim();
        authors = authors == null ? List.of() : List.copyOf(authors);
    }
}
