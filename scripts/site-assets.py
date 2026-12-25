"""Turns the looks of the app into styles and pictures for the website.

First:  ./gradlew :app:testDebugUnitTest -Plive=1 --tests "*WebAssets*" --tests "*KeyboardShots*"
Then:   python scripts/site-assets.py        (needs: pip install pillow fonttools)
"""
import json, pathlib, re, subprocess, sys
from PIL import Image

root = pathlib.Path(__file__).resolve().parent.parent
web, shots, site = root / "app/build/web", root / "app/build/shots", root / "frontend"
looks = json.loads((web / "looks.json").read_text(encoding="utf-8"))

rgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))
hexa = lambda c: "#%02X%02X%02X" % tuple(round(x) for x in c)
mix = lambda a, b, t: hexa(x + (y - x) * t for x, y in zip(rgb(a), rgb(b)))
def light(h):
    r, g, b = (x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in (v / 255 for v in rgb(h)))
    return .2126 * r + .7152 * g + .0722 * b
def ratio(a, b):
    x, y = sorted((light(a), light(b)), reverse=True)
    return (x + .05) / (y + .05)
def readable(color, text, grounds, least=4.6):
    """Moves a colour towards the text colour until it reads well on every ground."""
    for step in range(21):
        c = mix(color, text, step / 20)
        if all(ratio(c, g) >= least for g in grounds): return c
    return text

seen = {}
for l in looks:
    twin = seen.setdefault((web / f"{l['id']}.png").read_bytes(), l["id"])
    if twin != l["id"]: sys.exit(f"The background of {l['id']} is a copy of {twin}. Run WebAssets again.")
css = ["/* Made by scripts/site-assets.py from the looks in the app. */"]
(site / "img/looks").mkdir(parents=True, exist_ok=True)
(site / "img/scenes").mkdir(parents=True, exist_ok=True)
for l in looks:
    i, bg, text = l["id"], l["bg"], l["text"]
    # Panels are a quiet step away from the ground, so whole sections can use them.
    panel = mix(bg, l["panel"], .55)
    word = readable(l["word"], text, [bg, panel])
    glass = lambda c, a: "rgb(%d %d %d / %s)" % (*rgb(c), round(a, 2))
    css.append(f"[data-look={i}] {{ color-scheme: {'dark' if l['dark'] else 'light'}; --bg: {bg}; --panel: {panel}; --ink: {text}; --soft: {readable(l['soft'], text, [bg])}; "
               f"--soft-panel: {readable(l['soft'], text, [panel])}; --word: {word}; --accent: {l['accent']}; --on: {l['on']}; --line: {mix(bg, text, .2)}; "
               f"--key-glass: {glass(l['keyC'], l['keyA'])}; --side-glass: {glass(l['sideC'], l['sideA'])}; --veil: {glass(bg, .84)}; --scene: url(/img/scenes/{i}.webp) }}")
    Image.open(web / f"{i}.png").convert("RGB").resize((1920, 630), Image.LANCZOS).save(site / f"img/scenes/{i}.webp", quality=80, method=6)
    shot = Image.open(shots / f"look_{i}.png").convert("RGB")
    shot.crop((0, shot.height - 540, shot.width, shot.height)).save(site / f"img/looks/{i}.webp", quality=82, method=6)
(site / "looks.css").write_text("\n".join(css) + "\n", encoding="utf-8", newline="\n")
(site / "looks.js").write_text("/** Made by scripts/site-assets.py from the looks in the app. */\nexport const looks = " + json.dumps([{k: l[k] for k in ("id", "name", "bg", "kind")} for l in looks], ensure_ascii=False).replace("}, ", "},\n  ").replace("[{", "[\n  {").replace("}]", "},\n]") + "\n", encoding="utf-8", newline="\n")

# The two questions Lafz asks above the keys.
for name, shot in (("offer", "k29_offer"), ("judge", "k30_judge")):
    im = Image.open(shots / f"{shot}.png").convert("RGB")
    im.crop((0, im.height - 540, im.width, im.height - 540 + 96)).save(site / f"img/{name}.webp", quality=90, method=6)

# Only the letters the website uses, so the Urdu font stays small.
words = "".join(re.findall(r"[\u0600-\u06ff\s]", "".join((site / f).read_text(encoding="utf-8") for f in ("index.html", "site.js"))))
subprocess.run([sys.executable, "-m", "fontTools.subset", str(root / "app/src/main/res/font/nastaliq.ttf"), "--unicodes=" + ",".join(f"U+{ord(c):04X}" for c in sorted(set(words)) if c.strip()),
                "--layout-features=*", "--flavor=woff", f"--output-file={site / 'fonts/urdu.woff'}"], check=True)
print(len(looks), "looks,", (site / "fonts/urdu.woff").stat().st_size // 1024, "KB Urdu font,", sum(f.stat().st_size for f in site.rglob("*.webp")) // 1024, "KB pictures")
