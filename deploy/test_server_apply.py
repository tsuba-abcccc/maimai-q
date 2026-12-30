import json
import sqlite3
import tempfile
from contextlib import closing
from types import SimpleNamespace
import unittest
from pathlib import Path
from unittest.mock import patch

import server_apply


class SiteDeploymentTest(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        self.live = self.root / "dist"
        self.site = self.root / "site"
        for folder in (self.site, self.live):
            folder.mkdir()
            (folder / "queue-client-version.json").write_text('{"version":"1.4.3"}')
        self.guide = self.live / "phone" / "index.html"
        self.guide.parent.mkdir()
        self.undo = []

    def deploy(self):
        with patch.object(server_apply, "say"):
            server_apply.deploy_site(
                {"SITE_DIR": str(self.live), "KEEP_PREVIOUS_SITES": "2"},
                str(self.root), {"components": {"website": {"version": "1.4.3"}}}, None, self.undo,
            )

    def test_only_the_venue_guide_is_preserved_and_undo_restores_the_directory(self):
        self.guide.write_text("venue")
        extra = self.guide.with_name("extra")
        extra.write_text("ignored")
        self.deploy()
        self.assertEqual("venue", self.guide.read_text())
        self.assertFalse(extra.exists())
        self.undo[0][1]()
        self.assertEqual("ignored", extra.read_text())

    def test_a_packaged_guide_takes_precedence(self):
        self.guide.write_text("venue")
        (self.site / "phone").mkdir()
        (self.site / "phone" / "index.html").write_text("package")
        self.deploy()
        self.assertEqual("package", self.guide.read_text())

    def test_does_not_follow_a_link_to_a_file_outside_the_site(self):
        target = self.root / "other"
        target.write_text("not for deployment")
        self.guide.symlink_to(target)
        self.deploy()
        self.assertFalse(self.guide.exists())


class DatabaseRollbackTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.live = self.root / "queue.db"
        self.program = self.root / "app.py"
        self.program.write_text('SERVER_VERSION = "1.7.1"\n')
        self.config = dict(server_apply.DEFAULTS, DATABASE_PATH=str(self.live),
                           SERVER_DIR=str(self.root), BACKUP_DIR=str(self.root / "backups"),
                           SITE_DIR=str(self.root / "site"), UPDATES_DIR=str(self.root / "updates"),
                           STOP_COMMAND="stop-test", RESTART_COMMAND="restart-test")
        with closing(sqlite3.connect(self.live)) as db:
            db.execute("CREATE TABLE queue_snapshot (queue_id TEXT)")
            db.execute("INSERT INTO queue_snapshot VALUES ('original')")
            db.commit()
        self.backup = Path(server_apply.make_backup(self.config, "1.7.1", ["server"], {}))
        self.args = SimpleNamespace(name=self.backup.name, with_database=True)
        self.program.write_text('SERVER_VERSION = "1.7.1"\nDATABASE_SCHEMA_VERSION = 10\n')
        with closing(sqlite3.connect(self.live)) as db:
            db.execute("CREATE TABLE schema_migrations(version INTEGER)")
            db.execute("INSERT INTO schema_migrations VALUES (10)")
            db.execute("UPDATE queue_snapshot SET queue_id = 'new'")
            db.commit()
        for name in ("subprocess.run", "wait_until_healthy", "say"):
            mock = patch("server_apply." + name)
            value = mock.start()
            self.addCleanup(mock.stop)
            if name == "subprocess.run":
                self.run_command = value
        self.run_command.return_value.returncode = 0

    def assert_unchanged(self):
        self.assertIn("DATABASE_SCHEMA_VERSION = 10", self.program.read_text())
        with closing(sqlite3.connect(self.live)) as db:
            self.assertEqual("new", db.execute("SELECT queue_id FROM queue_snapshot").fetchone()[0])

    def test_manual_code_only_downgrade_stops_before_any_changes(self):
        self.args.with_database = False
        with self.assertRaisesRegex(server_apply.Failure, "--with-database"):
            server_apply.command_rollback(self.config, self.args)
        self.run_command.assert_not_called()
        self.assert_unchanged()

    def test_automatic_undo_keeps_new_server_if_migration_committed(self):
        package = self.root / "staged"
        (package / "server").mkdir(parents=True)
        (package / "server/app.py").write_text(self.program.read_text())
        self.config["PIP_INSTALL"] = "no"
        undo = []
        server_apply.deploy_server(self.config, str(package), {"components": {}}, str(self.backup), undo)
        self.run_command.reset_mock()
        with self.assertRaisesRegex(server_apply.Failure, "--with-database"):
            undo[0][1]()
        self.run_command.assert_not_called()
        self.assert_unchanged()

    def test_same_schema_rollback_preserves_post_backup_writes(self):
        self.args.with_database = False
        (self.backup / "server/app.py").write_text("DATABASE_SCHEMA_VERSION = 10\n")
        server_apply.command_rollback(self.config, self.args)
        self.run_command.assert_called_once_with("restart-test", shell=True)
        self.assert_unchanged()

    def test_bad_missing_or_unrelated_backup_does_not_stop_service(self):
        saved = self.backup / "queue.db"
        saved.unlink()
        for content in (None, b"not a database", b""):
            if content is not None:
                saved.write_bytes(content)
            with self.assertRaises(server_apply.Failure):
                server_apply.command_rollback(self.config, self.args)
            self.run_command.assert_not_called()
            self.assert_unchanged()

    def test_missing_server_file_stops_before_database_restore(self):
        (self.backup / "server/app.py").unlink()
        with self.assertRaisesRegex(server_apply.Failure, "服务端文件"):
            server_apply.command_rollback(self.config, self.args)
        self.run_command.assert_not_called()
        self.assert_unchanged()

    def test_stop_failure_keeps_database_and_sidecars(self):
        self.run_command.return_value.returncode = 1
        files = [self.live, self.program, Path(str(self.live) + "-wal"), Path(str(self.live) + "-shm")]
        for path in files[2:]:
            path.write_bytes(b"live")
        before = [path.read_bytes() for path in files]
        with self.assertRaisesRegex(server_apply.Failure, "停止服务失败"):
            server_apply.command_rollback(self.config, self.args)
        self.run_command.assert_called_once_with("stop-test", shell=True)
        self.assertEqual(before, [path.read_bytes() for path in files])

    def test_explicit_paired_rollback_restores_original_database(self):
        server_apply.command_rollback(self.config, self.args)
        self.assertEqual(["stop-test", "restart-test"], [c.args[0] for c in self.run_command.call_args_list])
        self.assertNotIn("DATABASE_SCHEMA_VERSION", self.program.read_text())
        with closing(sqlite3.connect(self.live)) as db:
            self.assertEqual("original", db.execute("SELECT queue_id FROM queue_snapshot").fetchone()[0])
            self.assertEqual("ok", db.execute("PRAGMA integrity_check").fetchone()[0])


class DeploymentChecksTest(unittest.TestCase):
    def test_local_health_checks_the_version_without_selecting_a_venue(self):
        config = dict(server_apply.DEFAULTS, HEALTH_TIMEOUT_SECONDS="1")
        health = {"status": "ok", "service": "maimai-queue-status", "version": "1.7.1"}
        with patch.object(server_apply, "http_get", return_value=(200, json.dumps(health))) as get:
            server_apply.wait_until_healthy(config, "1.7.1")
            self.assertEqual(1, get.call_count)
        del health["version"]
        versions = {"components": [{"key": "server", "current": {"version": "1.7.1"}}]}
        with patch.object(server_apply, "http_get", side_effect=[(200, json.dumps(health)), (200, json.dumps(versions))]):
            server_apply.wait_until_healthy(config, "1.7.1")

    def test_successful_html_is_not_an_api_response(self):
        with patch.object(server_apply, "http_get", return_value=(200, b"<html>fallback</html>")):
            with self.assertRaisesRegex(server_apply.Failure, "JSON"):
                server_apply.verify_site_apis("https://queue.invalid", "1.7.1")
