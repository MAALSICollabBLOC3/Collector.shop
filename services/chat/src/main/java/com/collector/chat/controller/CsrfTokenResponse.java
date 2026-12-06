package com.collector.chat.controller;

/** Token CSRF non-secret en soi, associé au cookie double-submit XSRF-TOKEN. */
public record CsrfTokenResponse(String token) {
}
