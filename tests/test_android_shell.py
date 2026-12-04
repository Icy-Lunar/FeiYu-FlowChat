from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
ACTIVITY = ROOT / "mobile/android/app/src/main/java/com/icylunar/feiyuflowchat/MainActivity.java"
MANIFEST = ROOT / "mobile/android/app/src/main/AndroidManifest.xml"


def test_android_shell_protects_controls_from_system_ui() -> None:
    """The WebView must remain outside bars, cutouts, and vendor camera islands."""

    source = ACTIVITY.read_text(encoding="utf-8")

    assert "WindowInsets.Type.systemBars()" in source
    assert "WindowInsets.Type.displayCutout()" in source
    assert "WindowInsets.Type.ime()" in source
    assert "getSafeInsetTop()" in source
    assert "getSafeInsetBottom()" in source
    assert "view.setPadding(left, top, right, bottom)" in source


def test_android_shell_resizes_for_the_software_keyboard() -> None:
    """The message composer must stay reachable while the keyboard is visible."""

    manifest = MANIFEST.read_text(encoding="utf-8")

    assert 'android:windowSoftInputMode="adjustResize"' in manifest
