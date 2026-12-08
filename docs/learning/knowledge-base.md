# KB-001 学习笔记 · 文档、版本与 RAG

## 知识库为什么先做版本

RAG 将知识处理分成导入、分块、向量化、检索和生成。回答请求到达时，系统先找相关知识片段，把有来源的上下文交给模型，然后校验输出引用。知识库记录谁导入了哪份文本、哪个版本允许访问、某条证据来自原文哪一段。这些信息使检索结果可以独立复核。KB-001 实现导入和分块，后续用 Embedding 为这些块建立独立的语义索引。

## 从 HTTP 请求到三张表

管理员上传元数据和文件。控制器读取账号 ID，解析器校验文件名、字节、UTF-8 和码点数。BOM 和 CRLF 是传输格式差异，因此规范化后再计算 SHA-256。正文保留段落、缩进及 Markdown 行尾空格。相同规范化内容具有相同哈希。哈希用于去重，不证明作者身份或内容安全。同一文档重传相同内容会返回既有版本，即使扩展名改变，仍保留首次导入的内容类型。[知识库控制器](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/api/KnowledgeController.java) · [解析器](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/parsing/DocumentParser.java)

文档表保存业务标识、来源、许可和可见性；版本表保存不可覆盖的正文及哈希；分块表通过版本外键记录可定位的子串。新版本先用 `FOR UPDATE` 锁文档，再检查哈希和分配下一个版本号。两个并发请求因此有确定的版本顺序。数据库唯一约束保护文档内的版本号、哈希和版本内的分块序号。任意分块写失败时，整次导入回滚。[V006 数据表](../../backend/src/main/resources/db/migration/V006__knowledge_documents_and_chunks.sql) · [行锁 SQL](../../backend/src/main/resources/sql/knowledge/lock-document.sql) · [业务服务](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/application/KnowledgeService.java)

## 权限与未来索引

写操作要求 ADMIN 和 CSRF Token。管理员可追溯撤回和删除的历史。分析员读取历史前，需要通过文档的共享、状态和归属检查，指定文档的路径也不能引用另一文档的版本。文档与版本之间的检查使用同一读取快照。逻辑删除保留 ID 和引用关系，状态变更递增发布修订号。未来索引在绑定文档版本和模型空间后，可对照修订号阻止滞后的构建发布。[Repository](../../backend/src/main/java/com/aisecurityloganalyzer/knowledge/repository/KnowledgeRepository.java) · [可见性 SQL](../../backend/src/main/resources/sql/knowledge/find-document.sql) · [版本归属 SQL](../../backend/src/main/resources/sql/knowledge/find-version.sql)

## 本地验证与复习

在隔离数据库启动打包后端，并按 README 运行知识库集成脚本。脚本会并发上传、注入分块失败、验证历史权限并导入八篇演示材料。[HTTP 集成测试](../../backend/scripts/check-knowledge.py) · [演示材料](../../datasets/knowledge/)

1. 同一 Markdown 改为 CRLF 后再次上传，为什么会返回原版本？加一行空白分隔后会怎样？
2. 假设两个请求同时读取当前最大版本号。没有文档行锁时，唯一约束能保护哪些数据，两个请求的响应又会怎样？
3. 一个异步索引开始后，管理员撤回了文档。解释后续索引怎样用文档修订号和状态决定能否发布。
