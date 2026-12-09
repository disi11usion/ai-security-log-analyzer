# 从来源引用到可验证结论

[AnalysisContextBuilder](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisContextBuilder.java) 复核当前发布索引和共享权限。片段最多 700 Unicode 码点，总正文最多 2,500，按实际前缀计算引用终点。模型拿到本次别名和不可信正文，服务器持有文档、版本、分块、构建和区间关联。

[AnalysisOutputValidator](../../backend/src/main/java/com/aisecurityloganalyzer/analysis/application/AnalysisOutputValidator.java) 拒绝未知或重复字段、错误类型、伪造别名和不完整的引用映射。窗口事实的命中、采样、时长与快照逐个对照，风险解释只允许处于待验证状态。自由文本是否受证据支持仍需人工评审。

用 ./mvnw -Dtest=AnalysisContextBuilderTest,AnalysisOutputValidatorTest test 检查 Unicode 截断、输入正文、假引用、伪造命中数和越窗事件。复习题：为什么展示旧报告引用与选取新模型上下文使用不同规则？
