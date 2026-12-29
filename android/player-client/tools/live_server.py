"""Runs the project's server code on a local port with one bound player and one registration,
for checking the player app's client against the real server (LiveServerTest).

    <python with the server's requirements> android/player-client/tools/live_server.py 18765

then, in another shell, in android/:

    MAIMAI_Q_LIVE_ORIGIN=http://127.0.0.1:18765 sh ./gradlew :player-client:cleanTest :player-client:test

The player is QQ 12345678 with the password live-password. No terminal answers this server, so
commands stay pending. It uses the data helpers of the server's own test suite; everything lives
in a temporary directory and is gone when the process ends. Never point it at real data.
"""
import sys
from pathlib import Path

port = int(sys.argv[1]) if len(sys.argv) > 1 else 18765
sys.path.insert(0, str(Path(__file__).resolve().parents[3] / "cloud-server"))

import test_app  # noqa: E402

case = test_app.QueueStatusApiTest("test_requires_terminal_authentication")
case.setUp()
# Append --two-venues after the port to exercise a shared account across two independent queues.
if "--two-venues" in sys.argv:
    # Simulate the second terminal reporting in as it displays a fresh code, even if the
    # tester spent longer than the online timeout signing in or checking the first venue.
    @case.app.get("/__fixture__/on-site")
    def on_site_fixture():
        case.publish_additions(second_snapshot, case.second_headers)
        return {"code": case.on_site_code(device_id="terminal-2", machine_id="B")}

    case.make_two_venues()
    case.register_second()
    second_snapshot = case.remote_ready_snapshot(revision=5)
    case.publish_additions(second_snapshot, case.second_headers)

case.publish(case.remote_ready_snapshot(revision=4, with_registration=True))
binding = case.client.post(
    "/api/queue-terminal/player-bindings",
    json={"profile_id": case.profile_id},
    headers=case.headers,
).get_json()
completed = case.client.post(
    f"/api/player-account/bindings/{binding['binding_token']}/complete",
    json={"password": "live-password"},
)
assert completed.status_code == 201, completed.get_json()
print(f"ready on http://127.0.0.1:{port}", flush=True)
case.app.run(host="127.0.0.1", port=port, use_reloader=False)
