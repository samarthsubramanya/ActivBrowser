package com.thingsenz.activbrowser.core.adblock


/** A set of blocked domains. Blocking "ads.com" also blocks "cdn.eu.ads.com". */
class HostList(val hosts: Set<String>) {

    fun matches(host: String): Boolean {
        var part = host
        while (true) {
            if (part in hosts) return true
            val dot = part.indexOf('.')
            if (dot < 0) return false
            part = part.substring(dot+1)
        }
    }

    companion object {
        private val DOMAIN = Regex("^[a-z0-9_-]+(\\.[a-z0-9_-]+)+$")

        fun parse(lines: Sequence<String>) = HostList(
            lines.mapNotNull { line ->
                line.substringBefore('#').trim()
                    .substringAfterLast("' ").substringAfterLast('\t')
                    .removePrefix("||").removePrefix("^")
                    .lowercase()
                    .takeIf { DOMAIN.matches(it) && it !="0.0.0.0" }
            }.toHashSet()
        )
    }

}