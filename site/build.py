import pathlib
import re
import shutil
import sys

import markdown

BASE = "https://luibara2.github.io/endlinkjava/"
REPO = "https://github.com/luibara2/endlinkjava"
SITE = pathlib.Path(__file__).resolve().parent
ROOT = SITE.parent

PAGES = [
    {
        "slug": "",
        "source": "site/pages/index.md",
        "nav": "Overview",
        "title": "EndlinkJava: let Java players join your Bedrock server",
        "description": "Free, open source proxy addon that lets Minecraft Java Edition players join a Bedrock Dedicated Server. Like Geyser in reverse. No client mod. Beta.",
    },
    {
        "slug": "getting-started",
        "source": "docs/JAVA-PLAYERS-ON-BEDROCK-SERVER.md",
        "nav": "Getting started",
        "title": "How to let Java players join a Bedrock Dedicated Server",
        "description": "Step by step guide: set up a vanilla Bedrock Dedicated Server, Endlink and EndlinkJava so Java and Bedrock players share one world.",
    },
    {
        "slug": "compatibility",
        "source": "site/pages/compatibility.md",
        "nav": "Compatibility",
        "title": "Versions and features that work - EndlinkJava",
        "description": "Which Minecraft Java and Bedrock versions work with EndlinkJava, and which features Java players get on a Bedrock server.",
    },
    {
        "slug": "gameplay-checks",
        "source": "docs/GAMEPLAY-CHECKS.md",
        "nav": "Gameplay checks",
        "title": "Java and Bedrock on one vanilla BDS: gameplay checks - EndlinkJava",
        "description": "What was tried in the game with a Java and a Bedrock player on a vanilla Bedrock Dedicated Server, what worked and what did not.",
    },
    {
        "slug": "reverse-geyser",
        "source": "site/pages/reverse-geyser.md",
        "nav": "Reverse Geyser",
        "title": "Reverse Geyser: Java to Bedrock, compared with Geyser and ViaBedrock",
        "description": "Geyser lets Bedrock players join Java servers. EndlinkJava does the opposite. How the two and ViaBedrock differ, and which one you need.",
    },
    {
        "slug": "known-issues",
        "source": "docs/KNOWN-ISSUES.md",
        "nav": "Known issues",
        "title": "Known issues and performance - EndlinkJava",
        "description": "What Java players do not get yet on a Bedrock server through EndlinkJava, and the results of a low-end performance test.",
    },
]
SLUGS = {page["source"]: page["slug"] for page in PAGES}


def section(name):
    text = (ROOT / "README.md").read_text(encoding="utf-8").replace("\r\n", "\n")
    found = re.search(r"^## " + re.escape(name) + r"\n(.*?)(?=^## |\Z)", text, re.S | re.M)
    if not found:
        sys.exit(f"README.md has no section {name}")
    return found.group(1).strip()


def address(slug):
    return BASE + (slug + "/" if slug else "")


def relink(source, html):
    folder = (ROOT / source).parent

    def swap(match):
        attribute, target = match.group(1), match.group(2)
        if target.startswith("#") and source == "README.md":
            return f'{attribute}="{REPO}{target}"'
        if re.match(r"[a-z]+:|#", target):
            return match.group(0)
        path, _, anchor = target.partition("#")
        anchor = "#" + anchor if anchor else ""
        local = (folder / path).resolve()
        if not local.exists():
            sys.exit(f"{source}: {target} does not exist")
        name = local.relative_to(ROOT).as_posix()
        if name in SLUGS:
            return f'{attribute}="{address(SLUGS[name])}{anchor}"'
        if name == "README.md" and anchor == "#versions":
            return f'{attribute}="{address("compatibility")}#versions"'
        if attribute == "src":
            return f'src="{BASE}images/{local.name}"'
        return f'{attribute}="{REPO}/blob/main/{name}{anchor}"'

    return re.sub(r'\b(href|src)="([^"]*)"', swap, html)


def slugify(value, separator):
    value = re.sub(r"[^\w\- ]", "", value.lower())
    return value.replace(" ", separator)


def render(page):
    source = page["source"]
    text = (ROOT / source).read_text(encoding="utf-8").replace("\r\n", "\n")
    borrowed = []

    def borrow(match):
        borrowed.append(match.group(1))
        return f"@@{len(borrowed) - 1}@@"

    text = re.sub(r"^\{\{(.+?)\}\}$", borrow, text, flags=re.M)
    options = {
        "extensions": ["tables", "fenced_code", "sane_lists", "toc", "attr_list", "md_in_html"],
        "extension_configs": {"toc": {"slugify": slugify}},
    }
    html = relink(source, markdown.markdown(text, **options))
    for index, name in enumerate(borrowed):
        part = relink("README.md", markdown.markdown(section(name), **options))
        html = html.replace(f"<p>@@{index}@@</p>", part)
    html = html.replace("<table>", '<div class="table"><table>').replace("</table>", "</table></div>")
    html = html.replace("<thead>\n<tr>\n<th></th>\n<th></th>\n</tr>\n</thead>\n", "")
    return html


def main(out):
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    shutil.copy(SITE / "style.css", out / "style.css")
    shutil.copytree(SITE / "root", out, dirs_exist_ok=True)
    shutil.copytree(ROOT / "docs" / "images", out / "images")
    shutil.copy(SITE / "card.png", out / "images" / "card.png")
    template = (SITE / "template.html").read_text(encoding="utf-8")
    for page in PAGES:
        nav = "\n".join(
            '<a href="{}"{}>{}</a>'.format(address(p["slug"]), ' aria-current="page"' if p is page else "", p["nav"])
            for p in PAGES
        )
        values = {
            "title": page["title"],
            "description": page["description"],
            "url": address(page["slug"]),
            "base": BASE,
            "repo": REPO,
            "nav": nav,
            "edit": f'{REPO}/blob/main/{page["source"]}',
            "content": render(page),
        }
        html = re.sub(r"\{\{(\w+)\}\}", lambda match: values[match.group(1)], template)
        folder = out / page["slug"]
        folder.mkdir(exist_ok=True)
        (folder / "index.html").write_text(html, encoding="utf-8", newline="\n")
    urls = "".join(f"<url><loc>{address(page['slug'])}</loc></url>" for page in PAGES)
    (out / "sitemap.xml").write_text(
        '<?xml version="1.0" encoding="UTF-8"?>\n'
        f'<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">{urls}</urlset>\n',
        encoding="utf-8",
        newline="\n",
    )


main(pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "_site").resolve())
