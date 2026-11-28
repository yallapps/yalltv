package com.yallapps.yalltv.core.companion

import com.yallapps.yalltv.domain.model.AddSourceError
import com.yallapps.yalltv.domain.model.AddSourceRequest

/** Texts of the phone page, in the phone's language (English, or French when the browser asks for it). */
internal class PageTexts(
    val lang: String,
    val title: String,
    val intro: String,
    val m3u: String,
    val xtream: String,
    val name: String,
    val playlistUrl: String,
    val server: String,
    val username: String,
    val password: String,
    val submit: String,
    val notice: String,
    val doneTitle: String,
    val doneBody: String,
    val expired: String,
    val missingFields: String,
    val errors: Map<AddSourceError, String>,
) {
    companion object {
        fun forLanguage(acceptLanguage: String?): PageTexts =
            if (acceptLanguage.orEmpty().trimStart().lowercase().startsWith("fr")) FR else EN

        val EN = PageTexts(
            lang = "en",
            title = "Send a source to YallTV",
            intro = "Fill in your playlist or account here: it is added on your TV, no remote typing needed.",
            m3u = "Playlist link (M3U)",
            xtream = "Xtream Codes account",
            name = "Name",
            playlistUrl = "Playlist link (http:// or https://)",
            server = "Server address (for example http://provider.example:8080)",
            username = "Username",
            password = "Password",
            submit = "Send to the TV",
            notice = "This page is served by your TV on your local network and works only while the TV shows its code. " +
                "YallTV provides no content: only add sources you have the right to access.",
            doneTitle = "Sent!",
            doneBody = "The source was added on your TV and is being imported. You can close this page.",
            expired = "This link has expired. Open “Send from my phone” on the TV again and scan the new code.",
            missingFields = "Please fill in every field.",
            errors = mapOf(
                AddSourceError.NAME_REQUIRED to "Give the source a name.",
                AddSourceError.INVALID_URL to "This link is not valid.",
                AddSourceError.UNSUPPORTED_URL to "Only http:// and https:// links are supported.",
                AddSourceError.INVALID_SERVER to "The server address is not valid.",
                AddSourceError.CREDENTIALS_REQUIRED to "Enter the username and password.",
                AddSourceError.AUTHENTICATION_FAILED to "The server refused this username or password.",
                AddSourceError.ACCOUNT_EXPIRED to "This account has expired.",
                AddSourceError.ACCOUNT_DISABLED to "This account is disabled.",
                AddSourceError.SERVER_UNREACHABLE to "The TV could not reach the server. Check the address.",
                AddSourceError.INVALID_SERVER_RESPONSE to "The server did not answer like an Xtream Codes server.",
            ),
        )

        val FR = PageTexts(
            lang = "fr",
            title = "Envoyer une source à YallTV",
            intro = "Saisissez votre playlist ou votre compte ici : il s’ajoute sur la TV, sans taper avec la télécommande.",
            m3u = "Lien de playlist (M3U)",
            xtream = "Compte Xtream Codes",
            name = "Nom",
            playlistUrl = "Lien de la playlist (http:// ou https://)",
            server = "Adresse du serveur (par exemple http://fournisseur.example:8080)",
            username = "Nom d’utilisateur",
            password = "Mot de passe",
            submit = "Envoyer à la TV",
            notice = "Cette page est servie par votre TV sur votre réseau local et ne fonctionne que tant que la TV affiche son code. " +
                "YallTV ne fournit aucun contenu : n’ajoutez que des sources auxquelles vous avez droit.",
            doneTitle = "Envoyé !",
            doneBody = "La source a été ajoutée sur votre TV et son import a commencé. Vous pouvez fermer cette page.",
            expired = "Ce lien a expiré. Rouvrez « Envoyer depuis mon téléphone » sur la TV et scannez le nouveau code.",
            missingFields = "Merci de remplir tous les champs.",
            errors = mapOf(
                AddSourceError.NAME_REQUIRED to "Donnez un nom à la source.",
                AddSourceError.INVALID_URL to "Ce lien n’est pas valide.",
                AddSourceError.UNSUPPORTED_URL to "Seuls les liens http:// et https:// sont acceptés.",
                AddSourceError.INVALID_SERVER to "L’adresse du serveur n’est pas valide.",
                AddSourceError.CREDENTIALS_REQUIRED to "Saisissez le nom d’utilisateur et le mot de passe.",
                AddSourceError.AUTHENTICATION_FAILED to "Le serveur a refusé ce nom d’utilisateur ou ce mot de passe.",
                AddSourceError.ACCOUNT_EXPIRED to "Ce compte a expiré.",
                AddSourceError.ACCOUNT_DISABLED to "Ce compte est désactivé.",
                AddSourceError.SERVER_UNREACHABLE to "La TV n’a pas pu joindre le serveur. Vérifiez l’adresse.",
                AddSourceError.INVALID_SERVER_RESPONSE to "Le serveur n’a pas répondu comme un serveur Xtream Codes.",
            ),
        )
    }
}

