// SPDX-License-Identifier: GPL-3.0-or-later
// Minimal JSON compatibility helper for the imported OnAir TV service parser.
package io.github.adswill.onair.update

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

object UpdateLogic {
    fun parseJson(text: String): Any? = try { convert(JSONTokener(text).nextValue()) } catch (_: Throwable) { null }
    private fun convert(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> {
            val result = LinkedHashMap<String, Any?>()
            val keys = value.keys()
            while (keys.hasNext()) { val key = keys.next(); result[key] = convert(value.opt(key)) }
            result
        }
        is JSONArray -> (0 until value.length()).map { convert(value.opt(it)) }
        is Number -> value.toDouble()
        else -> value
    }
}
