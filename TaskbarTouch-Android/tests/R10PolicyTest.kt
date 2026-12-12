package com.taskbartouch.app
fun main() {
 val screens=listOf(TaskDisplay("a","1",true),TaskDisplay("b","2"))
 check(R10Policy.destination(null,null,screens)=="")
 check(R10Policy.destination(null,"",screens)=="")
 check(R10Policy.destination(null,"b",screens)=="b")
 check(R10Policy.destination("a","b",screens)=="a")
 check(R10Policy.destination(null,"missing",screens)=="a")
 check(R10Policy.destination(null,"missing",emptyList())=="")
 check(R10Policy.destination("disconnected",null,screens)=="disconnected") // Server rejects, never redirects explicit choices silently.
 check(R10Policy.select("a","a")==null)
 check(R10Policy.select(null,"b")=="b")
 check(R10Policy.select("a","b")=="b")
 check(R10Policy.computerKey("AA:BB:CC")==R10Policy.computerKey("aa-bb-cc"))
 check(R10Policy.computerKey("AABB")!=R10Policy.computerKey("AABC"))
 check(R10Policy.parent(R10Policy.windowGroup("bw_profile_42"))=="bw_profile_42")
 check(R10Policy.parent("chrome")==null)
 println("R10 POLICY: optional favourite, explicit destination, safe missing-screen fallback, PC identities — 14 checks")
}
