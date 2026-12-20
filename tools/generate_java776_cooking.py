import collections
import hashlib
import json
import sys
import zipfile

SETS = {
    "smelting": "minecraft:furnace_input",
    "blasting": "minecraft:blast_furnace_input",
    "smoking": "minecraft:smoker_input",
    "campfire_cooking": "minecraft:campfire_input",
}


def main(jar_path, output_path):
    jar = zipfile.ZipFile(jar_path)

    def tag(name):
        values = json.loads(jar.read("data/minecraft/tags/item/%s.json" % name))["values"]
        items = []
        for value in values:
            value = value if isinstance(value, str) else value["id"]
            items += tag(value.split(":")[1]) if value.startswith("#") else [value]
        return items

    inputs = collections.defaultdict(set)
    for entry in jar.namelist():
        if not (entry.startswith("data/minecraft/recipe/") and entry.endswith(".json")):
            continue
        recipe = json.loads(jar.read(entry))
        kind = recipe["type"].split(":")[1]
        if kind not in SETS:
            continue
        ingredient = recipe["ingredient"]
        for value in ingredient if isinstance(ingredient, list) else [ingredient]:
            inputs[SETS[kind]] |= set(tag(value[1:].split(":")[1])) if value.startswith("#") else {value}
    lines = ["%s %s" % (name, item) for name in sorted(inputs) for item in sorted(inputs[name])]
    with open(output_path, "w", encoding="ascii", newline="\n") as output:
        output.write("\n".join(lines) + "\n")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
