"""Fails when a numeric setting would silently drop out of the settings backup."""
import re
from pathlib import Path

base = Path("TMessagesProj/src/main/java/com/exteragram/messenger")
config = (base / "ExteraConfig.kt").read_text(encoding="utf-8")
backup = (base / "backup/PreferencesUtils.java").read_text(encoding="utf-8")
policy = (base / "backup/BackupOptionPolicy.java").read_text(encoding="utf-8")

numeric = re.findall(r"var (\w+) by (?:Integer|Float|Long|Enum)Pref\b", config)
excluded = set(re.findall(r'"(\w+)"', backup[backup.index("excludedExteraKeys ="):backup.index("extraExteraKeys =")]))
validated = set(re.findall(r'"(\w+)"', backup[backup.index("boolean isExpectedFloat("):backup.index("boolean isExpectedString(")] + policy))
missing = [key for key in numeric if key not in excluded | validated]
assert numeric, "no numeric settings found"
assert not missing, f"not validated for backup and not excluded: {missing}"
print(f"Backup coverage passed ({len(numeric)} numeric settings)")
