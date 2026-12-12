package com.taskbartouch.app

/** Marks visual ends without inserting rows or altering height, order, IDs or actions. */
object GroupBoundaries {
    fun decorate(rows: List<TaskRow>): List<TaskRow> {
        val headers = rows.filter { it.isGroup }.associateBy { it.groupKey!! }
        fun ancestors(row: TaskRow): List<String> {
            val chain = mutableListOf<String>()
            var key = row.parentKey
            val seen = mutableSetOf<String>()
            while (key != null && seen.add(key)) {
                val header = headers[key] ?: break
                if (header.expanded) chain.add(key)
                key = header.parentKey
            }
            if (row.isGroup && row.expanded) chain.add(row.groupKey!!)
            return chain
        }
        val chains = rows.map(::ancestors)
        return rows.mapIndexed { i, row ->
            val next = chains.getOrNull(i+1).orEmpty().toSet()
            row.copy(sectionEnds=chains[i].count { it !in next }.coerceAtMost(2))
        }
    }
}
