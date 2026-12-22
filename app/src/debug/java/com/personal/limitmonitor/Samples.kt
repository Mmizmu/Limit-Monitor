package com.personal.limitmonitor

val choices = listOf("关闭","93/91","24/8","100/100","30/29","10/9","0/0","25/50")
fun samples(id: Int): Usage? {
    if(id !in 1 until choices.size) return null
    val (a,b) = choices[id].split("/").map(String::toInt)
    val last = parseDate("2032/04/10 09:00")
    return Usage(Window(a,parseDate("2032/04/10 13:45"),last,Status.OK),
        Window(b,parseDate("2032/04/16 17:30"),last,Status.OK))
}
