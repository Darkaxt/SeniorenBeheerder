package com.example.seniorenbeheerder.relay

import org.json.JSONObject

/** The newest version of each app on the family's server: PROTOCOL.md, "Updates". */
data class UpdateIndex(val launcher: Release?, val installer: Release?, val own: Release?) {

    data class Release(
        val code: Long,
        val name: String,
        val file: String,
        val size: Long,
        val sha256: String,
        val notes: String,
    )

    /**
     * The command that lets her phone install what is newer than what it runs, or null when there is
     * nothing, or when the phone has not said what it runs. 0 leaves an app alone.
     */
    fun approval(launcherCode: Long?, installerCode: Long?, nowSeconds: Long): String? {
        val launcher = newer(launcher, launcherCode)
        val installer = newer(installer, installerCode)
        // Without its installer the phone cannot do anything with an approval.
        if (installerCode == null || (launcher == null && installer == null)) return null
        // The moment names the decision: the phone takes each one once, and never an older one after it.
        return "#UPDATE $nowSeconds ${launcher?.code ?: 0} ${installer?.code ?: 0}"
    }

    companion object {

        fun newer(release: Release?, running: Long?): Release? = release?.takeIf { running != null && it.code > running }

        fun parse(text: String): UpdateIndex {
            val apps = JSONObject(text).getJSONObject("apps")
            fun release(key: String) = apps.optJSONObject(key)?.let {
                Release(
                    code = it.getLong("code"),
                    name = it.getString("name"),
                    file = it.getString("file"),
                    size = it.getLong("size"),
                    sha256 = it.getString("sha256"),
                    notes = it.optString("notes"),
                )
            }
            return UpdateIndex(release("launcher"), release("familia"), release("cuidar"))
        }
    }
}
