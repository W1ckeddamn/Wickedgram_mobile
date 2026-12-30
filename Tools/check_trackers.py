"""SYS18: fails when a statistics library or its delivery service returns to the build."""
import re
from pathlib import Path

app = Path("TMessagesProj")
gradle = app.joinpath("build.gradle").read_text(encoding="utf-8") + Path("build.gradle").read_text(encoding="utf-8")
for name in ("firebase-analytics", "firebase-crashlytics", "firebase.crashlytics", "firebase-config",
             "firebase-appindexing", "firebase-perf", "play-services-measurement", "play-services-ads", "huawei", "agconnect"):
    assert name not in gradle, f"{name} is back in the Gradle files"

manifest = app.joinpath("src/main/AndroidManifest.xml").read_text(encoding="utf-8")
for component in ("com.google.android.datatransport.runtime.backends.TransportBackendDiscovery",
                  "com.google.android.gms.permission.AD_ID"):
    assert re.search(rf'<[^>]*"{re.escape(component)}"[^>]*tools:node="remove"', manifest), f"{component} is not removed"

used = re.compile(r"com\.google\.firebase\.(analytics|crashlytics|remoteconfig|appindexing|perf)\b")
for source in (*app.joinpath("src").rglob("*.java"), *app.joinpath("src").rglob("*.kt")):
    assert not used.search(source.read_text(encoding="utf-8", errors="ignore")), f"{source} uses a statistics library"
print("Tracker check passed")
