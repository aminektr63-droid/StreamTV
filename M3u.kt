package com.amine.streamtv

data class Channel(
    val name: String,
    val url: String,
    val group: String,
    val category: String = "",
    val country: String = ""
)

object Repo {
    var channels: List<Channel> = emptyList()
    var index: Int = 0
}

object M3u {
    private val groupRe = Regex("group-title=\"([^\"]*)\"")
    private val countryRe = Regex("tvg-country=\"([^\"]*)\"")
    private val idRe = Regex("tvg-id=\"([^\"]*)\"")

    // A real channel list has #EXTINF but no HLS tags like #EXT-X-TARGETDURATION
    fun isPlaylist(t: String) = t.contains("#EXTINF") && !t.contains("#EXT-X-")

    fun parse(text: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var group = "Other"
        var tvgCountry = ""
        var tvgId = ""
        for (raw in text.lineSequence()) {
            val l = raw.trim()
            if (l.isEmpty()) continue
            when {
                l.startsWith("#EXTINF") -> {
                    name = l.substringAfterLast(",").trim()
                    group = groupRe.find(l)?.groupValues?.get(1)?.takeIf { it.isNotBlank() } ?: "Other"
                    tvgCountry = countryRe.find(l)?.groupValues?.get(1) ?: ""
                    tvgId = idRe.find(l)?.groupValues?.get(1) ?: ""
                }
                l.startsWith("#EXTGRP:") -> group = l.removePrefix("#EXTGRP:").trim()
                !l.startsWith("#") -> {
                    val n = name
                    if (n != null) {
                        val nm = n.ifBlank { l }
                        out.add(
                            Channel(
                                nm, l, group,
                                Classifier.category(group, nm),
                                Classifier.country(group, nm, tvgCountry, tvgId)
                            )
                        )
                        name = null
                        group = "Other"
                        tvgCountry = ""
                        tvgId = ""
                    }
                }
            }
        }
        return out
    }
}
