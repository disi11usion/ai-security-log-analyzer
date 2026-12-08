# KB-001 学习笔记 · 文本分块和原文定位

## 码点、Java 字符与 Token

UTF-8 用 1 至 4 字节存储一个 Unicode 码点。Java `String.length()` 返回 UTF-16 code units，例如一个 😀 在 UTF-16 中占两个 code units。本功能先将字符串变成码点数组，避免硬切时拆断代理对。一个用户看到的字形仍可能由多个码点组合。

Token 是模型 tokenizer 对文本编码后的单位。不同模型可能用不同数量的 Token 表示同一段文本，码点、字节和模型 Token 都有各自用途。当前 800 码点是文本分块的上限，100 码点是同一节内的重叠长度。KB-002 接入具体模型后，需要用对应 tokenizer 及供应商限制另行控制预算。[分块实现](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/chunking/HeadingParagraphChunker.java)

## 分块顺序和重叠

`TextChunker` 给应用层提供分块和策略标识，默认实现以标题建立文档节。识别顶层 ATX 和常见 Setext 标题，跟踪 fenced code 边界，避免将代码中的 `#` 文本误当标题。每节窗口内优先找段落结束，再找句子和空白，最后按码点长度截断。文档原文保持不变，过长的标题路径标签最多留 160 码点，正文中的完整标题仍在。

重叠保留前一块结尾的上下文，增加一点存储和后续索引成本。下一块必须超过前一块的结束位置，配置也要求重叠小于最大块长度。跨标题切换时从新节开头开始。块只含空白时跳过，超过 512 块则拒绝整次上传。[TextChunker 接口](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/chunking/TextChunker.java)

## 从位置重建文本

设规范化原文为 `AB😀CD`。如果某块位置是 `[2, 4)`，按码点取回的是 `😀C`。用 Java 的 `offsetByCodePoints` 可将码点位置转换成 `substring` 需要的 UTF-16 索引。两个块可以有重叠区间，区间长度仍必须等于块的码点数。位置始终相对于该不可覆盖版本的规范化原文，上传原文件中的 BOM 和 CRLF 字节不参与定位。[分块 SQL](../../backend/src/main/resources/sql/knowledge/insert-chunk.sql)

## 验证与复习

在 `backend/` 执行 `./mvnw test`。分块测试覆盖中英混合、Emoji、围栏代码、段落和句子优先级、重叠、块长上限及位置回切。[分块测试](../../backend/src/test/java/com/aisecurityloganalyzer/knowledge/chunking/HeadingParagraphChunkerTest.java)

1. 将块长调到 16、重叠调到 5。对没有标点的 30 码点文本列出每一块的区间。
2. 修改 Overlap 后重新处理同一版本，为什么不能覆盖已有块 ID？以后独立索引应如何保存新的策略和输入？
3. 比较相同字符数的中文、英文及 Emoji 文本，说明为什么字符上限不能作为模型 Token 的上限。
