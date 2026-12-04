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
    assert "private static final class Api35Insets" in source
    assert "if (Build.VERSION.SDK_INT < 35) return" in source
    assert "view.setPadding(safe[0], safe[1], safe[2], safe[3])" in source
    assert "SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN" not in source


def test_android_shell_resizes_for_the_software_keyboard() -> None:
    """The message composer must stay reachable while the keyboard is visible."""

    manifest = MANIFEST.read_text(encoding="utf-8")

    assert 'android:windowSoftInputMode="adjustResize"' in manifest


def test_python_uses_chaquopy_application_startup() -> None:
    """Use Chaquopy's supported process startup before worker-thread imports."""

    source = ACTIVITY.read_text(encoding="utf-8")
    manifest = MANIFEST.read_text(encoding="utf-8")

    assert "Python.start(" not in source
    assert "catch (Throwable error)" in source
    assert 'android:name="com.chaquo.python.android.PyApplication"' in manifest
