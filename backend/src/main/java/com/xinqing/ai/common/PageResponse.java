package com.xinqing.ai.common;

import java.util.List;

/** 分页查询结果。 */
public record PageResponse<T>(long total, int page, int size, List<T> records) {}
