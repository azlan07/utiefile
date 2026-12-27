package id.rak.app.data.share

import android.content.res.Resources
import id.rak.app.R
import id.rak.app.core.Formatters

/** What the other device sees. One page without scripts, pictures or anything from elsewhere. */
class SharePage(private val texts: Resources) {

    fun of(items: List<ShareItem>): String {
        val title = texts.getString(R.string.share_page_title)
        val rows = items.withIndex().joinToString("") { (index, item) ->
            val detail = if (item.isFolder) texts.getString(R.string.share_page_folder) else Formatters.size(item.size)
            """<li><a href="${if (item.isFolder) "z" else "f"}/$index"><b>${escaped(item.name)}</b><span>${escaped(detail)}</span></a></li>"""
        }
        val all = if (items.size > 1) """<a class="all" href="all">${escaped(texts.getString(R.string.share_page_all))}</a>""" else ""
        return """<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width"><meta name="referrer" content="no-referrer">
<title>${escaped(title)}</title><style>$STYLE</style></head><body><main><h1>${escaped(title)}</h1><p>${escaped(texts.getString(R.string.share_page_body))}</p>$all<ul>$rows</ul>
<footer>${escaped(texts.getString(R.string.share_page_footer))}</footer></main></body></html>"""
    }

    companion object {
        /** File names come from anywhere and may hold anything. */
        internal fun escaped(text: String) = buildString {
            for (c in text) when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }

        private const val STYLE =
            ":root{color-scheme:light dark;--g:#f1f4f5;--s:#fff;--i:#122025;--m:#4a5c63;--l:#c8d3d6;--p:#0a5f63;--o:#fff}" +
                "@media(prefers-color-scheme:dark){:root{--g:#0f1d20;--s:#192b2f;--i:#e8f0f1;--m:#a3b7bc;--l:#31484d;--p:#86d3d1;--o:#08292b}}" +
                "*{box-sizing:border-box}body{margin:0;background:var(--g);color:var(--i);font:16px/1.5 system-ui,sans-serif}" +
                "main{max-width:640px;margin:auto;padding:40px 24px}h1{font-size:30px;line-height:1.2;margin:0}p{margin:8px 0 24px;color:var(--m)}" +
                "a{color:inherit;text-decoration:none}a:focus-visible{outline:3px solid var(--p);outline-offset:2px}" +
                ".all{display:block;padding:16px 24px;border-radius:32px;background:var(--p);color:var(--o);font-weight:650;text-align:center;margin-bottom:24px}" +
                "ul{list-style:none;margin:0;padding:0}li a{display:flex;gap:16px;align-items:baseline;justify-content:space-between;padding:18px 0;border-top:1px solid var(--l)}" +
                "b{font-weight:600;overflow-wrap:anywhere}li span{color:var(--m);white-space:nowrap;font-size:14px}footer{margin-top:32px;color:var(--m);font-size:14px}"
    }
}
