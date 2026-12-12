package com.oneasmr.app.data.local

enum class WorkSearchScope { ALL, VA, TITLE, CODE, CIRCLE, TAG }

/** 编号只有 RJ / BJ / VJ 和数字。普通文字搜索无需扫描作品编号。 */
private val codeFragment = Regex("[RBVJ0-9]+", RegexOption.IGNORE_CASE)

/** 分页列表与按命中字段返回的查询共用相同的匹配规则。 */
internal class WorkSearch(private val term: String, private val scope: WorkSearchScope) {
    // trigram 按 Unicode 码点切词，两个字符即使占了三个 UTF-16 位置也需要走 LIKE。
    val useFts = scope != WorkSearchScope.CODE &&
        term.codePointCount(0, term.length) >= 3 && FtsStatus.available

    private val likePattern = "%" + term.replace("\\", "\\\\")
        .replace("%", "\\%").replace("_", "\\_") + "%"

    fun query(fts: Boolean = useFts): WorkSearchSql {
        val parts = mutableListOf<String>()
        val args = mutableListOf<String>()

        // 各字段复用同一个绑定参数。引号使 MATCH 按原文查找，避免把标点或 OR 当作语法。
        if (scope != WorkSearchScope.CODE) {
            args += if (fts) "\"" + term.replace("\"", "\"\"") + "\"" else likePattern
        }

        fun includes(field: WorkSearchScope) = scope == WorkSearchScope.ALL || scope == field

        // 表名与列名只取下方固定值，所有用户输入均通过参数绑定。
        fun matchingRows(table: String, column: String = "name"): String {
            if (!fts) return "FROM $table WHERE $column LIKE :query ESCAPE '\\'"
            val index = "${table}_fts"
            return "FROM $index JOIN $table ON $table.rowid = $index.rowid WHERE $index MATCH :query"
        }

        if (includes(WorkSearchScope.TITLE)) {
            parts += "SELECT work.id AS workId, 'title' AS matchedIn ${matchingRows("work", "title")}"
        }
        // 先匹配名称表，再通过外键索引查作品，避免每条作品关联都重复匹配同一个名称。
        if (includes(WorkSearchScope.CIRCLE)) {
            parts += "SELECT id AS workId, 'circle' AS matchedIn FROM work " +
                "WHERE circleId IN (SELECT circle.id ${matchingRows("circle")})"
        }
        if (includes(WorkSearchScope.TAG)) {
            parts += "SELECT workId, 'tag' AS matchedIn FROM work_tag " +
                "WHERE tagId IN (SELECT tag.id ${matchingRows("tag")})"
        }
        if (includes(WorkSearchScope.VA)) {
            parts += "SELECT workId, 'va' AS matchedIn FROM work_va " +
                "WHERE vaId IN (SELECT va.id ${matchingRows("va")})"
        }
        if (scope == WorkSearchScope.CODE || (scope == WorkSearchScope.ALL && codeFragment.matches(term))) {
            // 只匹配 KeySpec 中冒号后的编号，搜索 l 等单字母不会误中 local 前缀。
            parts += "SELECT w.id AS workId, 'code' AS matchedIn FROM work w " +
                "WHERE substr(w.id, instr(w.id, ':') + 1) LIKE :code ESCAPE '\\'"
            args += likePattern
        }
        return WorkSearchSql(parts.joinToString(" UNION ALL "), args)
    }
}

internal data class WorkSearchSql(val sql: String, val args: List<String>)
