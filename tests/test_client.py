from types import SimpleNamespace

import pytest

from handy_api.client import HandyAPIClient, HandyAPIError, SyncContentMetadata


class FakeResponse(SimpleNamespace):
    def json(self):
        if isinstance(self.payload, Exception):
            raise self.payload
        return self.payload


class FakeSession:
    def __init__(self):
        self.calls = []

    def get(self, url, *, timeout=None):
        self.calls.append(("GET", url, timeout))
        return FakeResponse(payload={"success": True, "status": "ok"})

    def post(self, url, json=None, *, timeout=None):
        self.calls.append(("POST", url, json, timeout))
        return FakeResponse(payload={"success": True, "data": json})


def test_client_uses_base_url_and_key():
    session = FakeSession()
    client = HandyAPIClient(key="device-key", base_url="https://api.example", session=session)
    status = client.get_status()
    assert status["status"] == "ok"
    assert session.calls[0][1] == "https://api.example/device-key/status"


def test_client_error_response_raises():
    class ErrorSession(FakeSession):
        def post(self, url, json=None, *, timeout=None):  # pragma: no cover - simple override
            self.calls.append(("POST", url, json, timeout))
            return FakeResponse(payload={"success": False, "error": "bad"})

    session = ErrorSession()
    client = HandyAPIClient(key="device-key", session=session)
    with pytest.raises(HandyAPIError):
        client.play_script()


def test_prepare_sync_posts_metadata():
    session = FakeSession()
    client = HandyAPIClient(key="device-key", session=session)
    metadata = SyncContentMetadata(url="https://example/script.csv", size=1024, sha256="abc")
    client.prepare_sync(metadata)
    method, url, payload, timeout = session.calls[-1]
    assert method == "POST"
    assert url.endswith("/device-key/syncPrepare")
    assert payload["url"] == metadata.url
    assert payload["sha256"] == "abc"
    assert payload["size"] == 1024


def test_sync_play_includes_timestamp():
    session = FakeSession()
    client = HandyAPIClient(key="device-key", session=session)
    client.sync_play(play=True, timestamp_ms=4200)
    _, url, payload, _ = session.calls[-1]
    assert url.endswith("/device-key/syncPlay")
    assert payload == {"play": True, "time": 4200}


def test_sync_offset_endpoint():
    session = FakeSession()
    client = HandyAPIClient(key="device-key", session=session)
    client.set_sync_offset(55)
    _, url, payload, _ = session.calls[-1]
    assert url.endswith("/device-key/syncOffset")
    assert payload == {"offset": 55}
