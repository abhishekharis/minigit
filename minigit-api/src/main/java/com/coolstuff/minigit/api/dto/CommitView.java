package com.coolstuff.minigit.api.dto;

/** One entry of {@code GET /repos/{id}/log}; {@code parent} is null for a root commit. */
public record CommitView(String hash, String tree, String parent, String author, String message) {
}
