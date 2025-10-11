"""Client for interacting with The Handy API.

The implementation is intentionally light-weight so that it can be used in
unit tests without reaching the real network.  A requests-like session object
may be injected to facilitate mocking.
"""
from __future__ import annotations

from dataclasses import dataclass
from typing import Any, Dict, Optional, Protocol, TYPE_CHECKING

try:  # pragma: no cover - exercised implicitly when requests is available
    import requests  # type: ignore
except ModuleNotFoundError:  # pragma: no cover - handled in tests
    class _RequestsStub:  # minimal stub so type hints continue to work
        class Session:  # type: ignore[override]
            def __init__(self, *args, **kwargs) -> None:
                raise RuntimeError("The 'requests' package is required for network operations")

    requests = _RequestsStub()  # type: ignore

if TYPE_CHECKING:  # pragma: no cover - type checking only
    from requests import Response  # type: ignore
else:
    Response = Any  # fallback for runtime without requests


class _RequestsLike(Protocol):
    """Protocol describing the portion of the requests API that we use."""

    def get(self, url: str, *, timeout: Optional[float] = None) -> Response:  # pragma: no cover - protocol definition
        ...

    def post(
        self,
        url: str,
        json: Optional[Dict[str, Any]] = None,
        *,
        timeout: Optional[float] = None,
    ) -> Response:  # pragma: no cover - protocol definition
        ...


class HandyAPIError(RuntimeError):
    """Raised when the Handy API returns an error response."""


@dataclass
class SyncContentMetadata:
    """Metadata describing a prepared Handy sync script."""

    url: str
    size: int
    sha256: Optional[str] = None
    sha512: Optional[str] = None
    content_type: str = "csv"

    def to_payload(self) -> Dict[str, Any]:
        payload: Dict[str, Any] = {
            "url": self.url,
            "size": self.size,
            "type": self.content_type,
        }
        if self.sha256:
            payload["sha256"] = self.sha256
        if self.sha512:
            payload["sha512"] = self.sha512
        return payload


@dataclass
class HandyAPIClient:
    """Thin wrapper around the Handy REST API.

    Attributes:
        key: Device key for the Handy.
        base_url: Root URL for the API. Defaults to the public cloud endpoint.
        session: Optional requests-like session for dependency injection.
    """

    key: str
    base_url: str = "https://www.handyfeeling.com/api/handy/v2"
    session: Optional[_RequestsLike] = None

    def _session(self) -> _RequestsLike:
        return self.session or requests.Session()

    def _handle_response(self, response: Response) -> Dict[str, Any]:
        try:
            payload = response.json()
        except ValueError as exc:  # pragma: no cover - should not occur
            raise HandyAPIError("Invalid JSON response from Handy API") from exc

        if not payload.get("success", False):
            raise HandyAPIError(payload.get("error", "Unknown Handy API error"))
        return payload

    def get_status(self) -> Dict[str, Any]:
        """Retrieve the status of the Handy device."""

        response = self._session().get(f"{self.base_url}/{self.key}/status", timeout=10)
        return self._handle_response(response)

    def set_mode(self, mode: int) -> Dict[str, Any]:
        """Switch the Handy operating mode (see Handy documentation for values)."""

        response = self._session().post(
            f"{self.base_url}/{self.key}/mode",
            json={"mode": mode},
            timeout=10,
        )
        return self._handle_response(response)

    def set_position(self, position: float) -> Dict[str, Any]:
        """Set the immediate position of the Handy stroker head.

        Args:
            position: Normalized position from 0.0 (bottom) to 1.0 (top).
        """

        response = self._session().post(
            f"{self.base_url}/{self.key}/position",
            json={"position": position},
            timeout=10,
        )
        return self._handle_response(response)

    def prepare_sync(self, metadata: SyncContentMetadata) -> Dict[str, Any]:
        """Prepare a script for synchronized playback using syncPrepare."""

        response = self._session().post(
            f"{self.base_url}/{self.key}/syncPrepare",
            json=metadata.to_payload(),
            timeout=10,
        )
        return self._handle_response(response)

    def sync_play(self, *, play: bool = True, timestamp_ms: Optional[int] = None) -> Dict[str, Any]:
        """Start or pause synchronized playback via syncPlay."""

        payload: Dict[str, Any] = {"play": bool(play)}
        if timestamp_ms is not None:
            payload["time"] = int(timestamp_ms)
        response = self._session().post(
            f"{self.base_url}/{self.key}/syncPlay",
            json=payload,
            timeout=10,
        )
        return self._handle_response(response)

    def set_sync_offset(self, offset_ms: int) -> Dict[str, Any]:
        """Adjust the sync offset for the script playback via syncOffset."""

        response = self._session().post(
            f"{self.base_url}/{self.key}/syncOffset",
            json={"offset": int(offset_ms)},
            timeout=10,
        )
        return self._handle_response(response)

    def upload_script(
        self,
        url: str,
        *,
        size: int,
        sha256: Optional[str] = None,
        sha512: Optional[str] = None,
        content_type: str = "csv",
    ) -> Dict[str, Any]:
        """Backward compatible helper for preparing sync scripts."""

        metadata = SyncContentMetadata(
            url=url,
            size=size,
            sha256=sha256,
            sha512=sha512,
            content_type=content_type,
        )
        return self.prepare_sync(metadata)

    def play_script(self, play: bool = True) -> Dict[str, Any]:
        """Backward compatible helper that wraps :meth:`sync_play`."""

        return self.sync_play(play=play)
