package com.taskbartouch.app
fun main() {
    val p = SessionPresence(30_000L)
    check(p.update(setOf("window", "bt_chrome_abc_1"), 0) == setOf("window", "bt_chrome_abc_1"))
    check("bt_chrome_abc_1" in p.update(setOf("window"), 1000))
    check("bt_chrome_abc_1" in p.update(setOf("window", "bt_chrome_abc_1"), 4000))
    check("bt_chrome_abc_1" in p.update(emptySet(), 33999))
    check("bt_chrome_abc_1" !in p.update(emptySet(), 34000))
    p.clear();check(p.update(emptySet(), 35000).isEmpty())
    println("R9.9 : maintien des métadonnées 30s, expiration et fin de session OK")
}
