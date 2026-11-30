"""Start the bundled FlowChat server inside the Android application process."""

from __future__ import annotations

import os
import threading
from pathlib import Path


_thread: threading.Thread | None = None
_lock = threading.Lock()
PORT = 8765


def _configure_environment(home: str) -> None:
    private_root = Path(home).resolve()
    source_root = Path(__file__).resolve().parent
    os.environ["FLOWCHAT_MOBILE"] = "1"
    os.environ["FLOWCHAT_DATA_DIR"] = str(private_root / "flowchat-data")
    os.environ["FLOWCHAT_SECRET_FILE"] = str(private_root / "flowchat-secrets.json")
    os.environ["FLOWCHAT_STATIC_DIR"] = str(source_root / "flowchat_static")


def _serve() -> None:
    import uvicorn

    uvicorn.run(
        "app.main:app",
        host="127.0.0.1",
        port=PORT,
        loop="asyncio",
        http="h11",
        lifespan="on",
        log_level="warning",
        access_log=False,
    )


def start(home: str) -> int:
    """Start once per process and immediately return the loopback port."""
    global _thread
    with _lock:
        if _thread and _thread.is_alive():
            return PORT
        _configure_environment(home)
        _thread = threading.Thread(target=_serve, name="flowchat-server", daemon=True)
        _thread.start()
    return PORT
