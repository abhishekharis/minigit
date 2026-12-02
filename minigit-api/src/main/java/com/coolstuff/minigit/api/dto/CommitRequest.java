package com.coolstuff.minigit.api.dto;

/** Body of {@code POST /repos/{id}/commits}. */
public record CommitRequest(String message, String author) {
}
