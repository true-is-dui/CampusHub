package com.campushub.common.web;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"field", "message"})
public record ValidationError(@Schema(nullable = true) String field, String message) {}
