package com.taskbartouch.app

/** Two levels at most. Session favourites are display ownership, never window/tab moves. */
object BrowserGrouping {
    fun members(windows: List<TaskWindow>, key: String): List<TaskWindow> {
        val parent = R10Policy.parent(key)
        return if (parent != null) windows.filter { it.kind == "tab" && it.windowId == parent }
        else TaskbarLogic.groupMembers(windows, key)
    }

    /** Individual favourites remain first, followed by favourite groups in pin order.
     * A pinned subgroup is removed visually from its root, even if both are pinned.
     * Every task is rendered at most once. All descendants keep their actual browser parent. */
    fun rows(windows: List<TaskWindow>, pins: Set<String>, open: List<String>,
             groupPins: Set<String> = emptySet()): List<TaskRow> {
        val unique = windows.distinctBy { it.id }
        val result = mutableListOf<TaskRow>()
        val lookup = unique.associateBy { it.id }
        pins.forEach { id -> lookup[id]?.let { result.add(TaskRow(item=it, favorite=true)) } }
        val remaining = unique.filterNot { it.id in pins }
        val groups = remaining.groupBy { it.groupKey }
        val browserTabs = remaining.filter { it.kind == "tab" && !it.windowId.isNullOrBlank() &&
            it.groupKey in setOf("chrome", "edge") }
        val byParent = browserTabs.groupBy { it.windowId!! }
        val reservedParents = groupPins.mapNotNull(R10Policy::parent).filter { it in byParent }.toSet()

        fun windowGroup(parent: String, tabs: List<TaskWindow>, favorite: Boolean, root: String?) {
            if (tabs.isEmpty()) return
            val key = R10Policy.windowGroup(parent)
            val representative = tabs.firstOrNull { it.foreground } ?: tabs.first()
            result.add(TaskRow(groupKey=key,groupName=representative.title,count=tabs.size,
                favorite=favorite,expanded=key in open,child=root!=null,parentKey=root,
                groupRepresentative=representative))
            if (key in open) tabs.forEach { result.add(TaskRow(item=it,child=true,parentKey=key)) }
        }
        fun rootGroup(key: String, favorite: Boolean) {
            val children = groups[key].orEmpty().filterNot { it.kind=="tab" && it.windowId in reservedParents }
            if (children.isEmpty()) return
            // A deliberately pinned group keeps its own header, even with a single remaining task.
            if (children.size == 1 && !favorite) { result.add(TaskRow(item=children[0])); return }
            val representative = children.first()
            val expanded = key in open
            result.add(TaskRow(groupKey=key,groupName=representative.appName,count=children.size,
                favorite=favorite,expanded=expanded,groupRepresentative=representative))
            if (!expanded) return
            val isBrowser = key == "chrome" || key == "edge"
            val parents = children.filter { it.kind=="tab" && !it.windowId.isNullOrBlank() }.groupBy { it.windowId!! }
            if (!isBrowser || parents.size <= 1) {
                children.forEach { result.add(TaskRow(item=it,child=true,parentKey=key)) }
                return
            }
            // Never infer native HWND <-> browser windowId solely from a title.
            children.filter { it.kind!="tab" || it.windowId.isNullOrBlank() }
                .forEach { result.add(TaskRow(item=it,child=true,parentKey=key)) }
            val activeParents = open.mapNotNull(R10Policy::parent).filter { it in parents }.distinct()
            val order = activeParents + parents.keys.filterNot { it in activeParents }
            order.forEach { parent -> windowGroup(parent, parents.getValue(parent), false, key) }
        }

        for (key in groupPins) {
            val parent = R10Policy.parent(key)
            if (parent != null) windowGroup(parent, byParent[parent].orEmpty(), true, null)
            else if (key in groups) rootGroup(key, true)
        }
        val roots = open.filter { it in groups && it !in groupPins }.distinct() +
            groups.keys.filterNot { it in open || it in groupPins }
        roots.forEach { rootGroup(it, false) }
        return result
    }
}
