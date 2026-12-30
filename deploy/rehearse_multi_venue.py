"""Rehearse the single-venue upgrade locally. Run with the server's Python environment.

No deployment configuration, SSH, package installation or service manager. The old and new
programs run in separate processes against disposable files. Optional inputs must be complete,
standalone SQLite backups, never a running database.
"""
import argparse
from contextlib import closing
import json
import os
from pathlib import Path
import shutil
import sqlite3
import subprocess
import sys
import tempfile
from threading import Thread
from types import SimpleNamespace
from unittest.mock import patch
from uuid import uuid4

import server_apply as deploy


ROOT = Path(__file__).resolve().parents[1]
LEGACY = "v1.7.1"


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


def response(reply, expected=200):
    check(reply.status_code == expected,
          f"{reply.request.method} {reply.request.path} returned {reply.status_code}, expected {expected}")
    return reply.get_json(silent=True)


def seed():
    """Use the tagged server and its own fixtures to issue a real cookie and a protocol 8 snapshot."""
    from test_app import QueueStatusApiTest

    case = QueueStatusApiTest("test_requires_terminal_authentication")
    case.setUp()
    try:
        venue = response(case.client.post("/api/queue-terminal/installation", headers=case.headers,
                                          json={"venue_name": "演练厅", "terminal_name": "入口终端"}))["venue"]
        snapshot, headers = case.additions_snapshot()
        case.publish_additions(snapshot, headers)
        response(case.put_synced_settings(case.synced_venue_settings(), 0))
        settings = response(case.client.get("/api/queue-terminal/synced-settings", headers=headers))["kept"]
        binding = response(case.client.post("/api/queue-terminal/player-bindings", headers=case.headers,
                                            json={"profile_id": case.profile_id}), 201)
        response(case.client.post(f"/api/player-account/bindings/{binding['binding_token']}/complete",
                                  json={"password": "test-password"}), 201)
        fixture = dict(venue=venue, snapshot=snapshot, headers=headers, profile_id=case.profile_id,
                       settings=settings, cookie=case.client.get_cookie("maimai_q_session").value)
        Path("fixture.json").write_text(json.dumps(fixture))
        with closing(sqlite3.connect(case.database_path)) as db, closing(sqlite3.connect("queue.db")) as dest:
            db.backup(dest)
    finally:
        case.tearDown()


def verify_http(app, expected):
    """Exercise the actual loopback checks. Only the health URL rewrite is simulated."""
    from werkzeug.serving import make_server, WSGIRequestHandler

    class Quiet(WSGIRequestHandler):
        def log_request(self, *args, **kwargs):
            pass

    def alias(environ, start_response):
        if environ["PATH_INFO"] == "/queue-api-healthz":
            environ["PATH_INFO"] = "/healthz"
        return app(environ, start_response)

    with make_server("127.0.0.1", 0, alias, request_handler=Quiet) as http:
        thread = Thread(target=http.serve_forever, daemon=True)
        thread.start()
        try:
            deploy.wait_until_healthy(dict(SERVER_PORT=http.server_port, HEALTH_TIMEOUT_SECONDS=3), expected)
            deploy.verify_site_apis(f"http://127.0.0.1:{http.server_port}", expected)
        finally:
            http.shutdown()
            thread.join()


def check_installed():
    import app

    fixture = json.loads(Path("fixture.json").read_text())
    client = app.app.test_client()
    client.set_cookie("maimai_q_session", fixture["cookie"])
    headers, snapshot = fixture["headers"], fixture["snapshot"]
    status = response(client.get("/api/queue-status"))
    check(status["revision"] == snapshot["revision"], "Wrong queue revision")
    check(len(response(client.get("/api/player-account/queue"))["registrations"]) == 1, "Registration lost")
    profile = response(client.get("/api/player-account"))["account"]["profile"]
    check(profile["profile_id"] == fixture["profile_id"], "Account binding lost")
    installation = response(client.get("/api/queue-terminal/installation", headers=headers))
    for field in ("id", "code", "name"):
        check(installation["venue"][field] == fixture["venue"][field], f"Venue {field} changed")
    settings = response(client.get("/api/queue-terminal/synced-settings", headers=headers))["kept"]
    check(settings == fixture["settings"], "Saved settings changed")
    verify_http(app.app, app.SERVER_VERSION)
    snapshot["revision"] += 1
    response(client.post("/api/queue-status", headers=headers, json=snapshot), 204)
    check(response(client.get("/api/queue-status"))["revision"] == snapshot["revision"], "Legacy write lost")
    if hasattr(app, "DATABASE_SCHEMA_VERSION"):
        app.app.config.update(MANAGEMENT_TOKEN="m" * 32)
        admin = {"Authorization": "Bearer " + "m" * 32}
        path = "/api/queue-management/venues"
        venue = response(client.post(path, headers=admin,
                                     json={"request_id": str(uuid4()), "name": "演练乙厅"}), 201)["venue"]
        check(venue["status"] == "DISABLED", "New venue must start disabled")
        admin["X-Queue-Venue-ID"] = venue["id"]
        response(client.post(path + "/" + venue["id"] + "/enable", headers=admin))
        response(client.get("/api/queue-status", headers=admin), 404)
        verify_http(app.app, app.SERVER_VERSION)


