"""Builds docs/mockups/studio-live.html: the real Feline Studio page with a stand-in for the cat app,
fed with the real init data (CatPet.exe --studio-json). Rendered by .github/workflows/mockups.yml."""
import sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
init = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
page = (root / "catpet/src/studio/studio.html").read_text(encoding="utf-8")
tab = sys.argv[2] if len(sys.argv) > 2 else "wall"
stub = ("<script>window.chrome={webview:{_h:null,postMessage(m){window.__sent=(window.__sent||[]).concat([m]);"
        "if(m==='ready')setTimeout(()=>this._h({data:" + init.replace("</", "<\\/") + "}),20)},"
        "addEventListener(t,f){this._h=f}}};"
        "addEventListener('load',()=>setTimeout(()=>{const b=document.querySelector('#nav button[data-tab=" + tab + "]');b&&b.click();},300));</script>")
page = page.replace("<script>\n\"use strict\";", stub + "\n<script>\n\"use strict\";", 1)
out = root / "docs/mockups" / f"studio-live-{tab}.html"
out.write_text(page, encoding="utf-8"); print(out, len(page))
