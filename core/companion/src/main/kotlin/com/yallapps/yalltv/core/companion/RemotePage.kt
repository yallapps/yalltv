package com.yallapps.yalltv.core.companion

/** The phone remote page: a D-pad, a few buttons and a search box, posting to the TV with fetch(). */
internal object RemotePage {

    class Texts(val lang: String, val dir: String, val title: String, val search: String, val send: String, val back: String, val note: String) {
        companion object {
            fun forLanguage(acceptLanguage: String?): Texts = when (acceptLanguage?.trim()?.take(2)?.lowercase()) {
                "fr" -> Texts("fr", "ltr", "Télécommande YallTV", "Rechercher sur la TV", "Chercher", "Retour", "YallTV doit être ouvert sur la TV. Utilisez un Wi-Fi de confiance.")
                "ar" -> Texts("ar", "rtl", "جهاز تحكم YallTV", "ابحث على التلفاز", "بحث", "رجوع", "يجب أن يكون YallTV مفتوحًا على التلفاز. استخدم شبكة Wi-Fi موثوقة.")
                else -> Texts("en", "ltr", "YallTV remote", "Search on the TV", "Search", "Back", "YallTV must be open on the TV. Use a trusted Wi-Fi network.")
            }
        }
    }

    fun html(texts: Texts, key: String): String {
        val k = key.filter { it.isLetterOrDigit() }
        return """<!doctype html>
<html lang="${texts.lang}" dir="${texts.dir}"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, user-scalable=no">
<title>${escape(texts.title)}</title>
<style>
:root{color-scheme:dark}body{margin:0;font-family:system-ui,sans-serif;background:#0d0b1a;color:#eee;display:flex;flex-direction:column;align-items:center;padding:16px;gap:16px}
h1{font-size:18px;margin:4px 0}
.pad{display:grid;grid-template-columns:repeat(3,76px);grid-template-rows:repeat(3,76px);gap:8px}
button{border:0;border-radius:16px;background:#262040;color:#fff;font-size:24px;touch-action:manipulation}
button:active{background:#6d4cff}
.ok{background:#6d4cff;font-weight:700;font-size:20px}
.row{display:flex;gap:8px}.row button{width:76px;height:56px;font-size:18px}
form{display:flex;gap:8px;width:100%;max-width:320px}
input{flex:1;border-radius:12px;border:1px solid #3a3260;background:#17132b;color:#fff;padding:12px;font-size:16px}
form button{font-size:16px;padding:0 14px;height:48px}
p{font-size:12px;color:#9a93b8;text-align:center;max-width:320px}
</style></head><body>
<h1>${escape(texts.title)}</h1>
<div class="pad">
<span></span><button data-k="UP" aria-label="Up">&#9650;</button><span></span>
<button data-k="LEFT" aria-label="Left">&#9664;</button><button class="ok" data-k="OK">OK</button><button data-k="RIGHT" aria-label="Right">&#9654;</button>
<span></span><button data-k="DOWN" aria-label="Down">&#9660;</button><span></span>
</div>
<div class="row">
<button data-k="BACK">${escape(texts.back)}</button><button data-k="PLAY_PAUSE" aria-label="Play or pause">&#9199;</button>
<button data-k="CHANNEL_DOWN" aria-label="Previous channel">CH&#8722;</button><button data-k="CHANNEL_UP" aria-label="Next channel">CH+</button>
</div>
<form id="s"><input name="q" maxlength="100" placeholder="${escape(texts.search)}" autocomplete="off"><button>${escape(texts.send)}</button></form>
<p>${escape(texts.note)}</p>
<script>
var k="$k";
function post(p,b){return fetch(p+"?k="+k,{method:"POST",headers:{"Content-Type":"application/x-www-form-urlencoded"},body:b}).catch(function(){});}
document.querySelectorAll("button[data-k]").forEach(function(b){b.addEventListener("click",function(){if(navigator.vibrate)navigator.vibrate(15);post("/key","code="+b.dataset.k);});});
document.getElementById("s").addEventListener("submit",function(e){e.preventDefault();var q=this.q.value.trim();if(q){post("/search","q="+encodeURIComponent(q));this.q.blur();}});
</script>
</body></html>"""
    }

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
