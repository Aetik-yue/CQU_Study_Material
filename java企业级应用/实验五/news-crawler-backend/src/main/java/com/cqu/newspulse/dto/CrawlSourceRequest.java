package com.cqu.newspulse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 新增或更新爬虫数据源请求体。
 */
public record CrawlSourceRequest(
        @NotBlank(message = "数据源编码不能为空")
        @Pattern(regexp = "^[a-zA-Z0-9_-]{2,32}$", message = "编码仅支持2-32位字母数字下划线或中划线")
        String sourceCode,

        @NotBlank(message = "数据源名称不能为空")
        String sourceName,

        @NotBlank(message = "栏目分类名称不能为空")
        String categoryName,

        @NotBlank(message = "列表页 URL 不能为空")
        String listUrl,

        @NotBlank(message = "解析策略不能为空")
        String parserType
) {}