def check_backup(source, target):
    import app

    check(source.is_file() and not any(Path(str(source) + suffix).exists() for suffix in ("-wal", "-journal")),
          "Provide a standalone SQLite backup without a WAL or journal")
    shutil.copyfile(source, target)
    with closing(sqlite3.connect(target)) as db:
        check(db.execute("PRAGMA integrity_check").fetchall() == [("ok",)], "Backup failed integrity check")
        venues = db.execute("SELECT venue_id, venue_code, profile_scope_id FROM venue").fetchall()
        check(len(venues) == 1, "Expected a single-venue backup")
        tables = ("queue_snapshot", "player_profile", "player_account", "registered_terminal")
        counts = [db.execute(f"SELECT count(*) FROM {table}").fetchone()[0] for table in tables]
    instance = None
    for _ in range(2):
        app.initialize_database(str(target), profile_scope_id=venues[0][2])
        with closing(sqlite3.connect(target)) as db:
            check(db.execute("PRAGMA integrity_check").fetchall() == [("ok",)], "Migration failed integrity check")
            check(db.execute("SELECT max(version) FROM schema_migrations").fetchone()[0]
                  == app.DATABASE_SCHEMA_VERSION, "Schema version mismatch")
            check(db.execute("SELECT venue_id, venue_code, profile_scope_id FROM venue WHERE is_default=1")
                  .fetchall() == venues, "Default venue changed")
            check([db.execute(f"SELECT count(*) FROM {table}").fetchone()[0] for table in tables] == counts,
                  "Row count changed during migration")
            current = db.execute("SELECT instance_id FROM service_instance").fetchone()[0]
            check(current and (instance is None or current == instance), "Instance changed after restart")
            instance = current
    print("PASS 单厅副本迁移和再次启动，队列、资料、账户、终端数量", *counts)


def android_rehearsal(case):
    """Let the terminal JVM test drive the isolated server with the real Kotlin protocol code."""
    from werkzeug.serving import make_server

    case.app.config["ALLOWED_DEVICE_ID"] = ""

    @case.app.post("/__fixture__/expire-first")
    def expire_first():
        # Fast-forward just the first heartbeat, without making the test wait for 90 seconds.
        case.sql("UPDATE queue_snapshot SET received_at = received_at - 91 WHERE device_id = 'terminal-1'")
        return "", 204

    with make_server("127.0.0.1", 0, case.app) as http:
        thread = Thread(target=http.serve_forever, daemon=True)
        thread.start()
        try:
            subprocess.run(["bash", "gradlew", "--offline", "--console=plain", "-PENABLE_TERMINAL_BUILD=true",
                            ":app:testTerminalDebugUnitTest", "--tests", "*MultiVenueRehearsalTest", "--rerun"],
                           cwd=ROOT / "android", check=True,
                           env=dict(os.environ, MAIMAI_Q_REHEARSAL_PORT=str(http.server_port)))
            check(case.sql("SELECT count(*) FROM queue_snapshot WHERE revision=15")[0][0] == 1,
                  "The two-terminal test did not complete")
        finally:
            http.shutdown()
            thread.join()
    print("PASS 双终端、管理命令、分字段合并、离线恢复冲突和登记优先")


