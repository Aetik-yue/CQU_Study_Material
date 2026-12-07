package com.cqu.newspulse.crawler.strategy;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 解析策略工厂（工厂模式 Factory Pattern）。
 * 启动时自动收集所有 Spring 托管的 NewsParserStrategy 实现，按 parserType 路由。
 */
@Component
public class NewsParserFactory {

    private final Map<String, NewsParserStrategy> strategyMap;

    public NewsParserFactory(List<NewsParserStrategy> strategies) {
        this.strategyMap = strategies.stream()
                .collect(Collectors.toMap(NewsParserStrategy::getParserType, Function.identity()));
    }

    public NewsParserStrategy getStrategy(String parserType) {
        NewsParserStrategy strategy = strategyMap.get(parserType);
        if (strategy == null) {
            throw new IllegalArgumentException("不支持的解析策略类型: " + parserType);
        }
        return strategy;
    }
}
