"""The public download page must match the actual release, including build numbers."""

import unittest

from project_site import check_downloads


class ProjectSiteTest(unittest.TestCase):
    def setUp(self):
        self.files = [f"maimai-Q-1.2.3-4-{kind}.apk" for kind in ("local", "player", "terminal", "management")]
        self.files.append("maimai-q-1.2.3.tar.gz")
        self.entry = {"version": "1.2.3", "tag": "v1.2.3", "downloads": [("", f) for f in self.files]}
        self.html = "".join(
            f'<a href="https://github.com/tsuba-abcccc/maimai-q/releases/download/v1.2.3/{name}"></a>'
            for name in self.files
        )

    def test_current_release(self):
        check_downloads("1.2.3", self.entry, set(self.files), self.html)

    def test_previous_version(self):
        with self.assertRaises(ValueError):
            check_downloads("1.2.4", self.entry, set(self.files), self.html)

    def test_wrong_build_number(self):
        assets = {name.replace("-4-player", "-5-player") for name in self.files}
        with self.assertRaises(ValueError):
            check_downloads("1.2.3", self.entry, assets, self.html)

    def test_wrong_link_destination(self):
        with self.assertRaises(ValueError):
            check_downloads("1.2.3", self.entry, set(self.files), self.html.replace("/v1.2.3/", "/v1.2.2/"))

    def test_missing_download(self):
        for index in range(len(self.files)):
            with self.subTest(filename=self.files[index]), self.assertRaises(ValueError):
                entry = dict(self.entry)
                entry["downloads"] = self.entry["downloads"][:index] + self.entry["downloads"][index + 1:]
                check_downloads("1.2.3", entry, set(self.files), self.html)