/** Form fields -> request; null when a field the chosen type needs is missing. */
internal fun formToRequest(form: Map<String, String>): AddSourceRequest? {
    val name = form["name"].orEmpty().trim()
    return when (form["type"]) {
        "m3u" -> form["url"]?.trim()?.takeIf { it.isNotEmpty() }?.let { AddSourceRequest.M3uUrl(name, it) }
        "xtream" -> {
            val server = form["server"]?.trim().orEmpty()
            val user = form["username"]?.trim().orEmpty()
            val pass = form["password"].orEmpty()
            if (server.isEmpty() || user.isEmpty() || pass.isEmpty()) null else AddSourceRequest.Xtream(name, server, user, pass)
        }
        else -> null
    }
}

internal object CompanionPage {

    fun form(t: PageTexts, key: String, error: String? = null, values: Map<String, String> = emptyMap()): String {
        val type = values["type"] ?: "m3u"
        fun v(field: String) = escape(values[field].orEmpty())
        val body = """
            <h1>${escape(t.title)}</h1>
            <p class="muted">${escape(t.intro)}</p>
            ${error?.let { "<p class=\"error\" role=\"alert\">${escape(it)}</p>" }.orEmpty()}
            <form method="post" action="/add?k=${escape(key)}" autocomplete="off">
              <fieldset class="tabs">
                <label><input type="radio" name="type" value="m3u" ${if (type == "m3u") "checked" else ""} onchange="show()"> ${escape(t.m3u)}</label>
                <label><input type="radio" name="type" value="xtream" ${if (type == "xtream") "checked" else ""} onchange="show()"> ${escape(t.xtream)}</label>
              </fieldset>
              <label>${escape(t.name)}<input name="name" value="${v("name")}" maxlength="80" required></label>
              <div id="m3u"><label>${escape(t.playlistUrl)}<input name="url" type="url" inputmode="url" value="${v("url")}" maxlength="2000"></label></div>
              <div id="xtream">
                <label>${escape(t.server)}<input name="server" type="url" inputmode="url" value="${v("server")}" maxlength="500"></label>
                <label>${escape(t.username)}<input name="username" value="${v("username")}" maxlength="200" autocapitalize="none"></label>
                <label>${escape(t.password)}<input name="password" type="password" maxlength="200"></label>
              </div>
              <button type="submit">${escape(t.submit)}</button>
            </form>
            <p class="notice">${escape(t.notice)}</p>
            <script>function show(){var x=document.querySelector('input[name=type]:checked').value==='xtream';document.getElementById('xtream').hidden=!x;document.getElementById('m3u').hidden=x;}show();</script>
        """.trimIndent()
        return page(t, body)
    }

    fun message(t: PageTexts, title: String, text: String) = page(t, "<h1>${escape(title)}</h1><p class=\"muted\">${escape(text)}</p>")

    private fun page(t: PageTexts, body: String) = """
        <!doctype html>
        <html lang="${t.lang}"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <meta name="robots" content="noindex">
        <title>YallTV</title>
        <style>
        :root{color-scheme:dark}*{box-sizing:border-box}
        body{margin:0;font:16px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;background:#0b0f1e;color:#eef0ff}
        main{max-width:520px;margin:0 auto;padding:28px 18px 40px}
        .brand{display:flex;align-items:center;gap:10px;font-weight:700;font-size:20px;margin-bottom:18px}
        .logo{width:34px;height:34px;border-radius:9px;background:linear-gradient(135deg,#c4a8ff,#8b6cff 50%,#4f2fe0);display:grid;place-items:center}
        .logo:after{content:"";border-left:13px solid #fff;border-top:8px solid transparent;border-bottom:8px solid transparent;margin-left:4px}
        h1{font-size:24px;line-height:1.25;margin:0 0 8px}.muted{color:#a9afd0;margin:0 0 18px}
        label{display:block;margin:0 0 14px;color:#c8ccec;font-size:14px}
        input[type=url],input[type=password],input:not([type]){display:block;width:100%;margin-top:6px;padding:12px 14px;border-radius:12px;border:1px solid #2b3358;background:#141a33;color:#fff;font-size:16px}
        input:focus{outline:2px solid #8b6cff;border-color:transparent}
        .tabs{border:0;padding:0;margin:0 0 16px;display:grid;gap:8px}
        .tabs label{display:flex;gap:10px;align-items:center;padding:12px 14px;border-radius:12px;background:#141a33;border:1px solid #2b3358;color:#eef0ff;margin:0}
        button{width:100%;padding:14px;border:0;border-radius:999px;background:#8b6cff;color:#0c0720;font-weight:700;font-size:17px;margin-top:6px}
        .error{background:#3b1420;color:#ffb3c0;padding:12px 14px;border-radius:12px}
        .notice{color:#7c83a8;font-size:13px;margin-top:22px}
        </style></head>
        <body><main><div class="brand"><span class="logo"></span>YallTV</div>
        $body
        </main></body></html>
    """.trimIndent()

    fun escape(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }
}
