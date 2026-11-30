import json
from types import SimpleNamespace

from app.models import ProviderConfig, ProviderProfileUpsert
from app.profiles import ProviderProfileStore


def test_profile_keeps_api_key_out_of_files_and_backup_data(monkeypatch, tmp_path) -> None:
    secrets: dict[tuple[str, str], str] = {}
    fake_keyring = SimpleNamespace(
        set_password=lambda service, user, value: secrets.__setitem__((service, user), value),
        get_password=lambda service, user: secrets.get((service, user)),
        delete_password=lambda service, user: secrets.pop((service, user), None),
    )
    monkeypatch.setattr("app.profiles.keyring", fake_keyring)

    path = tmp_path / "provider_profiles.json"
    store = ProviderProfileStore(path)
    saved = store.save(ProviderProfileUpsert(
        name="主模型",
        provider=ProviderConfig(base_url="https://example.test/v1", model="example-model", api_key="super-secret"),
    ))

    on_disk = path.read_text(encoding="utf-8")
    assert "super-secret" not in on_disk
    assert "api_key" not in json.loads(on_disk)["profiles"][0]["provider"]
    assert saved["secret_backend"] == "os_keyring"
    assert store.resolve(saved["id"]).api_key == "super-secret"

    store.delete(saved["id"])
    assert secrets == {}


def test_mobile_profile_persists_key_in_app_private_file(monkeypatch, tmp_path) -> None:
    secret_path = tmp_path / "private" / "flowchat-secrets.json"
    monkeypatch.setenv("FLOWCHAT_SECRET_FILE", str(secret_path))
    profile_path = tmp_path / "data" / "provider_profiles.json"
    store = ProviderProfileStore(profile_path)

    saved = store.save(ProviderProfileUpsert(
        name="移动端 DeepSeek",
        provider=ProviderConfig(base_url="https://api.deepseek.com", model="deepseek-flash", api_key="sk-mobile-secret"),
    ))

    assert saved["secret_backend"] == "app_private_storage"
    assert "sk-mobile-secret" not in profile_path.read_text(encoding="utf-8")
    assert store.resolve(saved["id"]).api_key == "sk-mobile-secret"
    assert json.loads(secret_path.read_text(encoding="utf-8"))[saved["id"]] == "sk-mobile-secret"

    assert store.clear_all_keys() == 1
    assert json.loads(secret_path.read_text(encoding="utf-8")) == {}