def rehearse(work, backups, android):
    installed, package = work / "installed", work / "package"
    installed.mkdir()
    (package / "server").mkdir(parents=True)
    for name in (*deploy.SERVER_FILES, "test_app.py", "test_webpush.py"):
        old = subprocess.check_output(["git", "show", f"{LEGACY}:cloud-server/{name}"], cwd=ROOT)
        (installed / name).write_bytes(old)
        if name in deploy.SERVER_FILES:
            shutil.copyfile(ROOT / "cloud-server" / name, package / "server" / name)
    config = dict(deploy.DEFAULTS, SERVER_DIR=str(installed), DATABASE_PATH=str(work / "queue.db"),
                  BACKUP_DIR=str(work / "backups"), SITE_DIR=str(work / "site"), UPDATES_DIR=str(work / "updates"),
                  STOP_COMMAND="true", RESTART_COMMAND="true", PIP_INSTALL="no")
    env = {key: value for key, value in os.environ.items() if not key.startswith("QUEUE_")}
    env.update(QUEUE_PROFILE_SCOPE_ID="rehearsal", QUEUE_SYNC_TOKEN="s" * 32, QUEUE_RELEASE_CHECK="off",
               NO_PROXY="127.0.0.1", no_proxy="127.0.0.1")

    def run(function, db):
        # Import only the installed files, never the developer's default app/database.
        subprocess.run([sys.executable, "-I", "-B", "-c",
                        "import sys; sys.path[:0] = sys.argv[1:3]; import rehearse_multi_venue as r; "
                        "getattr(r, sys.argv[3])()", str(installed), str(ROOT / "deploy"), function],
                       cwd=work, env=dict(env, QUEUE_DATABASE_PATH=str(work / db)), check=True)

    run("seed", "empty.db")
    version = deploy.installed_server_version(dict(SERVER_DIR=str(package / "server")))
    backup = deploy.make_backup(config, version, ["server"], deploy.current_state(config))
    undo = []
    release = {"components": {"server": {"version": version}}}
    args = SimpleNamespace(name=Path(backup).name, with_database=False)
    with patch.object(deploy, "wait_until_healthy", side_effect=lambda *a, **kw: run("check_installed", "queue.db")):
        deploy.deploy_server(config, str(package), release, backup, undo)
        check(deploy.sha256_of(installed / "app.py") == deploy.sha256_of(package / "server/app.py"),
              "New program was not installed")
        for attempt in (undo[0][1], lambda: deploy.command_rollback(config, args)):
            try:
                attempt()
            except deploy.Failure as error:
                check("--with-database" in str(error), "Unexpected rollback failure")
            else:
                raise RuntimeError("Old program accepted the multi-venue database")
        with closing(sqlite3.connect(config["DATABASE_PATH"])) as db:
            check(db.execute("SELECT count(*) FROM venue").fetchone()[0] == 2, "New venue lost")
        args.with_database = True
        deploy.command_rollback(config, args)
        check(deploy.sha256_of(installed / "app.py") == deploy.sha256_of(Path(backup) / "server/app.py"),
              "Old program was not restored")
    print("PASS v1.7.1 升级、协议 8 旧终端写入、拦截不兼容回退、配套恢复和旧版读写")

    sys.path.insert(0, str(ROOT / "cloud-server"))
    with patch.dict(os.environ, {**env, "QUEUE_DATABASE_PATH": str(work / "scratch.db")}, clear=True):
        import app
        import test_app
        automatic = work / f"queue.db.pre-v{app.DATABASE_SCHEMA_VERSION}.bak"
        for i, source in enumerate([automatic, *backups]):
            check_backup(source, work / f"copy-{i}.db")
        case = test_app.QueueStatusApiTest("test_requires_terminal_authentication")
        case.setUp()
        try:
            case.sql("UPDATE venue SET status='DISABLED'")
            check(not response(case.client.get("/api/queue-venues"))["venues"], "Expected no active venue")
            verify_http(case.app, app.SERVER_VERSION)
        finally:
            case.tearDown()
        if not android:
            return
        case = test_app.QueueStatusApiTest("test_requires_terminal_authentication")
        case.setUp()
        try:
            android_rehearsal(case)
        finally:
            case.tearDown()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--backup", type=Path, action="append", default=[], help="standalone single-venue backup")
    parser.add_argument("--android", action="store_true", help="also run the Android JVM two-terminal scenario")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="maimai-rehearsal-") as directory:
        rehearse(Path(directory), args.backup, args.android)
