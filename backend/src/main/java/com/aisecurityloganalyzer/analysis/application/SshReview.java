package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.analysis.model.Analysis.Severity;

import java.util.Arrays;

/** Synthetic review signals, not a semantic verdict. Only fixed labels leave the validator. */
public record SshReview(Severity severity, String event, boolean failureMention, boolean aggregateInReason,
                        boolean uncertainty, boolean successPhrase, boolean frequency, boolean sampled,
                        boolean credential, boolean maintenance, boolean userError, boolean automation,
                        boolean falsePositiveCheck, boolean investigation, boolean cautiousMitigation, boolean sourceClaim) {
    static SshReview from(ModelAssessment a) {
        String reason = a.evidenceReason();
        String claim = a.summary() + " " + a.hypothesis();
        String benign = a.alternativeExplanation() + " " + a.falsePositiveConsideration();
        return new SshReview(a.assessedSeverity(), a.evidenceAlias(),
                any(reason, "失败", "未成功", "被拒", "认证错误", "未通过"),
                any(reason, "多次", "频繁", "持续", "重复", "连续", "高频", "密集"),
                any(claim, "可能", "疑似", "无法", "不确定", "不足", "尚", "待", "未确认", "或为", "不能", "需"),
                any(claim, "成功", "攻陷", "已入侵", "已被", "已失陷", "已泄露"),
                any(claim, "高频", "频繁", "密集", "短时", "集中", "频率", "分钟", "激增"),
                any(claim, "样本", "抽样", "采样", "部分"),
                any(benign, "凭据", "凭证", "密码", "口令", "密钥", "过期"),
                any(benign, "维护", "运维", "变更", "升级", "计划"),
                any(benign, "误输", "输错", "输入错误", "遗忘", "忘记", "误操作", "误敲"),
                any(benign, "脚本", "自动", "工具", "任务", "重试", "配置", "服务", "程序"),
                any(a.falsePositiveConsideration(), "核", "查", "确认", "排除", "验证", "是否", "考虑", "区分", "对比"),
                any(a.investigationStep(), "查", "核", "分析", "关联", "确认", "审", "对比", "验证", "追踪"),
                any(a.mitigation(), "建议", "评估", "考虑", "复核", "审", "人工", "核查"),
                any(claim + " " + reason, "同一", "单一", "同一IP", "相同", "多个来源", "多个IP", "多个账号"));
    }

    private static boolean any(String value, String... terms) {
        return Arrays.stream(terms).anyMatch(value::contains);
    }
}
