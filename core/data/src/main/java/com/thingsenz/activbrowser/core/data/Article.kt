package com.thingsenz.activbrowser.core.data

import org.json.JSONObject

//readable part, page.js
data class Article(
    val title: String,
    val byline: String,
    val blocks: List<Block>
) {

    data class Block(val tag: String, val text: String)

    companion object {
        fun parse(json: String): Article {

            val root = JSONObject(json)
            val blocks = root.getJSONArray("blocks")
            return Article(
                root.optString("title"),
                root.optString("byline"),
                List(blocks.length()) {i ->
                    blocks.getJSONObject(i).let { Block(it.getString("tag"), it.getString("text")) }
                }
            )

        }
    }

}
