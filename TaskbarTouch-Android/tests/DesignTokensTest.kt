package com.taskbartouch.app
fun main() {
    var cases=0
    for(name in listOf("Bleu","Vert","Orange","Violet","Rose"))for(light in listOf(true,false))for(solid in listOf(true,false)) {
        val a=DesignTokens.accent(name);val p=DesignTokens.palette(a,light,solid)
        for(bg in listOf(p.bg,p.bgEnd))for(surface in listOf(p.row,p.selected,p.surface,p.raised)) {
            val actual=DesignTokens.composite(surface,bg)
            check(DesignTokens.contrast(p.text,actual)>=4.5){"Text contrast $name light=$light solid=$solid"}
            check(DesignTokens.contrast(p.secondary,actual)>=4.5){"Secondary contrast $name light=$light solid=$solid ratio=${DesignTokens.contrast(p.secondary,actual)}"}
            check(DesignTokens.contrast(DesignTokens.accentText(a,light),actual)>=4.5){"Accent heading contrast $name"}
            cases++
        }
        check(DesignTokens.contrast(DesignTokens.onAccent(a),a)>=4.5){"Control contrast $name"}
        check((p.row ushr 24)>=230){"Rows must never be ghost surfaces"}
        if(solid)check(p.row ushr 24==255)
    }
    check(DesignTokens.RETURN_MS<250 && DesignTokens.PANEL_MS<300)
    println("R10.1 visual tokens: $cases text/surface combinations + 5 accents + opacity/duration constraints OK (not a device render).")
}
