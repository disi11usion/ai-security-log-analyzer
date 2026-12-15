package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.*;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

class MockAnalysisModel implements AnalysisModel {
    private final JsonMapper json;

    MockAnalysisModel(JsonMapper json) {
        this.json = json;
    }

    @Override
    public String version() {
        return "mock-rag-v2";
    }

    @Override
    public String analyze(Input input) {
        Assessment assessment = switch (input.rule()) {
            case SSH_FAILURES, SSH_SPIKE -> new Assessment("重复 SSH 认证失败", Severity.MEDIUM,
                    "授权脚本使用过期凭据，或用户连续输入错误。",
                    "核对授权登录、账号变更和维护活动，并检查是否有后续登录成功。",
                    "与来源负责人核实认证设置，按现有变更流程审查 SSH 访问策略。");
            case HTTP_REQUESTS, REQUEST_SPIKE -> new Assessment("HTTP 请求流量异常", Severity.LOW,
                    "健康检查、合法爬虫、缓存失效或业务活动使请求集中。",
                    "核对同时间段的流量基线、服务延迟和已知业务活动。",
                    "由服务负责人评估容量与限流策略。");
            case HTTP_CLIENT_ERRORS, ERROR_SPIKE -> new Assessment("HTTP 客户端错误异常", Severity.LOW,
                    "发布后链接失效、权限配置变化或客户端版本不匹配。",
                    "对比部署记录、状态码分布和近期路由变更。",
                    "确认配置及客户端兼容性，再由服务负责人修订相关规则。");
        };
        var evidence = input.events().stream().limit(3).map(event -> new Reference(event.alias(),
                event.statusClass() == null ? "该条记录属于告警窗口的 SSH 认证失败样本。"
                        : "该样本来自告警窗口，HTTP 状态类别为 " + event.statusClass() + "xx。")).toList();
        var knowledge = input.knowledge().stream().limit(3).map(hint -> new Reference(hint.alias(),
                switch (hint.category()) {
                    case PLAYBOOK -> "可查阅该调查手册，核对取证步骤。";
                    case STANDARD -> "可查阅该技术指南，辅助核对调查范围。";
                    case ACADEMIC, CUSTOM -> "可审阅该候选来源，辅助提出待验证的解释。";
                })).toList();
        var limitations = new java.util.ArrayList<>(List.of("规则命中和候选知识无法确认攻击或失陷，结论需人工复核。"));
        limitations.addAll(input.limitations());
        var observed = new ObservedFacts(input.hits(), input.observedCount(), input.events().size(), input.minutes(), "WINDOW");
        var hypothesis = new Hypothesis(assessment.type(), Confirmation.UNCONFIRMED,
                evidence.stream().map(Reference::alias).toList(), knowledge.stream().map(Reference::alias).toList());
        return json.writeValueAsString(new Output(
                (input.rule().statistical() ? "该来源在 %d 分钟内记录 %d 条相关事件，超过历史基线，建议调查%s。"
                        : "该窗口在 %d 分钟内记录 %d 条规则命中，建议调查%s。")
                        .formatted(input.minutes(), input.hits(), assessment.type()),
                assessment.type(), assessment.severity(), evidence, knowledge, List.of(assessment.alternative()),
                List.of("核对同一窗口是否存在已批准的操作或正常流量变化。"), List.of(assessment.investigation()),
                List.of(assessment.mitigation()), List.copyOf(limitations), new Claims(observed, hypothesis)));
    }

    private record Assessment(String type, Severity severity, String alternative, String investigation, String mitigation) { }
}
