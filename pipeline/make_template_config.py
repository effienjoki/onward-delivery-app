"""Turn one environment's settings in samconfig.toml into template-config.json.

Why: CodePipeline's CloudFormation action does not read samconfig.toml. It reads a
"template configuration" file with the stack's parameters and tags. Generating it
from samconfig.toml keeps one source of truth: change a value there, and both
`sam deploy` and the pipeline use the new value.

Usage:   python3 pipeline/make_template_config.py test
Writes:  template-config.json   {"Parameters": {...}, "Tags": {...}}
Prints:  the environment's Region (e.g. eu-west-1), for the workflow to use.
"""
import json
import shlex
import sys
import tomllib

# ==================== READ samconfig.toml ====================

env = sys.argv[1]
with open("samconfig.toml", "rb") as f:
    config = tomllib.load(f)[env]

deploy = config["deploy"]["parameters"]
region = config["global"]["parameters"]["region"]

# ==================== CONVERT "Key=Value Key=Value" INTO JSON ====================

def pairs(value):
    """Accepts both forms samconfig.toml allows: one "K=V K=V" string, or a list of "K=V"."""
    items = value if isinstance(value, list) else shlex.split(value)
    # shlex keeps quoted values together: Owner="Effie Njoki" stays one tag.
    return dict(item.split("=", 1) for item in items)


parameters = pairs(deploy["parameter_overrides"])
tags = pairs(deploy["tags"])

with open("template-config.json", "w") as f:
    json.dump({"Parameters": parameters, "Tags": tags}, f, indent=2)

print(region)
